package edu.course.workspace;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
class WorkspaceContextController {
    private final WorkspaceContextMapper mapper;
    WorkspaceContextController(WorkspaceContextMapper mapper) { this.mapper = mapper; }

    record TermContext(long termId, String termName, String program, int changes, int results) {}

    @GetMapping("/workspace-context")
    TermContext context(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) Long termId) {
        return mapper.context(Long.parseLong(jwt.getSubject()), termId);
    }
}
