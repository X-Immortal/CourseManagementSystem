package edu.course.progress;

import static edu.course.progress.ProgressDtos.*;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/progress")
class AdminProgressController {
    private final AdminProgressService progress;
    AdminProgressController(AdminProgressService progress) { this.progress = progress; }

    @GetMapping("/results")
    AdminResultWorkspace results(@RequestParam(required=false) String status, @RequestParam(required=false) Long termId,
                                 @RequestParam(required=false) Long studentId, @RequestParam(required=false) String keyword) {
        return progress.getResultWorkspace(status, termId, studentId, keyword);
    }

    @PostMapping("/results")
    AdminResultItem record(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody DirectResultRequest request) {
        return progress.createDirectResult(Long.parseLong(jwt.getSubject()), request);
    }

    @PostMapping("/results/{id}/confirm")
    AdminResultItem confirm(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody ConfirmResultRequest request) {
        return progress.confirmResult(Long.parseLong(jwt.getSubject()), id, request);
    }

    @PostMapping("/results/{id}/return")
    AdminResultItem returnResult(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody ReturnResultRequest request) {
        return progress.returnResult(Long.parseLong(jwt.getSubject()), id, request);
    }

    @PostMapping("/results/{id}/correct")
    AdminResultItem correct(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody CorrectResultRequest request) {
        return progress.correctResult(Long.parseLong(jwt.getSubject()), id, request);
    }

    @GetMapping("/results/{id}/corrections")
    java.util.List<CorrectionLogItem> corrections(@PathVariable long id) { return progress.listCorrections(id); }

    @PostMapping("/programs")
    AdminProgramWorkspace createProgram(@Valid @RequestBody ProgramInput input) { return progress.saveProgram(null,input); }

    @PutMapping("/programs/{id}")
    AdminProgramWorkspace updateProgram(@PathVariable long id, @Valid @RequestBody ProgramInput input) { return progress.saveProgram(id,input); }

    @GetMapping("/programs")
    AdminProgramWorkspace programs(@RequestParam(required=false) Long programId) { return progress.getProgramWorkspace(programId); }

    @PutMapping("/categories/{id}")
    AdminProgramWorkspace category(@PathVariable long id, @Valid @RequestBody UpdateCategoryRequest request) { return progress.updateCategory(id, request); }

    @PostMapping("/programs/{id}/categories")
    AdminProgramWorkspace createCategory(@PathVariable long id, @Valid @RequestBody CreateCategoryRequest request) { return progress.createCategory(id, request); }

    @PutMapping("/categories/{id}/courses")
    AdminProgramWorkspace course(@PathVariable long id, @Valid @RequestBody UpsertCategoryCourseRequest request) { return progress.upsertCategoryCourse(id, request); }

    @DeleteMapping("/categories/{id}/courses/{courseId}")
    AdminProgramWorkspace removeCourse(@PathVariable long id, @PathVariable long courseId) { return progress.deleteCategoryCourse(id, courseId); }
}
