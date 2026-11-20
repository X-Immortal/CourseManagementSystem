package edu.course.catalog;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import edu.course.identity.Account;
import edu.course.identity.AccountMapper;
import edu.course.identity.Role;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AdminSectionService {
    private final TermMapper terms;
    private final CourseMapper courses;
    private final SectionMapper sections;
    private final MeetingMapper meetings;
    private final AccountMapper accounts;
    private final ActivityMapper activities;
    private final CatalogSupport support;

    public AdminSectionService(
            TermMapper terms,
            CourseMapper courses,
            SectionMapper sections,
            MeetingMapper meetings,
            AccountMapper accounts,
            ActivityMapper activities,
            CatalogSupport support
    ) {
        this.terms = terms;
        this.courses = courses;
        this.sections = sections;
        this.meetings = meetings;
        this.accounts = accounts;
        this.activities = activities;
        this.support = support;
    }

    public List<CatalogDtos.TeacherOption> listTeachers() {
        List<Account> list = accounts.selectList(
                new QueryWrapper<Account>().eq("role", Role.TEACHER.name()).orderByAsc("id")
        );
        return list.stream()
                .map(a -> new CatalogDtos.TeacherOption(a.id, a.username, a.displayName))
                .toList();
    }

    public List<CatalogDtos.SectionItem> listSections(Long termId, CatalogEnums.SectionStatus status, String keyword) {
        List<SectionMapper.SectionRow> rows = sections.selectSectionRows(
                null,
                termId,
                null,
                status == null ? null : status.name(),
                CatalogSupport.normalizeBlankToNull(keyword)
        );
        return support.enrichSections(rows);
    }

    public CatalogDtos.SectionItem getSection(long sectionId) {
        List<SectionMapper.SectionRow> rows = sections.selectSectionRows(sectionId, null, null, null, null);
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "教学班不存在");
        }
        return support.enrichSections(rows).getFirst();
    }

    @Transactional
    public CatalogDtos.SectionItem createSection(long actorId, CatalogDtos.SectionUpsertRequest req) {
        Term term = terms.lockById(req.termId());
        if (term == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "学期不存在");
        }
        Course course = requireCourse(req.courseId());
        Account teacher = requireTeacher(req.teacherId());
        String classCode = req.classCode().trim();
        String campus = req.campus().trim();

        checkDuplicateClassCode(term.id, course.id, classCode, null);
        List<NormalizedMeeting> normalizedMeetings = validateAndNormalizeMeetings(req.timeKind(), req.meetings(), term.weekCount, false);

        Section section = new Section();
        section.courseId = course.id;
        section.termId = term.id;
        section.teacherId = teacher.id;
        section.classCode = classCode;
        section.campus = campus;
        section.capacity = req.capacity();
        section.requiredMajor = CatalogSupport.normalizeBlankToNull(req.requiredMajor());
        section.requiredYear = req.requiredYear();
        section.addDeadline = req.addDeadline();
        section.dropDeadline = req.dropDeadline();
        section.timeKind = req.timeKind();
        section.status = CatalogEnums.SectionStatus.DRAFT;
        section.syllabus = "";
        section.assessment = "";
        section.calendar = "";
        sections.insert(section);

        saveMeetings(section.id, normalizedMeetings);

        support.recordActivity(
                actorId,
                "ADMIN_CREATE_SECTION",
                section.id,
                null,
                "新建教学班草稿：" + course.code + " " + course.name + "（" + classCode + "班，" + teacher.displayName
                        + "，" + campus + "，容量 " + section.capacity + "）"
        );
        return getSection(section.id);
    }

    @Transactional
    public CatalogDtos.SectionItem updateSection(long actorId, long sectionId, CatalogDtos.SectionUpsertRequest req) {
        Section existing = sections.selectById(sectionId);
        if (existing == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "教学班不存在");
        }
        Term term = terms.lockById(existing.termId);
        if (term == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "学期不存在");
        }
        // Reload inside lock
        existing = sections.selectById(sectionId);
        if (existing.status == CatalogEnums.SectionStatus.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "已停开的教学班不可编辑");
        }
        if (!Objects.equals(existing.termId, req.termId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "不可直接修改已有教学班的所属学期");
        }

        Course course = requireCourse(req.courseId());
        Account teacher = requireTeacher(req.teacherId());
        String classCode = req.classCode().trim();
        String campus = req.campus().trim();
        checkDuplicateClassCode(term.id, course.id, classCode, sectionId);

        int enrolledCount = sections.countActiveEnrollments(sectionId);
        if (req.capacity() < enrolledCount) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "容量不可低于当前已选人数（已选 " + enrolledCount + " 人）"
            );
        }

        List<Meeting> currentMeetings = meetings.selectBySectionId(sectionId);
        boolean requireFixedMeeting = existing.status == CatalogEnums.SectionStatus.PUBLISHED;
        List<NormalizedMeeting> nextMeetings = validateAndNormalizeMeetings(
                req.timeKind(),
                req.meetings(),
                term.weekCount,
                requireFixedMeeting
        );

        boolean scheduleOrLocationChanged = existing.timeKind != req.timeKind()
                || !Objects.equals(existing.campus, campus)
                || meetingsDiffer(currentMeetings, nextMeetings);

        if (existing.status != CatalogEnums.SectionStatus.DRAFT) {
            if (!Objects.equals(existing.courseId, course.id)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "已发布或已结选的教学班不可变更所属课程");
            }
            if (scheduleOrLocationChanged && meetings.hasChanges(sectionId)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "本班已有教学变更记录，请从教学变更页面调整课时");
            }
            if (enrolledCount > 0 && scheduleOrLocationChanged) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "该教学班已有 " + enrolledCount + " 名已选学生，时间、周次、教室或校区变更须通过独立教学变更模块提交与发布"
                );
            }
            if (existing.status == CatalogEnums.SectionStatus.PUBLISHED
                    && req.timeKind() == CatalogEnums.TimeKind.FIXED
                    && (scheduleOrLocationChanged || !Objects.equals(existing.teacherId, teacher.id))) {
                ConflictCheckResult check = checkScheduleConflicts(
                        term.id,
                        sectionId,
                        teacher.id,
                        campus,
                        nextMeetings
                );
                if (!check.teacherConflicts().isEmpty() || !check.roomConflicts().isEmpty()) {
                    throw new ResponseStatusException(
                            HttpStatus.CONFLICT,
                            buildConflictErrorMessage(check.teacherConflicts(), check.roomConflicts())
                    );
                }
            }
        }

        existing.courseId = course.id;
        existing.teacherId = teacher.id;
        existing.classCode = classCode;
        existing.campus = campus;
        existing.capacity = req.capacity();
        existing.requiredMajor = CatalogSupport.normalizeBlankToNull(req.requiredMajor());
        existing.requiredYear = req.requiredYear();
        existing.addDeadline = req.addDeadline();
        existing.dropDeadline = req.dropDeadline();
        existing.timeKind = req.timeKind();
        sections.updateById(existing);

        if (existing.status == CatalogEnums.SectionStatus.DRAFT || (enrolledCount == 0 && scheduleOrLocationChanged)) {
            meetings.deleteBySectionId(sectionId);
            saveMeetings(sectionId, nextMeetings);
        }

        support.recordActivity(
                actorId,
                "ADMIN_UPDATE_SECTION",
                sectionId,
                null,
                "更新教学班配置：" + course.code + " " + course.name + "（" + classCode + "班，容量 " + existing.capacity
                        + "，状态 " + existing.status + "）"
        );
        return getSection(sectionId);
    }

    public CatalogDtos.PublishPreviewResponse previewPublish(long sectionId) {
        CatalogDtos.SectionItem item = getSection(sectionId);
        Term term = terms.selectById(item.termId());
        if (term == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "学期不存在");
        }
        return evaluatePublish(item, term);
    }

    @Transactional
    public CatalogDtos.SectionItem publishSection(long actorId, long sectionId) {
        Section existing = sections.selectById(sectionId);
        if (existing == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "教学班不存在");
        }
        Term term = terms.lockById(existing.termId);
        if (term == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "学期不存在");
        }
        existing = sections.selectById(sectionId);
        if (existing.status != CatalogEnums.SectionStatus.DRAFT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "仅草稿状态的教学班可执行发布操作");
        }

        CatalogDtos.SectionItem item = getSection(sectionId);
        CatalogDtos.PublishPreviewResponse preview = evaluatePublish(item, term);
        if (!preview.canPublish()) {
            String message = preview.blockers().isEmpty()
                    ? buildConflictErrorMessage(preview.teacherConflicts(), preview.roomConflicts())
                    : String.join("；", preview.blockers());
            throw new ResponseStatusException(HttpStatus.CONFLICT, "发布校验未通过：" + message);
        }

        existing.status = CatalogEnums.SectionStatus.PUBLISHED;
        sections.updateById(existing);

        support.recordActivity(
                actorId,
                "ADMIN_PUBLISH_SECTION",
                sectionId,
                null,
                "发布教学班：" + item.courseCode() + " " + item.courseName() + "（" + item.classCode() + "班，教师 "
                        + item.teacherName() + "，容量 " + item.capacity() + "）"
        );
        return getSection(sectionId);
    }

    public CatalogDtos.SectionImpactResponse getSectionImpact(long sectionId) {
        CatalogDtos.SectionItem item = getSection(sectionId);
        List<SectionMapper.RosterRow> rows = sections.selectActiveRoster(sectionId, null, null, null, null);
        int assignedCount = (int) rows.stream()
                .filter(r -> r.source == CatalogEnums.EnrollmentSource.ASSIGNED)
                .count();
        int selfCount = rows.size() - assignedCount;
        List<CatalogDtos.RosterStudentItem> students = rows.stream()
                .map(r -> new CatalogDtos.RosterStudentItem(
                        r.studentId,
                        r.username,
                        r.displayName,
                        r.major,
                        r.entryYear,
                        r.source,
                        r.updatedAt
                ))
                .toList();
        return new CatalogDtos.SectionImpactResponse(
                sectionId,
                item.courseCode(),
                item.courseName(),
                item.classCode(),
                item.status(),
                rows.size(),
                assignedCount,
                selfCount,
                students
        );
    }

    @Transactional
    public CatalogDtos.SectionItem closeSection(long actorId, long sectionId, CatalogDtos.CloseSectionRequest req) {
        if (req == null || !req.confirmed()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "结束选课前须确认影响范围");
        }
        Section existing = sections.selectById(sectionId);
        if (existing == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "教学班不存在");
        }
        Term term = terms.lockById(existing.termId);
        if (term == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "学期不存在");
        }
        existing = sections.selectById(sectionId);
        if (existing.status != CatalogEnums.SectionStatus.PUBLISHED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "仅已发布状态的教学班可结束选课");
        }

        int enrolledCount = sections.countActiveEnrollments(sectionId);
        existing.status = CatalogEnums.SectionStatus.CLOSED;
        sections.updateById(existing);

        String reason = CatalogSupport.safeTrim(req.reason());
        String detail = "结束选课（保留当前 " + enrolledCount + " 名已选学生，停止后续自助选退）"
                + (reason.isEmpty() ? "" : "；说明：" + reason);
        support.recordActivity(actorId, "ADMIN_CLOSE_SECTION", sectionId, null, detail);
        return getSection(sectionId);
    }

    @Transactional
    public CatalogDtos.CancelSectionResult cancelSection(
            long actorId,
            long sectionId,
            CatalogDtos.CancelSectionRequest req
    ) {
        if (req == null || !req.confirmed()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "停开教学班前须确认影响清单");
        }
        String reason = CatalogSupport.safeTrim(req.reason());
        if (reason.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "停开教学班必须填写原因");
        }

        Section existing = sections.selectById(sectionId);
        if (existing == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "教学班不存在");
        }
        Term term = terms.lockById(existing.termId);
        if (term == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "学期不存在");
        }
        existing = sections.selectById(sectionId);
        if (existing.status == CatalogEnums.SectionStatus.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该教学班已处于停开状态");
        }

        List<SectionMapper.RosterRow> affectedRows = sections.selectActiveRoster(sectionId, null, null, null, null);
        int droppedCount = 0;
        if (!affectedRows.isEmpty()) {
            droppedCount = sections.deactivateEnrollmentsBySection(sectionId);
        }

        existing.status = CatalogEnums.SectionStatus.CANCELLED;
        sections.updateById(existing);

        List<CatalogDtos.RosterStudentItem> affectedStudents = affectedRows.stream()
                .map(r -> new CatalogDtos.RosterStudentItem(
                        r.studentId,
                        r.username,
                        r.displayName,
                        r.major,
                        r.entryYear,
                        r.source,
                        r.updatedAt
                ))
                .toList();

        String studentSummary = affectedStudents.isEmpty()
                ? "无已选学生"
                : "退选 " + droppedCount + " 名学生：" + affectedStudents.stream()
                        .map(s -> s.displayName() + "(" + s.username() + ")")
                        .collect(Collectors.joining("、"));
        support.recordActivity(
                actorId,
                "ADMIN_CANCEL_SECTION",
                sectionId,
                null,
                "停开教学班（原因：" + reason + "；" + studentSummary + "）"
        );
        for (CatalogDtos.RosterStudentItem student : affectedStudents) {
            support.recordActivity(
                    actorId,
                    "ADMIN_CANCEL_SECTION_DROP",
                    sectionId,
                    student.studentId(),
                    "因教学班停开自动退选（原来源：" + student.source() + "；原因：" + reason + "）"
            );
        }

        return new CatalogDtos.CancelSectionResult(getSection(sectionId), droppedCount, affectedStudents);
    }

    public List<CatalogDtos.ActivityItem> listActivities(Long sectionId, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 200));
        return activities.selectRecent(sectionId, safeLimit).stream()
                .map(r -> new CatalogDtos.ActivityItem(
                        r.id,
                        r.actorId,
                        r.actorName,
                        r.actorRole,
                        r.action,
                        r.sectionId,
                        r.sectionLabel,
                        r.subjectId,
                        r.subjectName,
                        r.detail,
                        r.occurredAt
                ))
                .toList();
    }

    // ---- Internal Validation & Conflict Helpers ----

    private CatalogDtos.PublishPreviewResponse evaluatePublish(CatalogDtos.SectionItem item, Term term) {
        List<String> blockers = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        if (item.status() != CatalogEnums.SectionStatus.DRAFT) {
            blockers.add("当前状态为 " + item.status() + "，仅草稿教学班可发布");
        }
        if (item.capacity() <= 0) {
            blockers.add("容量必须大于 0");
        }
        if (item.campus() == null || item.campus().isBlank()) {
            blockers.add("校区不能为空");
        }

        List<NormalizedMeeting> candidateMeetings = new ArrayList<>();
        if (item.timeKind() == CatalogEnums.TimeKind.FIXED) {
            if (item.meetings().isEmpty()) {
                blockers.add("固定时段教学班发布前至少需要 1 段有效上课安排");
            } else {
                for (CatalogDtos.MeetingDto m : item.meetings()) {
                    if (m.room() == null || m.room().isBlank()) {
                        blockers.add("存在未填写教室的上课片段");
                    }
                    if (m.weeks().isEmpty()) {
                        blockers.add("存在未配置周次的上课片段");
                    } else if (m.weeks().stream().anyMatch(w -> w < 1 || w > term.weekCount)) {
                        blockers.add("上课周次超出本学期教学周数（1-" + term.weekCount + "周）");
                    }
                    candidateMeetings.add(new NormalizedMeeting(
                            m.weekday(),
                            m.firstPeriod(),
                            m.lastPeriod(),
                            m.weeks(),
                            CatalogSupport.safeTrim(m.room())
                    ));
                }
                if (hasInternalOverlap(candidateMeetings)) {
                    blockers.add("本教学班内部多段上课安排存在时间重叠");
                }
            }
        } else {
            warnings.add("该班为「" + CatalogSupport.timeKindLabel(item.timeKind())
                    + "」，学生端将在课表外独立区域显示，并明示未完成自动时间冲突校验");
        }

        if (item.assessmentPending()) {
            warnings.add("任课教师尚未填写考核方式，学生端将显示为「待发布」");
        }
        if (item.addDeadline() != null && item.addDeadline().isAfter(term.enrollmentCloses)) {
            warnings.add("单班补选截止时间晚于学期选课结束时间，实际仍受学期选课窗口约束");
        }

        ConflictCheckResult conflicts = item.timeKind() == CatalogEnums.TimeKind.FIXED && !candidateMeetings.isEmpty()
                ? checkScheduleConflicts(item.termId(), item.id(), item.teacherId(), item.campus(), candidateMeetings)
                : new ConflictCheckResult(List.of(), List.of());

        if (!conflicts.teacherConflicts().isEmpty()) {
            blockers.add("存在 " + conflicts.teacherConflicts().size() + " 处任课教师时段冲突");
        }
        if (!conflicts.roomConflicts().isEmpty()) {
            blockers.add("存在 " + conflicts.roomConflicts().size() + " 处教室时段冲突");
        }

        CatalogDtos.StudentViewPreview preview = buildStudentPreview(item, term);
        boolean canPublish = blockers.isEmpty()
                && conflicts.teacherConflicts().isEmpty()
                && conflicts.roomConflicts().isEmpty();

        return new CatalogDtos.PublishPreviewResponse(
                item.id(),
                item.status(),
                canPublish,
                List.copyOf(blockers),
                List.copyOf(warnings),
                conflicts.teacherConflicts(),
                conflicts.roomConflicts(),
                preview
        );
    }

    private ConflictCheckResult checkScheduleConflicts(
            long termId,
            long sectionId,
            long teacherId,
            String campus,
            List<NormalizedMeeting> candidates
    ) {
        List<MeetingMapper.PeerEffectiveMeetingRow> teacherPeers =
                meetings.selectPublishedEffectiveByTeacher(termId, teacherId, sectionId);
        List<CatalogDtos.ScheduleConflictItem> teacherConflicts =
                findConflicts("TEACHER", candidates, teacherPeers, false);

        List<MeetingMapper.PeerEffectiveMeetingRow> campusPeers =
                meetings.selectPublishedEffectiveByCampus(termId, campus, sectionId);
        List<CatalogDtos.ScheduleConflictItem> roomConflicts =
                findConflicts("ROOM", candidates, campusPeers, true);

        return new ConflictCheckResult(teacherConflicts, roomConflicts);
    }

    private List<CatalogDtos.ScheduleConflictItem> findConflicts(
            String type,
            List<NormalizedMeeting> candidates,
            List<MeetingMapper.PeerEffectiveMeetingRow> peers,
            boolean matchRoom
    ) {
        List<CatalogDtos.ScheduleConflictItem> result = new ArrayList<>();
        for (NormalizedMeeting c : candidates) {
            Set<Integer> cWeeks = new LinkedHashSet<>(c.weeks());
            for (MeetingMapper.PeerEffectiveMeetingRow peer : peers) {
                if (peer.weekday != c.weekday()) {
                    continue;
                }
                if (c.firstPeriod() > peer.lastPeriod || peer.firstPeriod > c.lastPeriod()) {
                    continue;
                }
                if (matchRoom && !c.room().equalsIgnoreCase(CatalogSupport.safeTrim(peer.room))) {
                    continue;
                }
                List<Integer> overlapWeeks = peer.weeks.stream()
                        .filter(cWeeks::contains)
                        .distinct()
                        .sorted()
                        .toList();
                if (overlapWeeks.isEmpty()) {
                    continue;
                }
                int overlapFirst = Math.max(c.firstPeriod(), peer.firstPeriod);
                int overlapLast = Math.min(c.lastPeriod(), peer.lastPeriod);
                String periodText = overlapFirst == overlapLast
                        ? "第" + overlapFirst + "节"
                        : "第" + overlapFirst + "-" + overlapLast + "节";
                String summary = (type.equals("TEACHER") ? "教师冲突：" : "教室冲突（" + peer.campus + " · " + peer.room + "）：")
                        + peer.courseCode + " " + peer.courseName + "（" + peer.classCode + "班，" + peer.teacherName + "）"
                        + "在 " + CatalogSupport.formatWeekday(peer.weekday) + " " + periodText + " · "
                        + CatalogSupport.formatWeeks(overlapWeeks) + " 重叠";
                result.add(new CatalogDtos.ScheduleConflictItem(
                        type,
                        peer.sectionId,
                        peer.courseCode,
                        peer.courseName,
                        peer.classCode,
                        peer.teacherName,
                        peer.campus,
                        peer.room,
                        peer.weekday,
                        overlapFirst,
                        overlapLast,
                        overlapWeeks,
                        summary
                ));
            }
        }
        return result;
    }

    private CatalogDtos.StudentViewPreview buildStudentPreview(CatalogDtos.SectionItem item, Term term) {
        List<String> meetingSummaries = item.timeKind() == CatalogEnums.TimeKind.FIXED
                ? item.meetings().stream().map(CatalogDtos.MeetingDto::formatted).toList()
                : List.of(CatalogSupport.timeKindLabel(item.timeKind()));

        String scheduleNotice = item.timeKind() == CatalogEnums.TimeKind.FIXED
                ? "固定时段排课，参与确定时间冲突自动校验"
                : "存在未知/自由时间安排，未完成自动时间冲突校验";

        String eligibility;
        if (item.requiredMajor() != null && item.requiredYear() != null) {
            eligibility = "限 " + item.requiredMajor() + " · " + item.requiredYear() + " 级";
        } else if (item.requiredMajor() != null) {
            eligibility = "限 " + item.requiredMajor() + " 专业";
        } else if (item.requiredYear() != null) {
            eligibility = "限 " + item.requiredYear() + " 级";
        } else {
            eligibility = "不限专业与年级";
        }

        StringBuilder window = new StringBuilder();
        window.append("学期窗口：")
                .append(CatalogSupport.formatInstant(term.enrollmentOpens))
                .append(" ~ ")
                .append(CatalogSupport.formatInstant(term.enrollmentCloses));
        if (item.addDeadline() != null) {
            window.append("；单班补选截止：").append(CatalogSupport.formatInstant(item.addDeadline()));
        }
        if (item.dropDeadline() != null) {
            window.append("；单班退选截止：").append(CatalogSupport.formatInstant(item.dropDeadline()));
        }

        return new CatalogDtos.StudentViewPreview(
                item.id(),
                item.courseCode(),
                item.courseName(),
                item.credits(),
                item.department(),
                item.category(),
                item.classCode(),
                item.teacherName(),
                item.campus(),
                item.enrolledCount(),
                item.capacity(),
                Math.max(0, item.capacity() - item.enrolledCount()),
                item.timeKind(),
                CatalogSupport.timeKindLabel(item.timeKind()),
                meetingSummaries,
                scheduleNotice,
                item.assessmentPending() ? "待发布" : item.assessment(),
                item.assessmentPending(),
                eligibility,
                window.toString(),
                item.contentUpdatedAt()
        );
    }

    private Course requireCourse(long courseId) {
        Course course = courses.selectById(courseId);
        if (course == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "课程不存在");
        }
        return course;
    }

    private Account requireTeacher(long teacherId) {
        Account account = accounts.selectById(teacherId);
        if (account == null || account.role != Role.TEACHER) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "指定的任课教师不存在或角色不是教师");
        }
        return account;
    }

    private void checkDuplicateClassCode(long termId, long courseId, String classCode, Long excludeSectionId) {
        QueryWrapper<Section> query = new QueryWrapper<Section>()
                .eq("term_id", termId)
                .eq("course_id", courseId)
                .eq("class_code", classCode);
        if (excludeSectionId != null) {
            query.ne("id", excludeSectionId);
        }
        Long count = sections.selectCount(query);
        if (count != null && count > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "同一学期同一课程下已存在相同班号：" + classCode);
        }
    }

    private List<NormalizedMeeting> validateAndNormalizeMeetings(
            CatalogEnums.TimeKind timeKind,
            List<CatalogDtos.MeetingInput> rawMeetings,
            int maxWeek,
            boolean requireAtLeastOneForFixed
    ) {
        if (timeKind != CatalogEnums.TimeKind.FIXED) {
            return List.of();
        }
        if (rawMeetings == null || rawMeetings.isEmpty()) {
            if (requireAtLeastOneForFixed) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "已发布的固定时段教学班至少需要 1 段上课安排");
            }
            return List.of();
        }
        List<NormalizedMeeting> normalized = new ArrayList<>(rawMeetings.size());
        for (CatalogDtos.MeetingInput input : rawMeetings) {
            if (input.firstPeriod() > input.lastPeriod()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "上课开始节次不能大于结束节次");
            }
            List<Integer> weeks = CatalogSupport.normalizeWeeks(input.weeks(), maxWeek);
            String room = input.room().trim();
            if (room.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "上课地点不能为空");
            }
            normalized.add(new NormalizedMeeting(
                    input.weekday(),
                    input.firstPeriod(),
                    input.lastPeriod(),
                    weeks,
                    room
            ));
        }
        if (hasInternalOverlap(normalized)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "同一教学班的多段上课安排存在时间重叠");
        }
        return normalized;
    }

    private static boolean hasInternalOverlap(List<NormalizedMeeting> list) {
        for (int i = 0; i < list.size(); i++) {
            NormalizedMeeting a = list.get(i);
            Set<Integer> aWeeks = new LinkedHashSet<>(a.weeks());
            for (int j = i + 1; j < list.size(); j++) {
                NormalizedMeeting b = list.get(j);
                if (a.weekday() != b.weekday()) continue;
                if (a.firstPeriod() > b.lastPeriod() || b.firstPeriod() > a.lastPeriod()) continue;
                if (b.weeks().stream().anyMatch(aWeeks::contains)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean meetingsDiffer(List<Meeting> existing, List<NormalizedMeeting> incoming) {
        if (existing.size() != incoming.size()) {
            return true;
        }
        Comparator<NormalizedMeeting> cmp = Comparator.comparingInt(NormalizedMeeting::weekday)
                .thenComparingInt(NormalizedMeeting::firstPeriod)
                .thenComparingInt(NormalizedMeeting::lastPeriod)
                .thenComparing(NormalizedMeeting::room)
                .thenComparing(m -> m.weeks().toString());

        List<NormalizedMeeting> a = existing.stream()
                .map(m -> new NormalizedMeeting(
                        m.weekday,
                        m.firstPeriod,
                        m.lastPeriod,
                        m.weeks == null ? List.of() : List.copyOf(new TreeSet<>(m.weeks)),
                        CatalogSupport.safeTrim(m.room)
                ))
                .sorted(cmp)
                .toList();
        List<NormalizedMeeting> b = incoming.stream().sorted(cmp).toList();
        return !a.equals(b);
    }

    private void saveMeetings(long sectionId, List<NormalizedMeeting> list) {
        for (NormalizedMeeting item : list) {
            Meeting m = new Meeting();
            m.sectionId = sectionId;
            m.weekday = item.weekday();
            m.firstPeriod = item.firstPeriod();
            m.lastPeriod = item.lastPeriod();
            m.weeks = item.weeks();
            m.room = item.room();
            meetings.insertMeeting(m);
        }
    }

    private static String buildConflictErrorMessage(
            List<CatalogDtos.ScheduleConflictItem> teacherConflicts,
            List<CatalogDtos.ScheduleConflictItem> roomConflicts
    ) {
        List<String> parts = new ArrayList<>();
        for (CatalogDtos.ScheduleConflictItem c : teacherConflicts) {
            parts.add(c.summary());
        }
        for (CatalogDtos.ScheduleConflictItem c : roomConflicts) {
            parts.add(c.summary());
        }
        return String.join("；", parts);
    }

    private record NormalizedMeeting(
            int weekday,
            int firstPeriod,
            int lastPeriod,
            List<Integer> weeks,
            String room
    ) {}

    private record ConflictCheckResult(
            List<CatalogDtos.ScheduleConflictItem> teacherConflicts,
            List<CatalogDtos.ScheduleConflictItem> roomConflicts
    ) {}
}
