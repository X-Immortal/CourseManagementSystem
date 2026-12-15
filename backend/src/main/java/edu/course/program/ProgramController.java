package edu.course.program;

import static edu.course.program.ProgramModels.*;

import edu.course.identity.Actor;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/admin/programs")
public class ProgramController {
    private final ProgramService programs;

    public ProgramController(ProgramService programs) {
        this.programs = programs;
    }

    @GetMapping
    public Options options() {
        return programs.options();
    }

    @GetMapping("/{id}")
    public Plan plan(@PathVariable long id) {
        return programs.plan(id);
    }

    @GetMapping("/{id}/export")
    public Plan export(@PathVariable long id) {
        return programs.plan(id);
    }

    @GetMapping("/course-groups")
    public List<CourseGroup> groups() {
        return programs.groups();
    }

    @PutMapping("/course-groups")
    public List<CourseGroup> saveGroups(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody List<@NotNull @Valid NewCourseGroup> groups) {
        return programs.saveGroups(Actor.id(jwt), groups);
    }

    @PostMapping
    public long publish(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody NewVersion input) {
        return programs.publish(Actor.id(jwt), input);
    }

    @PostMapping("/import")
    public long importPlan(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody NewVersion input) {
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
