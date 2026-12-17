package edu.course.identity;

import edu.course.shared.DomainException;
import edu.course.shared.ErrorCode;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.Locale;

@RestController
@RequestMapping(path = "/auth/{portal}", headers = "X-Requested-With=CourseManagementSystem")
class SessionController {
    private final SessionService sessions;
    private final AccountService accounts;

    SessionController(SessionService sessions, AccountService accounts) {
        this.sessions = sessions;
        this.accounts = accounts;
    }

    record Login(
            @NotBlank @Size(max = 120) String username,
            @NotBlank @Size(max = 120) String password,
            @Size(max = 64) String captchaId,
            @Size(max = 16) String captchaCode) {}

    record ChangePassword(
            @NotBlank @Size(max = 120) String currentPassword,
            @NotBlank @Size(max = 120) String newPassword) {}

    record ResetPassword(
            @NotBlank @Size(max = 120) String email,
            @NotBlank @Size(max = 16) String emailCode,
            @NotBlank @Size(max = 120) String newPassword) {}

    @io.swagger.v3.oas.annotations.security.SecurityRequirements
    @Parameter(
            name = "X-Requested-With",
            in = ParameterIn.HEADER,
            required = true,
            schema = @Schema(type = "string", allowableValues = "CourseManagementSystem"))
    @PostMapping("/login")
    ResponseEntity<SessionService.Session> login(
            @PathVariable String portal,
            @Valid @RequestBody Login input,
            HttpServletRequest request) {
        return response(
                portal,
                sessions.login(
                        role(portal),
                        input.username(),
                        input.password(),
                        input.captchaId(),
                        input.captchaCode()),
                request);
    }

    @io.swagger.v3.oas.annotations.security.SecurityRequirements
    @Parameter(
            name = "X-Requested-With",
            in = ParameterIn.HEADER,
            required = true,
            schema = @Schema(type = "string", allowableValues = "CourseManagementSystem"))
    @PostMapping("/refresh")
    ResponseEntity<SessionService.Session> refresh(
            @PathVariable String portal,
            @CookieValue(value = "course_refresh", required = false) String token,
            HttpServletRequest request) {
        return response(portal, sessions.refresh(role(portal), token), request);
    }

    @io.swagger.v3.oas.annotations.security.SecurityRequirements
    @Parameter(
            name = "X-Requested-With",
            in = ParameterIn.HEADER,
            required = true,
            schema = @Schema(type = "string", allowableValues = "CourseManagementSystem"))
    @PostMapping("/logout")
    ResponseEntity<Void> logout(
            @PathVariable String portal,
            @CookieValue(value = "course_refresh", required = false) String token,
            HttpServletRequest request) {
        sessions.logout(role(portal), token);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookie(portal, "", Duration.ZERO, request))
                .build();
    }

    @PostMapping("/password")
    ResponseEntity<SessionService.Session> changePassword(
            @PathVariable String portal,
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ChangePassword input,
            HttpServletRequest request) {
        Role targetRole = role(portal);
        ensureMatchingRole(jwt, targetRole);
        var issued =
                accounts.changePassword(
                        Actor.id(jwt),
                        targetRole,
                        new AccountService.ChangePasswordInput(
                                input.currentPassword(), input.newPassword()));
        return response(portal, issued, request);
    }

    @PostMapping("/revoke-others")
    ResponseEntity<SessionService.Session> revokeOthers(
            @PathVariable String portal,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest request) {
        Role targetRole = role(portal);
        ensureMatchingRole(jwt, targetRole);
        return response(portal, accounts.revokeOtherSessions(Actor.id(jwt), targetRole), request);
    }

    @io.swagger.v3.oas.annotations.security.SecurityRequirements
    @PostMapping("/password/reset")
    ResponseEntity<Void> resetPassword(
            @PathVariable String portal,
            @Valid @RequestBody ResetPassword input,
            HttpServletRequest request) {
        accounts.resetPasswordByEmail(
                role(portal),
                new AccountService.ResetPasswordInput(
                        input.email(), input.emailCode(), input.newPassword()),
                CaptchaService.extractClientIp(request));
        return ResponseEntity.noContent().build();
    }

    static ResponseEntity<SessionService.Session> sessionResponse(
            HttpStatus status,
            String portal,
            SessionService.Issued issued,
            HttpServletRequest request) {
        return ResponseEntity.status(status)
                .cacheControl(CacheControl.noStore())
                .header(
                        HttpHeaders.SET_COOKIE,
                        cookie(portal, issued.refresh(), SessionService.REFRESH_TTL, request))
                .body(issued.session());
    }

    private ResponseEntity<SessionService.Session> response(
            String portal, SessionService.Issued issued, HttpServletRequest request) {
        return sessionResponse(HttpStatus.OK, portal, issued, request);
    }

    static String cookie(String portal, String token, Duration age, HttpServletRequest request) {
        return ResponseCookie.from("course_refresh", token)
                .path("/api/auth/" + portal)
                .httpOnly(true)
                .secure(request.isSecure())
                .sameSite("Strict")
                .maxAge(age)
                .build()
                .toString();
    }

    private static void ensureMatchingRole(Jwt jwt, Role targetRole) {
        String claimed = jwt.getClaimAsString("role");
        if (claimed == null || !claimed.equalsIgnoreCase(targetRole.name())) {
            throw new DomainException(ErrorCode.FORBIDDEN, "当前登录身份与操作入口不匹配");
        }
    }

    private static Role role(String portal) {
        try {
            return Role.valueOf(portal.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new DomainException(ErrorCode.NOT_FOUND, "登录入口不存在");
        }
    }
}
