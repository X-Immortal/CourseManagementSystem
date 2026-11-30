package edu.course.catalog;

import static edu.course.catalog.CatalogModels.*;

import edu.course.identity.Actor;

import jakarta.validation.Valid;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
class DirectoryController {
    private final DirectoryService directory;

    DirectoryController(DirectoryService directory) {
        this.directory = directory;
    }

    @GetMapping("/terms")
    List<Term> terms() {
        return directory.terms();
    }

    @PostMapping("/admin/terms")
    long createTerm(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody TermForm form) {
        return directory.saveTerm(Actor.id(jwt), null, form);
    }

    @PutMapping("/admin/terms/{id}")
    long editTerm(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id,
            @Valid @RequestBody TermForm form) {
        return directory.saveTerm(Actor.id(jwt), id, form);
    }

    @GetMapping("/admin/courses")
    List<Course> courses() {
        return directory.courses();
    }

    @PostMapping("/admin/courses")
    long createCourse(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CourseForm form) {
        return directory.saveCourse(Actor.id(jwt), null, form);
    }

    @PutMapping("/admin/courses/{id}")
    long editCourse(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id,
            @Valid @RequestBody CourseForm form) {
        return directory.saveCourse(Actor.id(jwt), id, form);
    }
}
