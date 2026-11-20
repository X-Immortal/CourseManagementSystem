package edu.course.progress;

import static edu.course.progress.ProgressDtos.*;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/teacher/progress/sections")
class TeacherProgressController {
    private final TeacherProgressService progress;
    TeacherProgressController(TeacherProgressService progress) { this.progress = progress; }

    @GetMapping
    TeacherSectionListResponse sections(@AuthenticationPrincipal Jwt jwt, @RequestParam(required=false) Long termId) {
        return progress.listSections(Long.parseLong(jwt.getSubject()), termId);
    }

    @GetMapping("/{id}")
    TeacherSectionRoster roster(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return progress.getSectionRoster(Long.parseLong(jwt.getSubject()), id);
    }

    @PutMapping("/{id}/drafts")
    TeacherSectionRoster drafts(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody SaveResultsRequest request) {
        return progress.saveDrafts(Long.parseLong(jwt.getSubject()), id, request.items());
    }

    @PostMapping("/{id}/submit")
    TeacherSectionRoster submit(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody SubmitResultsRequest request) {
        return progress.submitResults(Long.parseLong(jwt.getSubject()), id, request.studentIds());
    }
}
