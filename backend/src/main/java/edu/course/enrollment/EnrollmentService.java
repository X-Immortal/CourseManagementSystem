package edu.course.enrollment;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;
import edu.course.identity.Account;
import edu.course.identity.AccountMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static edu.course.enrollment.EnrollmentModels.*;

@Service
public class EnrollmentService {
    private final EnrollmentMapper mapper;
    private final AccountMapper accounts;
    public EnrollmentService(EnrollmentMapper mapper, AccountMapper accounts) {
        this.mapper=mapper;
        this.accounts=accounts;
    }

    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public Workspace workspace(long student, long term) {
        var now=Instant.now();
        var sections=mapper.sections(term,student);
        var slots=mapper.slots(term).stream().collect(Collectors.groupingBy(Slot::sectionId));
        var enrolled=sections.stream().filter(s -> s.source()!=null).toList();
        var account=accounts.selectById(student);
        var entries=sections.stream().map(s -> new Entry(s,slots.getOrDefault(s.id(),List.of()),
                check(account,s,slots,enrolled,now))).toList();
        return new Workspace(entries,mapper.notices(term,student),now);
    }

    public void markNoticeRead(long student, long change) {
        mapper.markRead(change, student);
    }

    public List<Event> events(long student, long term) {
        return mapper.events(student, term);
    }

    private record Collision(long id,String name,Source source,int weekday,int first,int last) {}

    private Check check(Account student, Section target, Map<Long,List<Slot>> slots,
                        List<Section> enrolled, Instant now) {
        var restrictions=new ArrayList<String>();
        var drop=new ArrayList<String>();
        var warnings=new LinkedHashSet<String>();
        if (target.status()!=SectionStatus.PUBLISHED) restrictions.add("教学班已结束选课或已停开");
        if (now.isBefore(target.opens()) || !now.isBefore(target.closes())) restrictions.add("当前不在补选轮次内");
        if (target.addDeadline()!=null && !now.isBefore(target.addDeadline())) restrictions.add("已过本班补选期限");
        if (target.requiredMajor()!=null && !target.requiredMajor().equals(student.major)) restrictions.add("限"+target.requiredMajor()+"专业");
        if (target.requiredYear()!=null && !target.requiredYear().equals(student.entryYear)) restrictions.add("限"+target.requiredYear()+"级学生");
        if (target.occupied()>=target.capacity()) restrictions.add("教学班名额已满");
        if (target.source()!=null) restrictions.add("已正式选入本班");
        if (target.source()==Source.ASSIGNED) drop.add("指选课程不可自助退选");
        if (target.status()!=SectionStatus.PUBLISHED || now.isBefore(target.opens()) || !now.isBefore(target.closes())) drop.add("当前不在开放的退选轮次内");
        if (target.dropDeadline()!=null && !now.isBefore(target.dropDeadline())) drop.add("已过本班退选期限");
        if (target.timeKind()!=TimeKind.FIXED) warnings.add("本班为自由时间或时间待确认，未完成自动时间冲突校验");
        var overlaps=new LinkedHashMap<Collision,SortedSet<Integer>>();
        var candidateSlots=slots.getOrDefault(target.id(),List.of());
        for (var other:enrolled) {
            if (other.id()==target.id()) continue;
            if (other.courseId()==target.courseId()) restrictions.add("已选同课程的 "+other.classCode()+" 班");
            if (other.timeKind()!=TimeKind.FIXED) warnings.add("已选的《"+other.name()+"》没有固定课时，未完成自动校验");
            for (var a:candidateSlots) {
                for (var b:slots.getOrDefault(other.id(),List.of())) {
                    if (a.week()!=b.week() || a.weekday()!=b.weekday()) continue;
                    int first=Math.max(a.firstPeriod(),b.firstPeriod()), last=Math.min(a.lastPeriod(),b.lastPeriod());
                    if (first<=last) {
                        var collision=new Collision(other.id(),other.name(),other.source(),a.weekday(),first,last);
                        overlaps.computeIfAbsent(collision,ignored -> new TreeSet<>()).add(a.week());
                    } else if (first==last+1 && !target.campus().equals(other.campus())) {
                        warnings.add("与《"+other.name()+"》课时相邻，需在"+other.campus()+"与"+target.campus()+"之间通勤");
                    }
                }
            }
        }
        var conflicts=overlaps.entrySet().stream().map(e -> {
            var c=e.getKey();
            return new Overlap(c.id(),c.name(),c.source(),c.weekday(),c.first(),c.last(),List.copyOf(e.getValue()));
        }).toList();
        if (!conflicts.isEmpty()) restrictions.add("与已选《"+conflicts.getFirst().course()+"》上课时间冲突");
        return new Check(restrictions,List.copyOf(warnings),conflicts,drop);
    }

    @Transactional
    public void change(long student,long section,boolean select) {
        Long term=mapper.lockTerm(section);
        if (term==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"教学班不存在");
        mapper.lockStudent(student);
        mapper.lockSection(section);
        var entry=workspace(student,term).entries().stream().filter(e -> e.section().id()==section).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"教学班尚未发布"));
        if (select==(entry.section().source()!=null)) return;
        var reasons=select?entry.check().restrictions():entry.check().dropRestrictions();
        if (!reasons.isEmpty()) throw new ResponseStatusException(HttpStatus.CONFLICT,String.join("；",reasons));
        if (select) mapper.enroll(student,section);
        else mapper.drop(student,section);
        mapper.log(student,section,select?"ENROLL":"DROP",entry.section().name()+" "+entry.section().classCode()+" 班");
    }
}
