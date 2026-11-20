package edu.course.catalog;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.TreeSet;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TeacherCatalogService {
    private final SectionMapper sections;
    private final CatalogSupport support;

    public TeacherCatalogService(SectionMapper sections, CatalogSupport support) {
        this.sections = sections;
        this.support = support;
    }

    public List<CatalogDtos.SectionItem> listMySections(long teacherId, Long termId) {
        List<SectionMapper.SectionRow> rows = sections.selectSectionRows(null, termId, teacherId, null, null);
        return support.enrichSections(rows);
    }

    public CatalogDtos.SectionItem getMySection(long teacherId, long sectionId) {
        requireOwnedSection(teacherId, sectionId);
        List<SectionMapper.SectionRow> rows = sections.selectSectionRows(sectionId, null, teacherId, null, null);
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "教学班不存在");
        }
        return support.enrichSections(rows).getFirst();
    }

    public CatalogDtos.RosterResponse getMyRoster(
            long teacherId,
            long sectionId,
            String keyword,
            CatalogEnums.EnrollmentSource source,
            String major,
            Integer entryYear
    ) {
        requireOwnedSection(teacherId, sectionId);

        List<SectionMapper.RosterRow> allActive = sections.selectActiveRoster(sectionId, null, null, null, null);
        int assignedCount = (int) allActive.stream()
                .filter(r -> r.source == CatalogEnums.EnrollmentSource.ASSIGNED)
                .count();
        int selfCount = allActive.size() - assignedCount;

        TreeSet<String> majors = new TreeSet<>();
        TreeSet<Integer> years = new TreeSet<>();
        for (SectionMapper.RosterRow row : allActive) {
            if (row.major != null && !row.major.isBlank()) {
                majors.add(row.major);
            }
            if (row.entryYear != null) {
                years.add(row.entryYear);
            }
        }

        List<SectionMapper.RosterRow> filtered = sections.selectActiveRoster(
                sectionId,
                CatalogSupport.normalizeBlankToNull(keyword),
                source == null ? null : source.name(),
                CatalogSupport.normalizeBlankToNull(major),
                entryYear
        );

        List<CatalogDtos.RosterStudentItem> items = filtered.stream()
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

        return new CatalogDtos.RosterResponse(
                sectionId,
                allActive.size(),
                assignedCount,
                selfCount,
                List.copyOf(majors),
                List.copyOf(years),
                items
        );
    }

    @Transactional
    public CatalogDtos.SectionItem updateMySectionContent(
            long teacherId,
            long sectionId,
            CatalogDtos.TeacherContentUpdateRequest req
    ) {
        Section section = requireOwnedSection(teacherId, sectionId);
        if (section.status == CatalogEnums.SectionStatus.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "已停开的教学班不可再编辑教学内容");
        }

        section.syllabus = CatalogSupport.safeTrim(req.syllabus());
        section.assessment = CatalogSupport.safeTrim(req.assessment());
        section.calendar = CatalogSupport.safeTrim(req.calendar());
        section.contentUpdatedAt = Instant.now();
        sections.updateById(section);

        String assessmentNote = section.assessment.isBlank() ? "考核待发布" : "已填写考核说明";
        support.recordActivity(
                teacherId,
                "TEACHER_UPDATE_CONTENT",
                sectionId,
                null,
                "更新教学大纲/考核/周历（" + assessmentNote + "）"
        );
        return getMySection(teacherId, sectionId);
    }

    private Section requireOwnedSection(long teacherId, long sectionId) {
        Section section = sections.selectById(sectionId);
        if (section == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "教学班不存在");
        }
        if (!Objects.equals(section.teacherId, teacherId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "无权访问或修改非本人任课的教学班");
        }
        return section;
    }
}
