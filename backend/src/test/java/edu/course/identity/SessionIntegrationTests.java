package edu.course.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import edu.course.support.IntegrationSupport;
import org.junit.jupiter.api.Test;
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

    @Test
    void concurrentRefreshConsumesExactlyOneCredentialAndRejectsReplay() throws Exception {
        String oldKey = key(student);
        assertThat(redis.opsForValue().get(oldKey)).isEqualTo(Long.toString(student.id()));
        var results = race(
                () -> raw(null, "POST", "/auth/student/refresh", null, student.refresh()),
                () -> raw(null, "POST", "/auth/student/refresh", null, student.refresh()));
        assertThat(results).extracting(r -> r.getResponse().getStatus()).containsExactlyInAnyOrder(200, 401);
        assertThat(redis.hasKey(oldKey)).isFalse();
        var winner = results.stream().filter(r -> r.getResponse().getStatus() == 200).findFirst().orElseThrow();
        var next = new Session(student.id(), student.username(), "student", body(winner).path("accessToken").asText(),
                refreshCookie(winner));
        assertThat(next.refresh().getValue()).isNotEqualTo(student.refresh().getValue());
        assertThat(redis.opsForValue().get(key(next))).isEqualTo(Long.toString(student.id()));
        assertThat(redis.getExpire(key(next))).isBetween(604_700L, 604_800L);
        assertStatus(raw(null, "POST", "/auth/student/refresh", null, student.refresh()), 401);
        call(next, "GET", "/terms", null, 200);
        assertStatus(raw(null, "POST", "/auth/student/refresh", null, next.refresh()), 200);
    }

    @Test
    void logoutAndWrongPortalRefreshLeaveOtherPortalSessionsUsable() throws Exception {
        assertStatus(raw(null, "POST", "/auth/admin/refresh", null, student.refresh()), 401);
        assertThat(redis.hasKey(key(student))).isTrue();
        var logout = raw(null, "POST", "/auth/student/logout", null, student.refresh());
        assertStatus(logout, 204);
        assertThat(refreshCookie(logout).getMaxAge()).isZero();
        assertThat(refreshCookie(logout).getPath()).isEqualTo("/api/auth/student");
        assertThat(redis.hasKey(key(student))).isFalse();
        assertStatus(raw(null, "POST", "/auth/student/refresh", null, student.refresh()), 401);
        for (var session : List.of(teacher, admin)) {
            assertThat(redis.hasKey(key(session))).isTrue();
            assertStatus(raw(null, "POST", "/auth/" + session.role() + "/refresh", null, session.refresh()), 200);
        }
    }

    private String key(Session session) throws Exception {
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(session.refresh().getValue().getBytes(StandardCharsets.US_ASCII));
        return "course:refresh:" + session.role().toUpperCase(java.util.Locale.ROOT) + ":" + HexFormat.of().formatHex(hash);
    }
}
