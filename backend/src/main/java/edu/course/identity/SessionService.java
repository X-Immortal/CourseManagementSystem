package edu.course.identity;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;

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
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;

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

    SessionService(
            AccountMapper accounts,
            BCryptPasswordEncoder passwords,
            StringRedisTemplate redis,
            JwtEncoder encoder) {
        this.accounts = accounts;
        this.passwords = passwords;
        this.redis = redis;
        this.encoder = encoder;
    }

    record User(long id, String username, String displayName, Role role) {}

    record Session(String accessToken, User user) {}

    record Issued(Session session, String refresh) {}

    Issued login(Role role, String username, String password) {
        var user =
                accounts.selectOne(
                        Wrappers.lambdaQuery(Account.class)
                                .eq(Account::getUsername, username)
                                .eq(Account::getRole, role));
        if (user == null || !passwords.matches(password, user.passwordHash)) {
            throw new DomainException(ErrorCode.UNAUTHENTICATED, "请核对账号、密码和登录入口");
        }
        var refresh = newToken();
        redis.opsForValue().set(key(role, refresh), user.id.toString(), REFRESH_TTL);
        return issue(user, refresh);
    }

    Issued refresh(Role role, String refresh) {
        var oldKey = key(role, refresh);
        var id = redis.opsForValue().get(oldKey);
        if (id == null) throw expired();
        var user = accounts.selectById(Long.valueOf(id));
        if (user == null || user.role != role) throw expired();
        var next = newToken();
        var result =
                redis.execute(
                        ROTATE,
                        List.of(oldKey, key(role, next)),
                        id,
                        Long.toString(REFRESH_TTL.toSeconds()));
        if (!Long.valueOf(1L).equals(result)) throw expired();
        return issue(user, next);
    }

    void logout(Role role, String refresh) {
        if (refresh != null) redis.delete(key(role, refresh));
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
                        .build();
        var token = encoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
        return new Issued(
                new Session(token, new User(user.id, user.username, user.displayName, user.role)),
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
