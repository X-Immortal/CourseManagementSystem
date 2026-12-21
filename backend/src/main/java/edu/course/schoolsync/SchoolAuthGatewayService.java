package edu.course.schoolsync;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 轻量级三域名白名单 CAS 认证中转服务：
 * 仅在 authserver.nju.edu.cn / ehall.nju.edu.cn / ehallapp.nju.edu.cn 间流转，
 * 换票完成后立即销毁 CASTGC，不记录表单体与密码。
 */
@Service
public class SchoolAuthGatewayService {
    private static final Logger log = LoggerFactory.getLogger(SchoolAuthGatewayService.class);
    public static final String SESSION_COOKIE = "CMS_SCHOOL_AUTH";
    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    private static final Set<String> TEXT_CONTENT_TYPES =
            Set.of("text/", "application/javascript", "application/json", "application/x-javascript");

    private final SchoolSyncProperties props;
    private final HttpClient http;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, AuthSession> byState = new ConcurrentHashMap<>();
    private final Map<String, AuthSession> bySessionId = new ConcurrentHashMap<>();

    public SchoolAuthGatewayService(SchoolSyncProperties props) {
        this.props = props;
        this.http =
                HttpClient.newBuilder()
                        .connectTimeout(Duration.ofMillis(props.getConnectTimeoutMs()))
                        .followRedirects(HttpClient.Redirect.NEVER)
                        .build();
    }

    public enum SyncMode {
        STUDENT_SYNC,
        ADMIN_PROGRAMS
    }

    public String createAuthSession(long runId, long studentId) {
        return createSession(runId, studentId, SyncMode.STUDENT_SYNC, List.of(), null, false);
    }

    public String createAdminProgramSession(
            long runId, long adminId, List<Integer> targetYears, String targetKeyword, boolean fullYear) {
        return createSession(
                runId,
                adminId,
                SyncMode.ADMIN_PROGRAMS,
                targetYears == null ? List.of() : List.copyOf(targetYears),
                targetKeyword,
                fullYear);
    }

    private String createSession(
            long runId,
            long actorId,
            SyncMode mode,
            List<Integer> targetYears,
            String targetKeyword,
            boolean fullYear) {
        purgeExpired();
        String state = randomToken();
        String sessionId = randomToken();
        Instant expiresAt = Instant.now().plusSeconds(props.getAuthTtlSeconds());
        AuthSession session =
                new AuthSession(
                        runId,
                        actorId,
                        mode,
                        targetYears,
                        targetKeyword,
                        fullYear,
                        state,
                        sessionId,
                        new MemoryCookieJar(),
                        expiresAt);
        byState.put(state, session);
        bySessionId.put(sessionId, session);
        return state;
    }

    public AuthSession consumeState(String state) {
        purgeExpired();
        if (state == null || state.isBlank()) {
            return null;
        }
        AuthSession session = byState.remove(state);
        if (session == null || session.isExpired()) {
            if (session != null) {
                destroySession(session);
            }
            return null;
        }
        return session;
    }

    public AuthSession findBySessionId(String sessionId) {
        purgeExpired();
        if (sessionId == null || sessionId.isBlank()) {
            return null;
        }
        AuthSession session = bySessionId.get(sessionId);
        if (session == null || session.isExpired()) {
            if (session != null) {
                destroySession(session);
            }
            return null;
        }
        return session;
    }

    public void destroySession(AuthSession session) {
        if (session == null) return;
        byState.remove(session.state);
        bySessionId.remove(session.sessionId);
    }

    public String buildCasLoginRedirect() {
        return buildCasLoginRedirect(SyncMode.STUDENT_SYNC);
    }

    public String buildCasLoginRedirect(SyncMode mode) {
        String appTarget = props.getPortalBase() + "/appShow?appId=4770397878132218";
        String ehallLogin =
                props.getPortalBase()
                        + "/login?service="
                        + URLEncoder.encode(appTarget, StandardCharsets.UTF_8);
        return "/authserver/login?service=" + URLEncoder.encode(ehallLogin, StandardCharsets.UTF_8);
    }

    public ProxyResult proxyAuthServer(
            AuthSession session,
            String method,
            String rawPath,
            String rawQuery,
            String contentType,
            String accept,
            String xRequestedWith,
            byte[] body)
            throws Exception {
        String upstreamUrl = props.getCasBase() + rawPath + (rawQuery != null && !rawQuery.isBlank() ? "?" + rawQuery : "");
        URI uri = URI.create(upstreamUrl);
        if (!session.jar.isHostAllowed(uri.getHost())) {
            throw new IllegalArgumentException("禁止访问非白名单主机");
        }

        HttpRequest.Builder req =
                HttpRequest.newBuilder(uri)
                        .timeout(Duration.ofMillis(props.getReadTimeoutMs()))
                        .header("User-Agent", USER_AGENT)
                        .header("Origin", props.getCasBase())
                        .header("Referer", props.getCasBase() + "/authserver/login");
        if (contentType != null && !contentType.isBlank()) {
            req.header("Content-Type", contentType);
        }
        if (accept != null && !accept.isBlank()) {
            req.header("Accept", accept);
        }
        if (xRequestedWith != null && !xRequestedWith.isBlank()) {
            req.header("X-Requested-With", xRequestedWith);
        }
        String cookie = session.jar.cookieHeaderFor(uri);
        if (!cookie.isEmpty()) {
            req.header("Cookie", cookie);
        }

        if ("POST".equalsIgnoreCase(method)) {
            req.POST(HttpRequest.BodyPublishers.ofByteArray(body == null ? new byte[0] : body));
        } else {
            req.GET();
        }

        HttpResponse<byte[]> resp = http.send(req.build(), HttpResponse.BodyHandlers.ofByteArray());
        session.jar.ingestSetCookieHeaders(uri, resp.headers().allValues("set-cookie"));

        int status = resp.statusCode();
        String location = resp.headers().firstValue("location").orElse(null);
        if (status >= 300 && status < 400 && location != null && !location.isBlank()) {
            URI resolved = uri.resolve(location);
            String host = resolved.getHost() == null ? "" : resolved.getHost().toLowerCase(Locale.ROOT);
            // 登录成功并签发 ticket 跳转至 ehall / ehallapp
            if (host.equals("ehall.nju.edu.cn") || host.equals("ehallapp.nju.edu.cn")) {
                followTicketExchange(session.jar, resolved);
                session.jar.purgeCasCredentials();
                return ProxyResult.completed(session);
            }
            if (host.equals("authserver.nju.edu.cn")) {
                String rewritten = rewriteLocationToLocal(resolved);
                return ProxyResult.redirect(status, rewritten);
            }
        }

        String respContentType = resp.headers().firstValue("content-type").orElse("application/octet-stream");
        byte[] respBody = resp.body() == null ? new byte[0] : resp.body();
        if (isTextLike(respContentType)) {
            String text = new String(respBody, StandardCharsets.UTF_8);
            text = rewriteTextToLocal(text);
            respBody = text.getBytes(StandardCharsets.UTF_8);
        }
        return ProxyResult.content(status, respContentType, respBody);
    }

    private void followTicketExchange(MemoryCookieJar jar, URI start) throws Exception {
        URI current = start;
        for (int hop = 0; hop < 10; hop++) {
            if (!jar.isHostAllowed(current.getHost())) {
                break;
            }
            HttpRequest.Builder req =
                    HttpRequest.newBuilder(current)
                            .timeout(Duration.ofMillis(props.getReadTimeoutMs()))
                            .header("User-Agent", USER_AGENT)
                            .GET();
            String cookie = jar.cookieHeaderFor(current);
            if (!cookie.isEmpty()) {
                req.header("Cookie", cookie);
            }
            HttpResponse<String> resp = http.send(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            jar.ingestSetCookieHeaders(current, resp.headers().allValues("set-cookie"));
            if (resp.statusCode() >= 300 && resp.statusCode() < 400) {
                String loc = resp.headers().firstValue("location").orElse("");
                if (loc.isEmpty()) break;
                current = current.resolve(loc);
            } else {
                break;
            }
        }
    }

    private String rewriteLocationToLocal(URI resolved) {
        String path = resolved.getRawPath() == null ? "/authserver/login" : resolved.getRawPath();
        String query = resolved.getRawQuery();
        return query == null || query.isBlank() ? path : path + "?" + query;
    }

    private String rewriteTextToLocal(String text) {
        return text.replace(props.getCasBase() + "/authserver", "/authserver")
                .replace("http://authserver.nju.edu.cn/authserver", "/authserver")
                .replace("//authserver.nju.edu.cn/authserver", "/authserver");
    }

    private static boolean isTextLike(String contentType) {
        String lower = contentType.toLowerCase(Locale.ROOT);
        for (String prefix : TEXT_CONTENT_TYPES) {
            if (lower.startsWith(prefix)) return true;
        }
        return false;
    }

    private void purgeExpired() {
        Instant now = Instant.now();
        List<AuthSession> expired =
                bySessionId.values().stream().filter(s -> s.expiresAt.isBefore(now)).toList();
        for (AuthSession s : expired) {
            byState.remove(s.state);
            bySessionId.remove(s.sessionId);
            s.jar.clear();
        }
    }

    private String randomToken() {
        byte[] bytes = new byte[24];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static final class AuthSession {
        public final long runId;
        public final long studentId;
        public final SyncMode mode;
        public final List<Integer> targetYears;
        public final String targetKeyword;
        public final boolean fullYear;
        public final String state;
        public final String sessionId;
        public final MemoryCookieJar jar;
        public final Instant expiresAt;

        AuthSession(
                long runId,
                long studentId,
                SyncMode mode,
                List<Integer> targetYears,
                String targetKeyword,
                boolean fullYear,
                String state,
                String sessionId,
                MemoryCookieJar jar,
                Instant expiresAt) {
            this.runId = runId;
            this.studentId = studentId;
            this.mode = mode;
            this.targetYears = targetYears;
            this.targetKeyword = targetKeyword;
            this.fullYear = fullYear;
            this.state = state;
            this.sessionId = sessionId;
            this.jar = jar;
            this.expiresAt = expiresAt;
        }

        boolean isExpired() {
            return Instant.now().isAfter(expiresAt);
        }
    }

    public record ProxyResult(
            boolean authCompleted,
            AuthSession completedSession,
            int status,
            String redirectLocation,
            String contentType,
            byte[] body) {
        static ProxyResult completed(AuthSession session) {
            return new ProxyResult(true, session, 302, null, null, null);
        }

        static ProxyResult redirect(int status, String location) {
            return new ProxyResult(false, null, status, location, null, null);
        }

        static ProxyResult content(int status, String contentType, byte[] body) {
            return new ProxyResult(false, null, status, null, contentType, body);
        }
    }
}
