package edu.course.schoolsync;

import edu.course.identity.Actor;
import edu.course.schoolsync.SchoolSyncModels.AdminProgramSyncRequest;
import edu.course.schoolsync.SchoolSyncModels.StartSyncResponse;
import edu.course.schoolsync.SchoolSyncModels.SyncRunView;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/school-sync/programs")
public class AdminSchoolSyncController {
    private final SchoolSyncService service;

    public AdminSchoolSyncController(SchoolSyncService service) {
        this.service = service;
    }

    @PostMapping("/start")
    public StartSyncResponse start(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody(required = false) AdminProgramSyncRequest request) {
        return service.startAdminProgramSync(
                Actor.id(jwt),
                request == null ? null : request.entryYears(),
                request == null ? null : request.keyword(),
                request != null && Boolean.TRUE.equals(request.fullYear()));
    }

    @GetMapping("/runs/{runId}")
    public SyncRunView run(@AuthenticationPrincipal Jwt jwt, @PathVariable long runId) {
        return service.getRun(Actor.id(jwt), runId);
    }
}
