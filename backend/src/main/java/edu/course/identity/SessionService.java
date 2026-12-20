package edu.course.identity;

import edu.course.shared.DomainException;
import edu.course.shared.ErrorCode;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
class SessionService {
    static final Duration REFRESH_TTL = Duration.ofDays(7);
    private static final Duration ACCESS_TTL = Duration.ofMinutes(15);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final DefaultRedisScript<Long> ROTATE =
            new DefaultRedisScript<>(
                    """
                    if redis.call('get', KEYS[1]) ~= ARGV[1] then return 0 end
                    redis.call('set', KEYS[2], ARGV[1], 'EX', ARGV[2])
                    redis.call('del', KEYS[1])
                    return 1
                    """,
                    Long.class);

    private final AccountMapper accounts;
    private final BCryptPasswordEncoder passwords;
    private final StringRedisTemplate redis;
    private final JwtEncoder encoder;
    private final CaptchaService captcha;
    private final TokenVersionValidator tokenVersionValidator;

    SessionService(
            AccountMapper accounts,
            BCryptPasswordEncoder passwords,
            StringRedisTemplate redis,
            JwtEncoder encoder,
            CaptchaService captcha,
            TokenVersionValidator tokenVersionValidator) {
        this.accounts = accounts;
        this.passwords = passwords;
        this.redis = redis;
        this.encoder = encoder;
        this.captcha = captcha;
        this.tokenVersionValidator = tokenVersionValidator;
    }

    record User(
            long id,
            String username,
            String displayName,
            Role role,
            boolean mustChangePassword) {}

    record Session(String accessToken, User user) {}

    record Issued(Session session, String refresh) {}

    Issued login(
            Role role,
            String username,
            String password,
            String captchaId,
            String captchaCode) {
        String identifier = username == null ? "" : username.strip();
        captcha.checkLoginAllowed(role, identifier, captchaId, captchaCode);

        Account user = accounts.findByUsernameAndRole(identifier, role);
        if (user == null && identifier.contains("@")) {
            user = accounts.findByEmailAndRole(identifier, role.name());
        }
        if (user == null || !passwords.matches(password, user.passwordHash)) {
            boolean captchaRequired = captcha.recordLoginFailure(role, identifier);
            throw new DomainException(
                    ErrorCode.UNAUTHENTICATED,
                    "请核对账号、密码和登录入口",
                    List.of(),
                    captchaRequired ? Map.of("captchaRequired", true) : Map.of());
        }
        if (!user.isActive()) {
            throw new DomainException(ErrorCode.FORBIDDEN, "该账号已被停用，请联系教务管理员");
        }

        captcha.clearLoginFailures(role, identifier);
        if (!identifier.equalsIgnoreCase(user.username)) {
            captcha.clearLoginFailures(role, user.username);
        }
        accounts.touchLastLogin(user.id, Instant.now());
        return issueNewSession(user);
    }

    Issued issueNewSession(Account user) {
        String refresh = newToken();
        String refreshKey = key(user.role, refresh);
        redis.opsForValue().set(refreshKey, user.id.toString(), REFRESH_TTL);
        trackUserToken(user.role, user.id, refreshKey);
        return issue(user, refresh);
    }

    Issued refresh(Role role, String refresh) {
        String oldKey = key(role, refresh);
        String id = redis.opsForValue().get(oldKey);
        if (id == null) throw expired();
        Account user = accounts.selectById(Long.valueOf(id));
        if (user == null || user.role != role || !user.isActive()) {
            redis.delete(oldKey);
            untrackUserToken(role, Long.valueOf(id), oldKey);
            throw expired();
        }
        String next = newToken();
        String nextKey = key(role, next);
        Long result =
                redis.execute(
                        ROTATE,
                        List.of(oldKey, nextKey),
                        id,
                        Long.toString(REFRESH_TTL.toSeconds()));
        if (!Long.valueOf(1L).equals(result)) throw expired();
        untrackUserToken(role, user.id, oldKey);
        trackUserToken(role, user.id, nextKey);
        return issue(user, next);
    }

    void logout(Role role, String refresh) {
        if (refresh == null) return;
        String refreshKey;
        try {
            refreshKey = key(role, refresh);
        } catch (DomainException ex) {
            return;
        }
        String id = redis.opsForValue().get(refreshKey);
        redis.delete(refreshKey);
        if (id != null) {
            try {
                untrackUserToken(role, Long.valueOf(id), refreshKey);
            } catch (NumberFormatException ignored) {
                // Ignore malformed legacy values.
            }
        }
    }

    void revokeAllSessions(Role role, long userId) {
        String setKey = userTokensKey(role, userId);
        Set<String> keys = redis.opsForSet().members(setKey);
        if (keys != null && !keys.isEmpty()) {
            List<String> toDelete = new ArrayList<>(keys);
            toDelete.add(setKey);
            redis.delete(toDelete);
        } else {
            redis.delete(setKey);
        }
        tokenVersionValidator.evict(userId);
    }

    private void trackUserToken(Role role, long userId, String refreshKey) {
        String setKey = userTokensKey(role, userId);
        redis.opsForSet().add(setKey, refreshKey);
        redis.expire(setKey, REFRESH_TTL);
    }

    private void untrackUserToken(Role role, long userId, String refreshKey) {
        redis.opsForSet().remove(userTokensKey(role, userId), refreshKey);
    }

    private static String userTokensKey(Role role, long userId) {
        return "course:user:tokens:" + role.name() + ":" + userId;
    }

    private Issued issue(Account user, String refresh) {
        var now = Instant.now();
        var claims =
                JwtClaimsSet.builder()
                        .issuer("course-management")
                        .subject(user.id.toString())
                        .issuedAt(now)
                        .expiresAt(now.plus(ACCESS_TTL))
                        .claim("role", user.role.name())
                        .claim("ver", user.currentTokenVersion())
                        .build();
        tokenVersionValidator.cache(user);
        var token = encoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
        return new Issued(
                new Session(
                        token,
                        new User(
                                user.id,
                                user.username,
                                user.displayName,
                                user.role,
                                user.requiresPasswordChange())),
                refresh);
    }

    private static String newToken() {
        var bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String key(Role role, String token) {
        if (token == null || token.length() != 43) throw expired();
        try {
            var digest =
                    MessageDigest.getInstance("SHA-256")
                            .digest(token.getBytes(StandardCharsets.US_ASCII));
            return "course:refresh:" + role.name() + ":" + HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static DomainException expired() {
        return new DomainException(ErrorCode.UNAUTHENTICATED, "会话已失效，请重新登录");
    }
}
