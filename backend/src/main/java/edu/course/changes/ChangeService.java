package edu.course.changes;

import java.util.*;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static edu.course.changes.ChangeModels.*;

@Service
class ChangeService {
    private final ChangeMapper mapper;
    ChangeService(ChangeMapper mapper) { this.mapper=mapper; }

    Board board(long term,Long teacher) { return new Board(mapper.lessons(term,teacher),mapper.changes(term,teacher)); }

    @Transactional
    public long submit(Request input,long actor,boolean admin) {
        var ctx=context(input.meetingId());
        if (!admin && ctx.teacherId()!=actor) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"仅可变更本人授课班级");
        if (input.kind()==null || input.reason()==null || input.reason().isBlank()) throw invalid("请选择变更类型并填写原因");
        if (input.weeks()==null || input.weeks().isEmpty() || input.weeks().size()>ctx.weekCount()
                || input.weeks().stream().anyMatch(w -> w==null || w<1 || w>ctx.weekCount())) throw invalid("请选择原课时的有效周次");
        var weeks=input.weeks().stream().distinct().sorted().map(Object::toString).collect(Collectors.joining(","));
        var old=original(input.meetingId(),weeks);
        Integer day=null,first=null,last=null;
        String room=null;
        if (input.kind()!=Kind.CANCEL) {
            if (input.room()==null || input.room().isBlank()) throw invalid("请填写新教室");
            room=input.room().trim();
            if (input.kind()==Kind.ROOM) {
                day=old.weekday(); first=old.firstPeriod(); last=old.lastPeriod();
            } else {
                day=input.weekday(); first=input.firstPeriod(); last=input.lastPeriod();
            }
            if (day==null || first==null || last==null || day<1 || day>7 || first<1 || last<first || last>12) throw invalid("请检查星期与起止节次");
            checkConflict(ctx,input.meetingId(),weeks,day,first,last,room);
        }
        var r=new Request(input.meetingId(),input.weeks(),input.kind(),day,first,last,room,input.reason().trim());
        long id=mapper.insert(r,weeks,actor,old);
        mapper.log(actor,ctx.sectionId(),"CHANGE_SUBMITTED",r.reason());
        if (admin) confirm(id,new Decision(true,"管理员直接发布"),actor);
        return id;
    }

    @Transactional
    public void confirm(long id,Decision decision,long actor) {
        var item=mapper.get(id);
        if (item==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"变更提议不存在");
        var ctx=context(item.meetingId());
        item=mapper.get(id);
        if (item.status()!=Status.PENDING) throw invalid("此提议已处理，请刷新列表");
        if (decision.approve()) {
            var old=original(item.meetingId(),item.weeks());
            if (old.weekday()!=item.originalWeekday() || old.firstPeriod()!=item.originalFirstPeriod()
                    || old.lastPeriod()!=item.originalLastPeriod() || !old.room().equals(item.originalRoom())) {
                throw invalid("原安排已改变，请退回后重新提议");
            }
            if (item.kind()!=Kind.CANCEL) checkConflict(ctx,item.meetingId(),item.weeks(),
                    item.newWeekday(),item.newFirstPeriod(),item.newLastPeriod(),item.newRoom());
        } else if (decision.note()==null || decision.note().isBlank()) throw invalid("请填写退回原因");
        var status=decision.approve()?Status.PUBLISHED:Status.REJECTED;
        if (mapper.decide(id,status,actor,decision.note())!=1) throw invalid("此提议已处理");
        mapper.log(actor,ctx.sectionId(),"CHANGE_"+status,item.reason());
    }

    private Context context(long id) {
        var ctx=mapper.lockTerm(id);
        if (ctx==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"课时不存在");
        if (!Set.of("PUBLISHED","CLOSED").contains(ctx.status())) throw invalid("只可变更已发布且仍在开课的班级");
        return ctx;
    }
    private Occurrence original(long meeting,String weeks) {
        var slots=mapper.periods(meeting,weeks);
        if (slots.size()!=weeks.split(",").length) throw invalid("所选周次没有该课时，或该课时已停课");
        var first=slots.getFirst();
        if (slots.stream().anyMatch(s -> s.weekday()!=first.weekday() || s.firstPeriod()!=first.firstPeriod()
                || s.lastPeriod()!=first.lastPeriod() || !s.room().equals(first.room()))) throw invalid("所选周次的原安排不同，请分别提交");
        return first;
    }
    private void checkConflict(Context ctx,long meeting,String weeks,int day,int first,int last,String room) {
        var hit=mapper.collision(ctx,meeting,weeks,day,first,last,room);
        if (hit!=null) throw invalid("教师或教室已排课："+hit);
    }
    private static ResponseStatusException invalid(String reason) {
        return new ResponseStatusException(HttpStatus.CONFLICT,reason);
    }
}
