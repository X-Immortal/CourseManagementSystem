package edu.course.program;

import static edu.course.program.ProgramModels.*;

import edu.course.identity.Actor;

import jakarta.validation.Valid;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/programs")
public class ProgramController {
    private final ProgramService programs;
    private final ProgramRepository catalog;

    public ProgramController(ProgramService programs, ProgramRepository catalog) {
        this.programs = programs;
        this.catalog = catalog;
    }

    @GetMapping
    public Options options() {
        return catalog.options();
    }

    @GetMapping("/{id}")
    public Plan plan(@PathVariable long id) {
        return catalog.plan(id);
    }

    @PostMapping
    public long publish(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody NewVersion input) {
        return programs.publish(Actor.id(jwt), input);
    }

    @PutMapping("/students/{id}")
    public void bind(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id,
            @Valid @RequestBody Binding input) {
        programs.bind(Actor.id(jwt), id, input.versionId());
    }
}
