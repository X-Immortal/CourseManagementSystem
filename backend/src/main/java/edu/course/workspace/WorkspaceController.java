package edu.course.workspace;

import edu.course.identity.Actor;
import edu.course.identity.Role;
import edu.course.shared.AuditAction;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class WorkspaceController {
    private final WorkspaceQueries queries;

    WorkspaceController(WorkspaceQueries queries) {
        this.queries = queries;
    }

    @GetMapping("/workspace-context")
    WorkspaceQueries.Context context(@AuthenticationPrincipal Jwt jwt, @RequestParam long termId) {
        return queries.context(Actor.id(jwt), Role.valueOf(jwt.getClaimAsString("role")), termId);
    }

    @GetMapping("/activity")
    WorkspaceQueries.Page activity(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) Long termId,
            @RequestParam(defaultValue = "") @Size(max = 100) String search,
            @RequestParam(required = false) AuditAction action,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100000) int page) {
        return queries.activity(
                Actor.id(jwt),
                Role.valueOf(jwt.getClaimAsString("role")),
                termId,
                search,
                action,
                page);
    }
}
