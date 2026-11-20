package edu.course.enrollment;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import static edu.course.enrollment.EnrollmentModels.*;

@RestController
@RequestMapping("/student")
class StudentEnrollmentController {
    private final EnrollmentService enrollment;
    StudentEnrollmentController(EnrollmentService enrollment) {
        this.enrollment=enrollment;
    }

    @GetMapping("/workspace")
    Workspace workspace(@AuthenticationPrincipal Jwt jwt,@RequestParam long termId) {
        return enrollment.workspace(Long.parseLong(jwt.getSubject()),termId);
    }

    @PutMapping("/notices/{change}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void readNotice(@AuthenticationPrincipal Jwt jwt, @PathVariable long change) {
        enrollment.markNoticeRead(Long.parseLong(jwt.getSubject()), change);
    }

    @GetMapping("/enrollment-events")
    java.util.List<Event> events(@AuthenticationPrincipal Jwt jwt, @RequestParam long termId) {
        return enrollment.events(Long.parseLong(jwt.getSubject()),termId);
    }

    @PutMapping("/enrollments/{section}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void enroll(@AuthenticationPrincipal Jwt jwt,@PathVariable long section) {
        enrollment.change(Long.parseLong(jwt.getSubject()),section,true);
    }

    @DeleteMapping("/enrollments/{section}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void drop(@AuthenticationPrincipal Jwt jwt,@PathVariable long section) {
        enrollment.change(Long.parseLong(jwt.getSubject()),section,false);
    }
}
