package edu.course.progress;

import static edu.course.progress.ProgramTreeSupport.scale2;
import static edu.course.progress.ProgramTreeSupport.trimOrEmpty;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import edu.course.progress.ProgressDtos.TeacherResultEntryInput;
import edu.course.progress.ProgressDtos.TeacherRosterItem;
import edu.course.progress.ProgressDtos.TeacherSectionListResponse;
import edu.course.progress.ProgressDtos.TeacherSectionRoster;
import edu.course.progress.ProgressDtos.TeacherSectionSummary;
import edu.course.progress.ProgressDtos.TermOption;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class TeacherProgressService {
    private final CourseResultMapper resultMapper;
    private final ProgressReadMapper readMapper;

    TeacherProgressService(CourseResultMapper resultMapper, ProgressReadMapper readMapper) {
        this.resultMapper = resultMapper;
        this.readMapper = readMapper;
    }

    TeacherSectionListResponse listSections(long teacherId, Long termId) {
        List<TermOption> terms = readMapper.listTerms().stream()
                .map(t -> new TermOption(t.id, t.name))
                .toList();
        List<TeacherSectionSummary> sections = readMapper.listTeacherSections(teacherId, termId).stream()
                .map(this::toSectionSummary)
                .toList();
        return new TeacherSectionListResponse(terms, sections);
    }

    TeacherSectionRoster getSectionRoster(long teacherId, long sectionId) {
        var section = requireOwnedSection(teacherId, sectionId);
        List<TeacherRosterItem> roster = readMapper.listSectionRoster(sectionId).stream()
                .map(r -> new TeacherRosterItem(
                        r.studentId,
                        r.studentUsername,
                        r.studentName,
                        r.major,
                        r.entryYear,
                        r.enrollmentSource,
                        r.resultId,
                        r.score,
                        trimOrEmpty(r.gradeLabel),
                        r.passed,
                        r.status,
                        trimOrEmpty(r.teacherNote),
                        trimOrEmpty(r.reviewNote),
                        r.submittedAt,
                        r.confirmedAt,
                        r.recognizedCredits))
                .toList();
        return new TeacherSectionRoster(toSectionSummary(section), roster);
    }

    @Transactional
    TeacherSectionRoster saveDrafts(long teacherId, long sectionId, List<TeacherResultEntryInput> items) {
        resultMapper.lockSection(sectionId);
        var section = requireOwnedSection(teacherId, sectionId);
        List<ProgressReadMapper.TeacherRosterRow> roster = readMapper.listSectionRoster(sectionId);
        Map<Long, ProgressReadMapper.TeacherRosterRow> enrolledByStudent = new HashMap<>();
        for (var r : roster) {
            enrolledByStudent.put(r.studentId, r);
        }

        Instant now = Instant.now();
        for (TeacherResultEntryInput item : items) {
            var rosterRow = enrolledByStudent.get(item.studentId());
            if (rosterRow == null) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "学生 ID " + item.studentId() + " 未在本教学班有效已选名单中");
            }

            CourseResult existing = findExistingResult(item.studentId(), sectionId);
            if (existing != null && (existing.status == ResultStatus.SUBMITTED || existing.status == ResultStatus.CONFIRMED)) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "学生 " + rosterRow.studentName + " 的记录当前为 " + existing.status.name() + "，不可由教师直接修改");
            }

            String gradeLabel = resolveGradeLabel(item.score(), item.gradeLabel());
            if (existing == null) {
                CourseResult created = new CourseResult();
                created.studentId = item.studentId();
                created.termId = section.termId;
                created.courseId = section.courseId;
                created.sectionId = sectionId;
                created.score = item.score();
                created.gradeLabel = gradeLabel;
                created.passed = item.passed();
                created.status = ResultStatus.DRAFT;
                created.catalogCredits = scale2(section.catalogCredits);
                created.recognitionStatus = RecognitionStatus.NORMAL;
                created.recognitionRule = "";
                created.pendingReason = "";
                created.teacherNote = trimOrEmpty(item.teacherNote());
                created.reviewNote = "";
                created.updatedAt = now;
                resultMapper.insert(created);
            } else {
                existing.score = item.score();
                existing.gradeLabel = gradeLabel;
                existing.passed = item.passed();
                existing.status = ResultStatus.DRAFT;
                existing.teacherNote = trimOrEmpty(item.teacherNote());
                existing.updatedAt = now;
                resultMapper.updateById(existing);
            }
        }

        return getSectionRoster(teacherId, sectionId);
    }

    @Transactional
    TeacherSectionRoster submitResults(long teacherId, long sectionId, List<Long> studentIds) {
        resultMapper.lockSection(sectionId);
        requireOwnedSection(teacherId, sectionId);
        List<CourseResult> existingList = resultMapper.selectList(
                new QueryWrapper<CourseResult>().eq("section_id", sectionId)
                    .apply("EXISTS (SELECT 1 FROM enrollment e WHERE e.section_id=course_result.section_id AND e.student_id=course_result.student_id AND e.active)")
                    .last("FOR UPDATE"));
        Set<Long> targetStudents = studentIds == null || studentIds.isEmpty()
                ? null
                : new HashSet<>(studentIds);

        List<CourseResult> toSubmit = existingList.stream()
                .filter(r -> targetStudents == null || targetStudents.contains(r.studentId))
                .filter(r -> r.status == ResultStatus.DRAFT || r.status == ResultStatus.RETURNED)
                .toList();

        if (toSubmit.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "没有可提交的草稿或退回记录，请先录入并保存成绩");
        }

        Instant now = Instant.now();
        for (CourseResult rec : toSubmit) {
            if (rec.passed == null || (rec.score == null && trimOrEmpty(rec.gradeLabel).isEmpty())) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "存在尚未填写完整成绩或通过状态的学生记录，无法提交确认");
            }
            if (trimOrEmpty(rec.gradeLabel).isEmpty() && rec.score != null) {
                rec.gradeLabel = rec.score.stripTrailingZeros().toPlainString();
            }
            rec.status = ResultStatus.SUBMITTED;
            rec.submittedBy = teacherId;
            rec.submittedAt = now;
            rec.updatedAt = now;
            resultMapper.updateById(rec);
            resultMapper.log(teacherId,"SUBMIT_RESULT",sectionId,rec.studentId,"提交成绩 · "+rec.gradeLabel);
        }

        return getSectionRoster(teacherId, sectionId);
    }

    private ProgressReadMapper.TeacherSectionRow requireOwnedSection(long teacherId, long sectionId) {
        var section = readMapper.findSection(sectionId);
        if (section == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "未找到对应的教学班");
        }
        if (!Objects.equals(section.teacherId, teacherId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "无权访问或录入非本人任课教学班的成绩");
        }
        return section;
    }

    private CourseResult findExistingResult(long studentId, long sectionId) {
        return resultMapper.selectOne(new QueryWrapper<CourseResult>()
                .eq("student_id", studentId)
                .eq("section_id", sectionId).last("FOR UPDATE"));
    }

    private String resolveGradeLabel(BigDecimal score, String gradeLabel) {
        String trimmed = trimOrEmpty(gradeLabel);
        if (!trimmed.isEmpty()) {
            return trimmed;
        }
        return score == null ? "" : score.stripTrailingZeros().toPlainString();
    }

    private TeacherSectionSummary toSectionSummary(ProgressReadMapper.TeacherSectionRow row) {
        return new TeacherSectionSummary(
                row.sectionId,
                row.termId,
                row.termName,
                row.courseId,
                row.courseCode,
                row.courseName,
                scale2(row.catalogCredits),
                row.classCode,
                row.campus,
                row.sectionStatus,
                row.enrolledCount == null ? 0 : row.enrolledCount,
                row.draftCount == null ? 0 : row.draftCount,
                row.submittedCount == null ? 0 : row.submittedCount,
                row.confirmedCount == null ? 0 : row.confirmedCount,
                row.returnedCount == null ? 0 : row.returnedCount);
    }
}
