package edu.course.catalog;

import java.util.List;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin")
class AdminCatalogController {
    private final TermService termService;
    private final CourseService courseService;
    private final AdminSectionService sectionService;

    AdminCatalogController(
            TermService termService,
            CourseService courseService,
            AdminSectionService sectionService
    ) {
        this.termService = termService;
        this.courseService = courseService;
        this.sectionService = sectionService;
    }

    // ---- Reference ----
    @GetMapping("/teachers")
    List<CatalogDtos.TeacherOption> listTeachers() {
        return sectionService.listTeachers();
    }

    // ---- Terms & Enrollment Rounds ----
    @GetMapping("/terms")
    List<CatalogDtos.AdminTermItem> listAdminTerms() {
        return termService.listAdminTerms();
    }

    @PostMapping("/terms")
    @ResponseStatus(HttpStatus.CREATED)
    CatalogDtos.TermSummary createTerm(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CatalogDtos.TermUpsertRequest request
    ) {
        return termService.createTerm(CatalogSupport.currentUserId(jwt), request);
    }

    @PutMapping("/terms/{termId}")
    CatalogDtos.TermSummary updateTerm(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long termId,
            @Valid @RequestBody CatalogDtos.TermUpsertRequest request
    ) {
        return termService.updateTerm(CatalogSupport.currentUserId(jwt), termId, request);
    }

    // ---- Course Directory ----
    @GetMapping("/courses")
    List<CatalogDtos.CourseItem> listCourses(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String department,
            @RequestParam(required = false) String category
    ) {
        return courseService.listCourses(keyword, department, category);
    }

    @PostMapping("/courses")
    @ResponseStatus(HttpStatus.CREATED)
    CatalogDtos.CourseItem createCourse(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CatalogDtos.CourseUpsertRequest request
    ) {
        return courseService.createCourse(CatalogSupport.currentUserId(jwt), request);
    }

    @PutMapping("/courses/{courseId}")
    CatalogDtos.CourseItem updateCourse(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long courseId,
            @Valid @RequestBody CatalogDtos.CourseUpsertRequest request
    ) {
        return courseService.updateCourse(CatalogSupport.currentUserId(jwt), courseId, request);
    }

    // ---- Sections, Scheduling, Publish Preview, Close & Cancel ----
    @GetMapping("/sections")
    List<CatalogDtos.SectionItem> listSections(
            @RequestParam(required = false) Long termId,
            @RequestParam(required = false) CatalogEnums.SectionStatus status,
            @RequestParam(required = false) String keyword
    ) {
        return sectionService.listSections(termId, status, keyword);
    }

    @GetMapping("/sections/{sectionId}")
    CatalogDtos.SectionItem getSection(@PathVariable long sectionId) {
        return sectionService.getSection(sectionId);
    }

    @PostMapping("/sections")
    @ResponseStatus(HttpStatus.CREATED)
    CatalogDtos.SectionItem createSection(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CatalogDtos.SectionUpsertRequest request
    ) {
        return sectionService.createSection(CatalogSupport.currentUserId(jwt), request);
    }

    @PutMapping("/sections/{sectionId}")
    CatalogDtos.SectionItem updateSection(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long sectionId,
            @Valid @RequestBody CatalogDtos.SectionUpsertRequest request
    ) {
        return sectionService.updateSection(CatalogSupport.currentUserId(jwt), sectionId, request);
    }

    @GetMapping("/sections/{sectionId}/publish-preview")
    CatalogDtos.PublishPreviewResponse previewPublish(@PathVariable long sectionId) {
        return sectionService.previewPublish(sectionId);
    }

    @PostMapping("/sections/{sectionId}/publish")
    CatalogDtos.SectionItem publishSection(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long sectionId
    ) {
        return sectionService.publishSection(CatalogSupport.currentUserId(jwt), sectionId);
    }

    @GetMapping("/sections/{sectionId}/impact")
    CatalogDtos.SectionImpactResponse getSectionImpact(@PathVariable long sectionId) {
        return sectionService.getSectionImpact(sectionId);
    }

    @PostMapping("/sections/{sectionId}/close")
    CatalogDtos.SectionItem closeSection(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long sectionId,
            @Valid @RequestBody CatalogDtos.CloseSectionRequest request
    ) {
        return sectionService.closeSection(CatalogSupport.currentUserId(jwt), sectionId, request);
    }

    @PostMapping("/sections/{sectionId}/cancel")
    CatalogDtos.CancelSectionResult cancelSection(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long sectionId,
            @Valid @RequestBody CatalogDtos.CancelSectionRequest request
    ) {
        return sectionService.cancelSection(CatalogSupport.currentUserId(jwt), sectionId, request);
    }

    // ---- Audit Activities ----
    @GetMapping("/activities")
    List<CatalogDtos.ActivityItem> listActivities(
            @RequestParam(required = false) Long sectionId,
            @RequestParam(defaultValue = "50") int limit
    ) {
        return sectionService.listActivities(sectionId, limit);
    }
}
