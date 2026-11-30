package edu.course.changes;

import static edu.course.changes.ChangeModels.*;

import edu.course.identity.Actor;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
class ChangeController {
    private final ChangeService changes;

    ChangeController(ChangeService changes) {
        this.changes = changes;
    }

    @GetMapping("/teacher/changes")
    Board teacher(@RequestParam long termId, @AuthenticationPrincipal Jwt jwt) {
        return changes.board(termId, Actor.id(jwt));
    }

    @GetMapping("/admin/changes")
    Board admin(@RequestParam long termId) {
        return changes.board(termId, null);
    }

    @PostMapping("/teacher/changes")
    @ResponseStatus(HttpStatus.CREATED)
    long propose(@Valid @RequestBody Request input, @AuthenticationPrincipal Jwt jwt) {
        return changes.submit(input, Actor.id(jwt), false);
    }

    @PostMapping("/admin/changes")
    @ResponseStatus(HttpStatus.CREATED)
    long publish(@Valid @RequestBody Request input, @AuthenticationPrincipal Jwt jwt) {
        return changes.submit(input, Actor.id(jwt), true);
    }

    @PostMapping("/admin/changes/{id}/decision")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void decide(
            @PathVariable long id,
            @Valid @RequestBody Decision input,
            @AuthenticationPrincipal Jwt jwt) {
        changes.review(id, input, Actor.id(jwt));
    }

    @GetMapping("/student/notices")
    List<Notice> notices(@RequestParam long termId, @AuthenticationPrincipal Jwt jwt) {
        return changes.notices(Actor.id(jwt), termId);
    }

    @PutMapping("/student/notices/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void read(@PathVariable long id, @AuthenticationPrincipal Jwt jwt) {
        changes.read(Actor.id(jwt), id);
    }
}
