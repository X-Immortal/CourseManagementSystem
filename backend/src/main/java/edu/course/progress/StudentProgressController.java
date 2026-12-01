package edu.course.progress;

import edu.course.identity.Actor;
import edu.course.results.ResultModels.Change;
import edu.course.results.ResultService;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/student/progress")
public class StudentProgressController {
    private final ResultService results;
    private final ProgressService progress;

    public StudentProgressController(ResultService results, ProgressService progress) {
        this.results = results;
        this.progress = progress;
    }

    @GetMapping
    public ProgressModels.Overview overview(
            @AuthenticationPrincipal Jwt jwt, @RequestParam long termId) {
        return progress.overview(Actor.id(jwt), termId);
    }

    @GetMapping("/results/{id}/history")
    public List<Change> history(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return results.history(id, Actor.id(jwt));
    }
}
