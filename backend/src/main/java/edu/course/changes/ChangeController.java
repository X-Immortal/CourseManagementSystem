package edu.course.changes;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import static edu.course.changes.ChangeModels.*;

@RestController
class ChangeController {
    private final ChangeService changes;
    ChangeController(ChangeService changes) { this.changes=changes; }

    @GetMapping("/teacher/changes")
    Board teacherBoard(@RequestParam long termId,@AuthenticationPrincipal Jwt jwt) {
        return changes.board(termId,Long.valueOf(jwt.getSubject()));
    }
    @GetMapping("/admin/changes")
    Board adminBoard(@RequestParam long termId) { return changes.board(termId,null); }
    @PostMapping("/teacher/changes")
    @ResponseStatus(HttpStatus.CREATED)
    long propose(@RequestBody Request request,@AuthenticationPrincipal Jwt jwt) {
        return changes.submit(request,Long.parseLong(jwt.getSubject()),false);
    }
    @PostMapping("/admin/changes")
    @ResponseStatus(HttpStatus.CREATED)
    long publish(@RequestBody Request request,@AuthenticationPrincipal Jwt jwt) {
        return changes.submit(request,Long.parseLong(jwt.getSubject()),true);
    }
    @PostMapping("/admin/changes/{id}/decision")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void decide(@PathVariable long id,@RequestBody Decision decision,@AuthenticationPrincipal Jwt jwt) {
        changes.confirm(id,decision,Long.parseLong(jwt.getSubject()));
    }
}
