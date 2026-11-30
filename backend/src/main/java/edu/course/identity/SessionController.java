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
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.Locale;

@io.swagger.v3.oas.annotations.security.SecurityRequirements
@RestController
@RequestMapping(path = "/auth/{portal}", headers = "X-Requested-With=CourseManagementSystem")
class SessionController {
    private final SessionService sessions;

    SessionController(SessionService sessions) {
        this.sessions = sessions;
    }

    record Login(
            @NotBlank @Size(max = 100) String username,
            @NotBlank @Size(max = 120) String password) {}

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
                portal, sessions.login(role(portal), input.username(), input.password()), request);
    }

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

    private ResponseEntity<SessionService.Session> response(
            String portal, SessionService.Issued issued, HttpServletRequest request) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(
                        HttpHeaders.SET_COOKIE,
                        cookie(portal, issued.refresh(), SessionService.REFRESH_TTL, request))
                .body(issued.session());
    }

    private String cookie(String portal, String token, Duration age, HttpServletRequest request) {
        return ResponseCookie.from("course_refresh", token)
                .path("/api/auth/" + portal)
                .httpOnly(true)
                .secure(request.isSecure())
                .sameSite("Strict")
                .maxAge(age)
                .build()
                .toString();
    }

    private Role role(String portal) {
        try {
            return Role.valueOf(portal.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new DomainException(ErrorCode.NOT_FOUND, "登录入口不存在");
        }
    }
}
