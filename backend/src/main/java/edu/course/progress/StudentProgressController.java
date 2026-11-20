package edu.course.progress;

import static edu.course.progress.ProgressDtos.*;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/student/progress")
class StudentProgressController {
    private final StudentProgressService progress;
    StudentProgressController(StudentProgressService progress) { this.progress = progress; }

    @GetMapping
    StudentProgressOverview overview(@AuthenticationPrincipal Jwt jwt, @RequestParam(required=false) Long programId) {
        return progress.getOverview(Long.parseLong(jwt.getSubject()), programId);
    }

    @GetMapping("/results/{id}")
    ResultTraceDetail trace(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return progress.getResultTrace(Long.parseLong(jwt.getSubject()), id);
    }
}
