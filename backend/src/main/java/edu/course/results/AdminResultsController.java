package edu.course.results;

import static edu.course.results.ResultModels.*;

import edu.course.identity.Actor;

import jakarta.validation.Valid;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/admin/results")
public class AdminResultsController {
    private final ResultQueries query;
    private final ResultService service;

    public AdminResultsController(ResultQueries query, ResultService service) {
        this.query = query;
        this.service = service;
    }

    @GetMapping
    public List<Entry> list(@RequestParam long termId) {
        return query.entries(termId);
    }

    @GetMapping("/{id}/history")
    public List<Change> history(@PathVariable long id) {
        return query.history(id, null);
    }

    @PostMapping
    public long register(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Register input) {
        return service.register(Actor.id(jwt), input);
    }

    @PostMapping("/{id}/confirm")
    public void confirm(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id,
            @Valid @RequestBody Review input) {
        service.confirm(Actor.id(jwt), id, input.decision());
    }

    @PostMapping("/{id}/return")
    public void sendBack(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id,
            @Valid @RequestBody Reason input) {
        service.sendBack(Actor.id(jwt), id, input.reason());
    }

    @PostMapping("/{id}/correct")
    public void correct(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id,
            @Valid @RequestBody Correction input) {
        service.correct(Actor.id(jwt), id, input);
    }
}
