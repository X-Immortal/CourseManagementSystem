package edu.course.catalog;

import static edu.course.academic.SectionStatus.*;
import static edu.course.catalog.CatalogModels.*;

import edu.course.identity.Actor;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
class OfferingController {
    private final OfferingService offerings;

    OfferingController(OfferingService offerings) {
        this.offerings = offerings;
    }

    @GetMapping("/admin/teachers")
    List<Teacher> teachers() {
        return offerings.teachers();
    }

    @GetMapping("/admin/sections")
    List<Section> adminSections(@RequestParam long termId) {
        return offerings.list(termId, null);
    }

    @GetMapping("/teacher/sections")
    List<Section> teacherSections(@AuthenticationPrincipal Jwt jwt, @RequestParam long termId) {
        return offerings.list(termId, Actor.id(jwt));
    }

    @GetMapping("/admin/sections/{id}")
    SectionDetails adminSection(@PathVariable long id) {
        return offerings.details(id, null);
    }

    @GetMapping("/teacher/sections/{id}")
    SectionDetails teacherSection(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return offerings.details(id, Actor.id(jwt));
    }

    @GetMapping("/teacher/sections/{id}/roster")
    List<Student> roster(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return offerings.roster(id, Actor.id(jwt));
    }

    @PutMapping("/teacher/sections/{id}/content")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void content(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id,
            @Valid @RequestBody Content form) {
        offerings.content(Actor.id(jwt), id, form);
    }

    @PostMapping("/admin/sections")
    long create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody SectionForm form) {
        return offerings.saveDraft(Actor.id(jwt), null, form);
    }

    @PutMapping("/admin/sections/{id}")
    long edit(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id,
            @Valid @RequestBody SectionForm form) {
        return offerings.saveDraft(Actor.id(jwt), id, form);
    }

    @PutMapping("/admin/sections/{id}/rules")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void rules(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id,
            @Valid @RequestBody Rules form) {
        offerings.rules(Actor.id(jwt), id, form);
    }

    @GetMapping("/admin/sections/{id}/preview")
    Preview preview(@PathVariable long id) {
        return offerings.preview(id);
    }

    @PostMapping("/admin/sections/{id}/publish")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void publish(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        offerings.transition(Actor.id(jwt), id, PUBLISHED, null);
    }

    @PostMapping("/admin/sections/{id}/close")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void close(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        offerings.transition(Actor.id(jwt), id, CLOSED, null);
    }

    @PostMapping("/admin/sections/{id}/cancel")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancel(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id,
            @Valid @RequestBody Cancellation form) {
        offerings.transition(Actor.id(jwt), id, CANCELLED, form.reason().strip());
    }
}
