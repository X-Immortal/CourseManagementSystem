package edu.course.catalog;

import static edu.course.academic.SectionStatus.*;
import static edu.course.catalog.CatalogModels.*;
import static edu.course.shared.AuditAction.*;
import static edu.course.shared.ErrorCode.*;

import edu.course.academic.*;
import edu.course.enrollment.EnrollmentAdministration;
import edu.course.shared.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;

@Service
class OfferingService {
    private final SectionMapper sections;
    private final MeetingMapper meetings;
    private final TermMapper terms;
    private final CourseMapper courses;
    private final AcademicLocks locks;
    private final AuditTrail audit;
    private final EnrollmentAdministration enrollment;

    OfferingService(
            SectionMapper sections,
            MeetingMapper meetings,
            TermMapper terms,
            CourseMapper courses,
            AcademicLocks locks,
            AuditTrail audit,
            EnrollmentAdministration enrollment) {
        this.sections = sections;
        this.meetings = meetings;
        this.terms = terms;
        this.courses = courses;
        this.locks = locks;
        this.audit = audit;
        this.enrollment = enrollment;
    }

    List<Teacher> teachers() {
        return sections.teachers();
    }

    List<Section> list(long term, Long teacher) {
        return sections.list(term, teacher);
    }

    SectionDetails details(long id, Long teacher) {
        return new SectionDetails(
                requireSection(id, teacher), sections.meetings(id), sections.effective(id));
    }

    List<Student> roster(long id, long teacher) {
        requireSection(id, teacher);
        return sections.roster(id);
    }

    Preview preview(long id) {
        var data = details(id, null);
        return new Preview(data, terms.selectById(data.section().termId()), sections.conflicts(id));
    }

    @Transactional
    public long saveDraft(long actor, Long id, SectionForm input) {
        long term = id == null ? input.termId() : locks.lockTermForSection(id, true);
        if (id == null) locks.lockTerm(term);
        if (input.termId() != term) throw new DomainException(INVALID_INPUT, "教学班的所属学期不可修改");
        if (courses.selectById(input.courseId()) == null) {
            throw new DomainException(INVALID_INPUT, "请选择有效课程");
        }
        if (!sections.isTeacher(input.teacherId()))
            throw new DomainException(INVALID_INPUT, "请选择有效任课教师");
        validateMeetings(input, terms.selectById(term).weekCount);
        long section;
        if (id == null) {
            section = sections.insertSection(input);
        } else {
            section = id;
            if (sections.updateDraft(id, input) != 1)
                throw new DomainException(CONFLICT, "仅可编辑开课草稿");
            sections.rules(id, input.rules());
            meetings.deleteBySectionId(id);
        }
        for (MeetingForm m : input.meetings()) {
            sections.insertMeeting(
                    section, m, m.weeks().stream().distinct().sorted().toArray(Integer[]::new));
        }
        audit.record(
                actor,
                id == null ? CREATE_SECTION : UPDATE_SECTION,
                section,
                null,
                "开课草稿 · " + input.classCode());
        return section;
    }

    private void validateMeetings(SectionForm input, int weekCount) {
        if (input.timeKind() != TimeKind.FIXED && !input.meetings().isEmpty()) {
            throw new DomainException(INVALID_INPUT, "自由时间和时间待确认的教学班不应填写固定课时");
        }
        var meetings = input.meetings();
        for (int i = 0; i < meetings.size(); i++) {
            var m = meetings.get(i);
            if (m.firstPeriod() > m.lastPeriod()
                    || m.weeks().stream().anyMatch(w -> w > weekCount)) {
                throw new DomainException(INVALID_INPUT, "课时的节次或周次超出学期范围");
            }
            for (var previous : meetings.subList(0, i)) {
                if (previous.weekday() == m.weekday()
                        && previous.firstPeriod() <= m.lastPeriod()
                        && m.firstPeriod() <= previous.lastPeriod()
                        && !Collections.disjoint(previous.weeks(), m.weeks())) {
                    throw new DomainException(CONFLICT, "同一教学班的固定课时重叠");
                }
            }
        }
    }

    @Transactional
    public void rules(long actor, long id, Rules input) {
        locks.lockTermForSection(id, true);
        Section section = requireSection(id, null);
        if (input.capacity() < section.enrolled())
            throw new DomainException(CONFLICT, "容量不得低于已选人数 " + section.enrolled());
        if (sections.rules(id, input) == 0) throw new DomainException(CONFLICT, "停开的教学班不可修改选课规则");
        audit.record(actor, UPDATE_SECTION, id, null, "更新选课规则，容量 " + input.capacity());
    }

    @Transactional
    public void content(long teacher, long id, Content content) {
        locks.lockTermForSection(id, false);
        requireSection(id, teacher);
        if (sections.content(id, teacher, content) == 0)
            throw new DomainException(CONFLICT, "停开的教学班不可编辑教学内容");
        audit.record(teacher, UPDATE_CONTENT, id, null, "更新教学大纲、考核说明与教学周历");
    }

    @Transactional
    public void transition(long actor, long id, SectionStatus target, String reason) {
        locks.lockTermForSection(id, true);
        locks.lockSection(id);
        Section s = requireSection(id, null);
        AuditAction action;
        String detail;
        switch (target) {
            case PUBLISHED -> {
                if (s.status() != DRAFT) throw new DomainException(CONFLICT, "仅可发布开课草稿");
                if (s.timeKind() == TimeKind.FIXED && sections.meetings(id).isEmpty()) {
                    throw new DomainException(CONFLICT, "发布前请填写固定课时");
                }
                if (!sections.conflicts(id).isEmpty())
                    throw new DomainException(CONFLICT, "教师或同校区教室已有排课，请查看发布预览");
                action = PUBLISH_SECTION;
                detail = "发布教学班";
            }
            case CLOSED -> {
                if (s.status() != PUBLISHED) throw new DomainException(CONFLICT, "仅授课中的开放班级可结束选课");
                action = CLOSE_SECTION;
                detail = "结束选课";
            }
            case CANCELLED -> {
                if (s.status() == CANCELLED) throw new DomainException(CONFLICT, "教学班已停开");
                int count = enrollment.withdrawSection(actor, id, reason);
                action = CANCEL_SECTION;
                detail = "停开教学班，撤销 " + count + " 人的有效选课：" + reason;
            }
            default -> throw new DomainException(INVALID_INPUT, "不支持的教学班状态");
        }
        if (sections.transition(id, s.status(), target) != 1)
            throw new DomainException(CONFLICT, "教学班状态已变化");
        audit.record(actor, action, id, null, detail);
    }

    private Section requireSection(long id, Long teacher) {
        var section = sections.get(id);
        if (section == null) throw new DomainException(NOT_FOUND, "教学班不存在");
        if (teacher != null && teacher != section.teacherId())
            throw new DomainException(FORBIDDEN, "仅可访问本人任课的教学班");
        return section;
    }
}
