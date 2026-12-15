package edu.course.schoolsync;

import edu.course.identity.Actor;
import edu.course.schoolsync.SchoolSyncModels.StartSyncResponse;
import edu.course.schoolsync.SchoolSyncModels.SyncRunView;
import edu.course.schoolsync.SchoolSyncModels.SyncStatusView;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/student/school-sync")
public class SchoolSyncController {
    private final SchoolSyncService service;

    public SchoolSyncController(SchoolSyncService service) {
        this.service = service;
    }

    @PostMapping("/start")
    public StartSyncResponse start(@AuthenticationPrincipal Jwt jwt) {
        return service.startSync(Actor.id(jwt));
    }

    @GetMapping("/runs/{runId}")
    public SyncRunView run(@AuthenticationPrincipal Jwt jwt, @PathVariable long runId) {
        return service.getRun(Actor.id(jwt), runId);
    }

    @GetMapping("/status")
    public SyncStatusView status(@AuthenticationPrincipal Jwt jwt) {
        return service.getStatus(Actor.id(jwt));
    }

    @DeleteMapping("/snapshot")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clear(@AuthenticationPrincipal Jwt jwt) {
        service.clearSnapshot(Actor.id(jwt));
    }
}
