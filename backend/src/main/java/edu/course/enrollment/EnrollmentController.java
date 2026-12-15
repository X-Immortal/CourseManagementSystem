package edu.course.enrollment;

import static edu.course.enrollment.EnrollmentRecords.*;

import edu.course.identity.Actor;

import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;

import jakarta.validation.Valid;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/student")
class EnrollmentController {
    private final StudentEnrollment service;

    EnrollmentController(StudentEnrollment service) {
        this.service = service;
    }

    @GetMapping("/section-filters")
    FilterOptions filterOptions(@RequestParam long termId) {
        return service.filterOptions(termId);
    }

    @GetMapping("/sections")
    Page search(
            @AuthenticationPrincipal Jwt jwt,
            @ParameterObject @Valid @ModelAttribute Search query) {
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

    @GetMapping("/recommendations")
    RecommendationResponse recommendations(
            @AuthenticationPrincipal Jwt jwt, @RequestParam long termId) {
        return service.recommendations(Actor.id(jwt), termId);
    }

    @GetMapping("/enrollments")
    List<Entry> official(@AuthenticationPrincipal Jwt jwt, @RequestParam long termId) {
        return service.official(Actor.id(jwt), termId);
    }

    @GetMapping("/enrollments/{id}")
    Receipt receipt(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return service.receipt(Actor.id(jwt), id);
    }

    @PutMapping("/enrollments/{id}")
    @ApiResponse(
            responseCode = "409",
            description = "提交时的业务规则阻止此次操作",
            content =
                    @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ProblemDetail.class),
                            examples =
                                    @ExampleObject(
                                            value =
                                                    """
                                                    {"status":409,"code":"CONFLICT","detail":"本班名额已满","reasons":[{"kind":"FULL","message":"本班名额已满"}]}
                                                    """)))
    @ApiResponse(responseCode = "204", description = "正式关系已达到请求状态")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void enroll(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        service.setActive(Actor.id(jwt), id, true);
    }

    @DeleteMapping("/enrollments/{id}")
    @ApiResponse(
            responseCode = "409",
            description = "提交时的业务规则阻止此次操作",
            content =
                    @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ProblemDetail.class),
                            examples =
                                    @ExampleObject(
                                            value =
                                                    """
                                                    {"status":409,"code":"CONFLICT","detail":"指选课程不可自助退选","reasons":[{"kind":"ASSIGNED","message":"指选课程不可自助退选"}]}
                                                    """)))
    @ApiResponse(responseCode = "204", description = "正式关系已达到请求状态")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void drop(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        service.setActive(Actor.id(jwt), id, false);
    }

    @GetMapping("/enrollment-history")
    List<Event> history(@AuthenticationPrincipal Jwt jwt, @RequestParam long termId) {
        return service.history(Actor.id(jwt), termId);
    }
}
