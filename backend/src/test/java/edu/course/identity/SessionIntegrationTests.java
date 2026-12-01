package edu.course.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import edu.course.support.IntegrationSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

class SessionIntegrationTests extends IntegrationSupport {
    @Autowired StringRedisTemplate redis;
    @Autowired JwtEncoder encoder;

    @Test
    void portalsRequireMatchingAccountsAndTheRequestHeader() throws Exception {
        for (var session : List.of(student, teacher, admin)) {
            for (String portal : List.of("student", "teacher", "admin")) {
                if (!portal.equals(session.role())) {
                    call(null, "POST", "/auth/" + portal + "/login",
                            Map.of("username", session.username(), "password", "CourseDemo2026!"), 401);
                }
            }
            call(null, "POST", "/auth/" + session.role() + "/login",
                    Map.of("username", session.username(), "password", "wrong-password"), 401);
            var response = mvc.perform(post("/api/auth/" + session.role() + "/login").contextPath("/api")
                    .contentType("application/json").content(json.writeValueAsBytes(
                            Map.of("username", session.username(), "password", "CourseDemo2026!")))).andReturn();
            assertStatus(response, 404);
            assertThat(session.refresh().getPath()).isEqualTo("/api/auth/" + session.role());
            assertThat(session.refresh().isHttpOnly()).isTrue();
            assertThat(session.refresh().getAttribute("SameSite")).isEqualTo("Strict");
            assertThat(session.refresh().getMaxAge()).isEqualTo(7 * 24 * 60 * 60);
        }
    }

    @Test
    void jwtAuthenticationRejectsMissingTamperedAndExpiredTokensAndEnforcesRoles() throws Exception {
        call(null, "GET", "/terms", null, 401);
        call(student, "GET", "/terms", null, 200);
        var invalid = new Session(student.id(), student.username(), "student", "not-a-jwt", student.refresh());
        call(invalid, "GET", "/terms", null, 401);
        String[] parts = student.token().split("\\.");
        parts[2] = (parts[2].startsWith("A") ? "B" : "A") + parts[2].substring(1);
        call(new Session(student.id(), student.username(), "student", String.join(".", parts), student.refresh()),
                "GET", "/terms", null, 401);
        var claims = JwtClaimsSet.builder().subject(Long.toString(student.id())).issuer("course-management")
                .issuedAt(Instant.now().minusSeconds(600)).expiresAt(Instant.now().minusSeconds(300))
                .claim("role", "STUDENT").build();
        String expired = encoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
        call(new Session(student.id(), student.username(), "student", expired, student.refresh()),
                "GET", "/terms", null, 401);
        for (var session : List.of(student, teacher, admin)) {
            for (String role : List.of("student", "teacher", "admin")) {
                if (!role.equals(session.role())) {
                    call(session, "GET", "/" + role + "/sections?termId=2", null, 403);
                }
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"student", "teacher", "admin"})
    void concurrentRefreshConsumesExactlyOneCredentialAndRejectsReplay(String role) throws Exception {
        var current = session(role);
        String path = "/auth/" + role + "/refresh";
        String oldKey = key(current);
        assertThat(redis.opsForValue().get(oldKey)).isEqualTo(Long.toString(current.id()));
        var results = race(
                () -> raw(null, "POST", path, null, current.refresh()),
                () -> raw(null, "POST", path, null, current.refresh()));
        assertThat(results).extracting(r -> r.getResponse().getStatus()).containsExactlyInAnyOrder(200, 401);
        assertThat(redis.hasKey(oldKey)).isFalse();
        var winner = results.stream().filter(r -> r.getResponse().getStatus() == 200).findFirst().orElseThrow();
        var next = new Session(current.id(), current.username(), role, body(winner).path("accessToken").asText(),
                refreshCookie(winner));
        assertThat(body(winner).path("user").path("role").asText()).isEqualTo(role.toUpperCase(java.util.Locale.ROOT));
        assertThat(next.refresh().getValue()).isNotEqualTo(current.refresh().getValue());
        assertThat(redis.opsForValue().get(key(next))).isEqualTo(Long.toString(current.id()));
        assertThat(redis.getExpire(key(next))).isBetween(604_700L, 604_800L);
        assertStatus(raw(null, "POST", path, null, current.refresh()), 401);
        call(next, "GET", "/terms", null, 200);
        assertStatus(raw(null, "POST", path, null, next.refresh()), 200);
    }

    @ParameterizedTest
    @ValueSource(strings = {"student", "teacher", "admin"})
    void logoutAndWrongPortalRefreshLeaveOtherPortalSessionsUsable(String role) throws Exception {
        var current = session(role);
        String path = "/auth/" + role;
        String wrongPortal = role.equals("admin") ? "teacher" : "admin";
        assertStatus(raw(null, "POST", "/auth/" + wrongPortal + "/refresh", null, current.refresh()), 401);
        assertThat(redis.hasKey(key(current))).isTrue();
        var logout = raw(null, "POST", path + "/logout", null, current.refresh());
        assertStatus(logout, 204);
        assertThat(refreshCookie(logout).getMaxAge()).isZero();
        assertThat(refreshCookie(logout).getPath()).isEqualTo("/api" + path);
        assertThat(redis.hasKey(key(current))).isFalse();
        assertStatus(raw(null, "POST", path + "/refresh", null, current.refresh()), 401);
        for (var session : List.of(student, teacher, admin)) {
            if (session.role().equals(role)) continue;
            assertThat(redis.hasKey(key(session))).isTrue();
            assertStatus(raw(null, "POST", "/auth/" + session.role() + "/refresh", null, session.refresh()), 200);
        }
    }

    private Session session(String role) {
        return switch (role) {
            case "student" -> student;
            case "teacher" -> teacher;
            case "admin" -> admin;
            default -> throw new IllegalArgumentException(role);
        };
    }

    private String key(Session session) throws Exception {
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(session.refresh().getValue().getBytes(StandardCharsets.US_ASCII));
        return "course:refresh:" + session.role().toUpperCase(java.util.Locale.ROOT) + ":" + HexFormat.of().formatHex(hash);
    }
}
