package edu.course.changes;

import static edu.course.changes.ChangeModels.*;
import static edu.course.shared.ErrorCode.*;

import edu.course.academic.AcademicLocks;
import edu.course.shared.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
class ChangeService {
    private final ChangeMapper mapper;
    private final AcademicLocks locks;
    private final AuditTrail audit;

    ChangeService(ChangeMapper mapper, AcademicLocks locks, AuditTrail audit) {
        this.mapper = mapper;
        this.locks = locks;
        this.audit = audit;
    }

    Board board(long term, Long teacher) {
        return new Board(mapper.lessons(term, teacher), mapper.changes(term, teacher));
    }

    List<Notice> notices(long student, long term) {
        return mapper.notices(student, term);
    }

    void read(long student, long change) {
        if (mapper.markRead(change, student) == 0) throw new DomainException(NOT_FOUND, "通知不存在");
    }

    @Transactional
    public long submit(Request input, long actor, boolean publish) {
        lockSectionTerm(mapper.sectionForMeeting(input.meetingId()));
        Context ctx = mapper.context(input.meetingId());
        if (ctx == null) throw new DomainException(NOT_FOUND, "课时不存在");
        if (!publish && ctx.teacherId() != actor)
            throw new DomainException(FORBIDDEN, "仅可变更本人授课班级");
        requireTeaching(ctx);
        Integer[] weeks = input.weeks().stream().distinct().sorted().toArray(Integer[]::new);
        Slot original = currentSlot(input.meetingId(), weeks);
        Slot replacement = replacement(input, original);
        Request normalized =
                new Request(
                        input.meetingId(),
                        input.weeks(),
                        input.kind(),
                        replacement == null ? null : replacement.weekday(),
                        replacement == null ? null : replacement.firstPeriod(),
                        replacement == null ? null : replacement.lastPeriod(),
                        replacement == null ? null : replacement.room(),
                        input.reason().strip());
        if (replacement != null) checkAvailability(ctx, input.meetingId(), weeks, replacement);
        long id = mapper.insertChange(normalized, weeks, actor, original);
        if (publish) {
            decide(id, Status.PUBLISHED, actor, null);
            mapper.notifyStudents(id, ctx.sectionId());
        }
        audit.record(
                actor,
                publish ? AuditAction.PUBLISH_CHANGE : AuditAction.REQUEST_CHANGE,
                ctx.sectionId(),
                null,
                "教学变更 #" + id + " · " + normalized.reason());
        return id;
    }

    @Transactional
    public void review(long id, Decision input, long actor) {
        lockSectionTerm(mapper.sectionForChange(id));
        Item item = mapper.get(id);
        Context ctx = mapper.context(item.meetingId());
        if (item.status() != Status.PENDING) throw new DomainException(CONFLICT, "该申请已处理");
        if (input.approve()) {
            requireTeaching(ctx);
            var expected =
                    new Slot(
                            item.originalWeekday(),
                            item.originalFirstPeriod(),
                            item.originalLastPeriod(),
                            item.originalRoom());
            if (!currentSlot(item.meetingId(), item.weeks()).equals(expected)) {
                throw new DomainException(CONFLICT, "所选周次的原安排已变化，请驳回并重新申请");
            }
            if (item.kind() != Kind.CANCEL) {
                checkAvailability(
                        ctx,
                        item.meetingId(),
                        item.weeks(),
                        new Slot(
                                item.newWeekday(),
                                item.newFirstPeriod(),
                                item.newLastPeriod(),
                                item.newRoom()));
            }
            decide(id, Status.PUBLISHED, actor, input.note());
            mapper.notifyStudents(id, ctx.sectionId());
        } else {
            if (input.note() == null || input.note().isBlank())
                throw new DomainException(INVALID_INPUT, "请填写驳回原因");
            decide(id, Status.REJECTED, actor, input.note().strip());
        }
        audit.record(
                actor,
                input.approve() ? AuditAction.APPROVE_CHANGE : AuditAction.REJECT_CHANGE,
                ctx.sectionId(),
                null,
                "教学变更 #" + id + " · " + (input.approve() ? item.reason() : input.note().strip()));
    }

    private void lockSectionTerm(Long section) {
        if (section == null) throw new DomainException(NOT_FOUND, "课时或变更申请不存在");
        locks.lockTermForSection(section, true);
    }

    private void requireTeaching(Context ctx) {
        if (!ctx.status().isTeaching()) throw new DomainException(CONFLICT, "只可变更仍在授课的教学班");
    }

    private Slot currentSlot(long meeting, Integer[] weeks) {
        var slots = mapper.periods(meeting, weeks);
        if (slots.size() != weeks.length) throw new DomainException(CONFLICT, "所选周次无有效课时");
        Slot first = slots.getFirst();
        if (slots.stream().anyMatch(s -> !first.equals(s)))
            throw new DomainException(CONFLICT, "原安排不同的周次请分别申请");
        return first;
    }

    private Slot replacement(Request input, Slot old) {
        if (input.kind() == Kind.CANCEL) return null;
        if (input.room() == null || input.room().isBlank())
            throw new DomainException(INVALID_INPUT, "请填写新教室");
        String room = input.room().strip();
        Slot target;
        if (input.kind() == Kind.ROOM) {
            target = new Slot(old.weekday(), old.firstPeriod(), old.lastPeriod(), room);
        } else {
            if (input.weekday() == null
                    || input.firstPeriod() == null
                    || input.lastPeriod() == null
                    || input.weekday() < 1
                    || input.weekday() > 7
                    || input.firstPeriod() < 1
                    || input.lastPeriod() < input.firstPeriod()
                    || input.lastPeriod() > 12) {
                throw new DomainException(INVALID_INPUT, "请填写有效的星期和起止节次");
            }
            target = new Slot(input.weekday(), input.firstPeriod(), input.lastPeriod(), room);
        }
        if (target.equals(old)) throw new DomainException(INVALID_INPUT, "新安排须与原安排有区别");
        return target;
    }

    private void checkAvailability(Context ctx, long meeting, Integer[] weeks, Slot target) {
        String hit =
                mapper.collision(
                        ctx,
                        meeting,
                        weeks,
                        target.weekday(),
                        target.firstPeriod(),
                        target.lastPeriod(),
                        target.room());
        if (hit != null) throw new DomainException(CONFLICT, "教师或教室已有排课：" + hit);
    }

    private void decide(long id, Status status, long actor, String note) {
        if (mapper.decide(id, status, actor, note) != 1)
            throw new DomainException(CONFLICT, "该申请已处理");
    }
}
