package edu.course.enrollment;

import static edu.course.enrollment.EnrollmentRecords.*;

import edu.course.identity.Actor;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/student")
class EnrollmentController {
    private final StudentEnrollment service;

    EnrollmentController(StudentEnrollment service) { this.service = service; }

    @GetMapping("/sections")
    Page search(@AuthenticationPrincipal Jwt jwt, @ParameterObject @Valid @ModelAttribute Search query) {
        return service.search(Actor.id(jwt), query);
    }

    @GetMapping("/sections/{id}")
    Entry detail(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return service.detail(Actor.id(jwt), id);
    }

    @GetMapping("/enrollment-gaps")
    List<Category> gaps(@AuthenticationPrincipal Jwt jwt, @RequestParam long termId) {
        return service.gaps(Actor.id(jwt), termId);
    }

    @GetMapping("/enrollments")
    List<Entry> official(@AuthenticationPrincipal Jwt jwt, @RequestParam long termId) {
        return service.official(Actor.id(jwt), termId);
    }

    @GetMapping("/enrollments/{id}")
    Receipt receipt(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) { return service.receipt(Actor.id(jwt), id); }

    @PutMapping("/enrollments/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void enroll(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) { service.setActive(Actor.id(jwt), id, true); }

    @DeleteMapping("/enrollments/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void drop(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) { service.setActive(Actor.id(jwt), id, false); }

    @GetMapping("/enrollment-history")
    List<Event> history(@AuthenticationPrincipal Jwt jwt, @RequestParam long termId) { return service.history(Actor.id(jwt), termId); }
}
