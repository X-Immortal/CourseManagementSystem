package edu.course.results;

import static edu.course.results.ResultModels.*;

import edu.course.identity.Actor;

import jakarta.validation.Valid;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/teacher/results")
public class TeacherResultsController {
    private final ResultService service;

    public TeacherResultsController(ResultService service) {
        this.service = service;
    }

    @GetMapping("/sections")
    public List<Section> sections(@AuthenticationPrincipal Jwt jwt, @RequestParam long termId) {
        return service.sections(Actor.id(jwt), termId);
    }

    @GetMapping("/sections/{section}/roster")
    public List<Roster> roster(@AuthenticationPrincipal Jwt jwt, @PathVariable long section) {
        return service.roster(Actor.id(jwt), section);
    }

    @PutMapping("/sections/{section}/students/{student}")
    public long save(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long section,
            @PathVariable long student,
            @Valid @RequestBody Grade grade) {
        return service.teacherGrade(Actor.id(jwt), section, student, grade, false);
    }

    @PostMapping("/sections/{section}/students/{student}/submit")
    public long submit(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long section,
            @PathVariable long student,
            @Valid @RequestBody Grade grade) {
        return service.teacherGrade(Actor.id(jwt), section, student, grade, true);
    }
}
