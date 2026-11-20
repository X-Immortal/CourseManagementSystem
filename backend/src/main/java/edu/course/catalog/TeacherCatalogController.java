package edu.course.catalog;

import java.util.List;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/teacher/sections")
class TeacherCatalogController {
    private final TeacherCatalogService service;

    TeacherCatalogController(TeacherCatalogService service) {
        this.service = service;
    }

    @GetMapping
    List<CatalogDtos.SectionItem> listMySections(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) Long termId
    ) {
        return service.listMySections(CatalogSupport.currentUserId(jwt), termId);
    }

    @GetMapping("/{sectionId}")
    CatalogDtos.SectionItem getMySection(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long sectionId
    ) {
        return service.getMySection(CatalogSupport.currentUserId(jwt), sectionId);
    }

    @GetMapping("/{sectionId}/roster")
    CatalogDtos.RosterResponse getMyRoster(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long sectionId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) CatalogEnums.EnrollmentSource source,
            @RequestParam(required = false) String major,
            @RequestParam(required = false) Integer entryYear
    ) {
        return service.getMyRoster(
                CatalogSupport.currentUserId(jwt),
                sectionId,
                keyword,
                source,
                major,
                entryYear
        );
    }

    @PutMapping("/{sectionId}/content")
    CatalogDtos.SectionItem updateMySectionContent(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long sectionId,
            @Valid @RequestBody CatalogDtos.TeacherContentUpdateRequest request
    ) {
        return service.updateMySectionContent(CatalogSupport.currentUserId(jwt), sectionId, request);
    }
}
