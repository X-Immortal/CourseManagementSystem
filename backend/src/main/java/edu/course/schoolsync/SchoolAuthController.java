package edu.course.schoolsync;

import edu.course.schoolsync.SchoolAuthGatewayService.AuthSession;
import edu.course.schoolsync.SchoolAuthGatewayService.ProxyResult;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
@RequestMapping("/school-sync")
public class SchoolAuthController {
    private static final Logger log = LoggerFactory.getLogger(SchoolAuthController.class);

    private final SchoolAuthGatewayService gateway;
    private final SchoolSyncService syncService;

    public SchoolAuthController(
            SchoolAuthGatewayService gateway, @Lazy SchoolSyncService syncService) {
        this.gateway = gateway;
        this.syncService = syncService;
    }

    @GetMapping("/auth/start")
    public ResponseEntity<Void> startAuth(@RequestParam("state") String state) {
        AuthSession session = gateway.consumeState(state);
        if (session == null) {
            return ResponseEntity.status(HttpStatus.FOUND)
                    .location(URI.create("/student/workspace?syncError=auth_expired"))
                    .build();
        }
        ResponseCookie cookie =
                ResponseCookie.from(SchoolAuthGatewayService.SESSION_COOKIE, session.sessionId)
                        .httpOnly(true)
                        .path("/")
                        .sameSite("Lax")
                        .maxAge(300)
                        .build();
        return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .location(URI.create(gateway.buildCasLoginRedirect(session.mode)))
                .build();
    }

    @RequestMapping("/cas/authserver/**")
    public ResponseEntity<byte[]> proxyCas(HttpServletRequest request) {
        String sessionId = readSessionCookie(request);
        AuthSession session = gateway.findBySessionId(sessionId);
        if (session == null) {
            return ResponseEntity.status(HttpStatus.FOUND)
                    .location(URI.create("/student/workspace?syncError=auth_expired"))
                    .build();
        }

        String uri = request.getRequestURI();
        int idx = uri.indexOf("/authserver");
        String upstreamPath = idx >= 0 ? uri.substring(idx) : "/authserver/login";

        try {
            byte[] body = "POST".equalsIgnoreCase(request.getMethod()) ? request.getInputStream().readAllBytes() : null;
            ProxyResult result =
                    gateway.proxyAuthServer(
                            session,
                            request.getMethod(),
                            upstreamPath,
                            request.getQueryString(),
                            request.getContentType(),
                            request.getHeader("Accept"),
                            request.getHeader("X-Requested-With"),
                            body);

            if (result.authCompleted()) {
                gateway.destroySession(session);
                String redirectUrl;
                if (session.mode == SchoolAuthGatewayService.SyncMode.ADMIN_PROGRAMS) {
                    syncService.dispatchAdminProgramSync(
                            session.runId,
                            session.studentId,
                            session.targetYears,
                            session.targetKeyword,
                            session.fullYear,
                            session.jar);
                    redirectUrl = "/admin/programs?programSyncRunId=" + session.runId;
                } else {
                    syncService.dispatchLiveSync(session.runId, session.studentId, session.jar);
                    redirectUrl = "/student/workspace?syncRunId=" + session.runId;
                }
                ResponseCookie clearCookie =
                        ResponseCookie.from(SchoolAuthGatewayService.SESSION_COOKIE, "")
                                .httpOnly(true)
                                .path("/")
                                .sameSite("Lax")
                                .maxAge(0)
                                .build();
                return ResponseEntity.status(HttpStatus.FOUND)
                        .header(HttpHeaders.SET_COOKIE, clearCookie.toString())
                        .location(URI.create(redirectUrl))
                        .build();
            }

            if (result.redirectLocation() != null) {
                return ResponseEntity.status(result.status())
                        .location(URI.create(result.redirectLocation()))
                        .build();
            }

            return ResponseEntity.status(result.status())
                    .header(HttpHeaders.CONTENT_TYPE, result.contentType())
                    .body(result.body());
        } catch (Exception e) {
            log.warn("南大认证中转请求异常: {}", e.getMessage());
            gateway.destroySession(session);
            session.jar.clear();
            syncService.markFailed(session.runId, "南大认证过程失败，请重试");
            String errorRedirect =
                    session.mode == SchoolAuthGatewayService.SyncMode.ADMIN_PROGRAMS
                            ? "/admin/programs?programSyncRunId=" + session.runId
                            : "/student/workspace?syncRunId=" + session.runId;
            return ResponseEntity.status(HttpStatus.FOUND)
                    .location(URI.create(errorRedirect))
                    .build();
        }
    }

    private static String readSessionCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) return null;
        for (Cookie c : cookies) {
            if (SchoolAuthGatewayService.SESSION_COOKIE.equals(c.getName())) {
                return c.getValue();
            }
        }
        return null;
    }
}
