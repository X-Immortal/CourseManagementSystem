package edu.course.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

@SpringBootTest
@AutoConfigureMockMvc
public abstract class IntegrationSupport {
    @Autowired protected MockMvc mvc;
    @Autowired protected ObjectMapper json;
    @Autowired protected JdbcClient db;

    public record Session(long id, String username, String role, String token, Cookie refresh) {}
    protected Session admin, teacher, teacher2, student, student2;

    @DynamicPropertySource
    static void temporaryServices(DynamicPropertyRegistry properties) {
        String database = required("CMS_TEST_DB_NAME");
        if (!database.matches("cms_it_[0-9a-f]{16}")) {
            throw new IllegalStateException("Run backend/test-integration.sh to create a temporary test database");
        }
        String port = required("CMS_TEST_DB_PORT");
        String redisPort = required("CMS_TEST_REDIS_PORT");
        String password = required("CMS_TEST_DB_PASSWORD");
        properties.add("spring.datasource.url", () -> "jdbc:postgresql://127.0.0.1:" + port + "/" + database);
        properties.add("spring.datasource.username", () -> "course_test");
        properties.add("spring.datasource.password", () -> password);
        properties.add("spring.data.redis.url", () -> "redis://127.0.0.1:" + redisPort + "/0");
    }

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing " + name + "; run backend/test-integration.sh");
        }
        return value;
    }

    @BeforeEach
    void createAccounts() throws Exception {
        admin = account("admin");
        teacher = account("teacher");
        teacher2 = account("teacher");
        student = account("student");
        student2 = account("student");
    }

    private Session account(String role) throws Exception {
        String username = role + "_" + UUID.randomUUID();
        long id = db.sql("""
                INSERT INTO app_user(username,password_hash,display_name,role,major,entry_year)
                SELECT ?,password_hash,?,role,major,entry_year FROM app_user WHERE username=? RETURNING id
                """).params(username, username, role).query(Long.class).single();
        var session = login(role, username);
        assertThat(session.id()).isEqualTo(id);
        return session;
    }

    protected Session login(String role, String username) throws Exception {
        var result = raw(null, "POST", "/auth/" + role + "/login",
                Map.of("username", username, "password", "CourseDemo2026!"));
        assertStatus(result, 200);
        var user = body(result).path("user");
        assertThat(user.path("username").asText()).isEqualTo(username);
        assertThat(user.path("role").asText()).isEqualTo(role.toUpperCase(java.util.Locale.ROOT));
        return new Session(user.path("id").asLong(), username, role, body(result).path("accessToken").asText(), refreshCookie(result));
    }

    protected MvcResult raw(Session session, String method, String path, Object payload, Cookie... cookies)
            throws Exception {
        var builder = request(HttpMethod.valueOf(method), "/api" + path).contextPath("/api")
                .header("X-Requested-With", "CourseManagementSystem");
        if (session != null) builder.header("Authorization", "Bearer " + session.token());
        if (payload != null) builder.contentType("application/json").content(json.writeValueAsBytes(payload));
        if (cookies.length > 0) builder.cookie(cookies);
        return mvc.perform(builder).andReturn();
    }

    protected JsonNode call(Session session, String method, String path, Object payload, int expected)
            throws Exception {
        var result = raw(session, method, path, payload);
        assertStatus(result, expected);
        return body(result);
    }

    protected void assertStatus(MvcResult result, int expected) throws Exception {
        assertThat(result.getResponse().getStatus())
                .withFailMessage("%s %s: expected %d, got %d: %s", result.getRequest().getMethod(),
                        result.getRequest().getRequestURI(), expected, result.getResponse().getStatus(),
                        result.getResponse().getContentAsString()).isEqualTo(expected);
    }

    protected JsonNode query(Session session, String path, Map<String, ?> parameters) throws Exception {
        var builder = request(HttpMethod.GET, "/api" + path).contextPath("/api")
                .header("Authorization", "Bearer " + session.token());
        parameters.forEach((name, value) -> builder.queryParam(name, value.toString()));
        var result = mvc.perform(builder).andReturn();
        assertStatus(result, 200);
        return body(result);
    }

    protected JsonNode body(MvcResult result) throws Exception {
        String content = result.getResponse().getContentAsString();
        return content.isBlank() ? json.nullNode() : json.readTree(content);
    }

    protected Cookie refreshCookie(MvcResult result) {
        return result.getResponse().getCookie("course_refresh");
    }

    protected long term() throws Exception { return term("2020-01-06"); }

    protected long term(String startsOn) throws Exception {
        return call(admin, "POST", "/admin/terms", Map.of("name", "测试学期 " + UUID.randomUUID(),
                "weekCount", 18, "startsOn", startsOn, "enrollmentOpens", "2020-01-01T00:00:00Z",
                "enrollmentCloses", "2099-01-01T00:00:00Z"), 200).asLong();
    }

    protected long course() throws Exception {
        return call(admin, "POST", "/admin/courses", Map.of("code", UUID.randomUUID().toString(),
                "name", "集成测试课程", "credits", 2, "department", "测试学院", "category", "选修",
                "description", "测试课程"), 200).asLong();
    }

    protected Map<String, Object> meeting(String room, int... weeks) {
        return Map.of("weekday", 2, "firstPeriod", 3, "lastPeriod", 4, "room", room, "weeks", weeks);
    }

    protected Map<String, Object> sectionForm(long term, long course, Session teacher, int capacity,
                                               List<?> meetings) {
        return Map.of("termId", term, "courseId", course, "teacherId", teacher.id(),
                "classCode", UUID.randomUUID().toString(), "campus", "测试校区",
                "timeKind", meetings.isEmpty() ? "FLEXIBLE" : "FIXED",
                "rules", Map.of("capacity", capacity), "meetings", meetings);
    }

    protected long section(long term, long course, Session teacher, int capacity, List<?> meetings)
            throws Exception {
        return call(admin, "POST", "/admin/sections", sectionForm(term, course, teacher, capacity, meetings), 200).asLong();
    }

    protected void publish(long section) throws Exception {
        call(admin, "POST", "/admin/sections/" + section + "/publish", null, 204);
    }

    protected void enroll(Session who, long section) throws Exception {
        call(who, "PUT", "/student/enrollments/" + section, null, 204);
    }

    protected long count(String sql, Object... params) {
        return db.sql(sql).params(params).query(Long.class).single();
    }

    protected <T> List<T> race(Callable<T> first, Callable<T> second) throws Exception {
        return race(first, second, () -> null);
    }

    protected <T> List<T> race(Callable<T> first, Callable<T> second, Callable<Void> afterStart) throws Exception {
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var tasks = List.of(first, second).stream().map(action -> executor.submit(() -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) throw new AssertionError("Concurrent start timed out");
                return action.call();
            })).toList();
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            afterStart.call();
            return List.of(tasks.get(0).get(20, TimeUnit.SECONDS), tasks.get(1).get(20, TimeUnit.SECONDS));
        }
    }
}
