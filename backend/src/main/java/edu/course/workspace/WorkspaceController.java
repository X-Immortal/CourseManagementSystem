package edu.course.workspace;

import edu.course.identity.Actor;
import edu.course.identity.Role;
import edu.course.shared.AuditAction;
import edu.course.shared.DomainException;
import edu.course.shared.ErrorCode;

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
    private final WorkspaceMapper mapper;

    WorkspaceController(WorkspaceMapper mapper) {
        this.mapper = mapper;
    }

    @GetMapping("/workspace-context")
    WorkspaceMapper.Context context(@AuthenticationPrincipal Jwt jwt, @RequestParam long termId) {
        var result =
                mapper.context(
                        Actor.id(jwt), jwt.getClaimAsString("role"), termId);
        if (result == null) {
            throw new DomainException(ErrorCode.NOT_FOUND, "学期不存在");
        }
        return result;
    }

    @GetMapping("/activity")
    WorkspaceMapper.Page activity(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) Long termId,
            @RequestParam(defaultValue = "") @Size(max = 100) String search,
            @RequestParam(required = false) AuditAction action,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100000) int page) {
        var role = Role.valueOf(jwt.getClaimAsString("role"));
        var entries =
                mapper.activity(
                        Actor.id(jwt),
                        role.name(),
                        termId,
                        search == null ? "" : search.strip(),
                        action == null ? null : action.name(),
                        page * 25);
        boolean more = entries.size() > 25;
        return new WorkspaceMapper.Page(more ? entries.subList(0, 25) : entries, more);
    }

    @GetMapping("/admin/overview")
    WorkspaceMapper.AdminOverview adminOverview(
            @AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) Long termId) {
        var stats = mapper.overviewStats(termId);
        var entries = mapper.activity(Actor.id(jwt), Role.ADMIN.name(), null, "", null, 0);
        var recent = entries.size() > 8 ? entries.subList(0, 8) : entries;
        return new WorkspaceMapper.AdminOverview(stats, recent);
    }
}
