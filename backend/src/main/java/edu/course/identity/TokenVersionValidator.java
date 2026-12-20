package edu.course.identity;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
class TokenVersionValidator implements OAuth2TokenValidator<Jwt> {
    static final Duration CACHE_TTL = Duration.ofMinutes(15);
    private static final String KEY_PREFIX = "course:user:auth-state:";
    private static final OAuth2Error INVALID_SESSION =
            new OAuth2Error("invalid_token", "登录会话已失效，请重新登录", null);

    private final StringRedisTemplate redis;
    private final AccountMapper accounts;

    TokenVersionValidator(StringRedisTemplate redis, AccountMapper accounts) {
        this.redis = redis;
        this.accounts = accounts;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        long userId;
        try {
            userId = Long.parseLong(jwt.getSubject());
        } catch (RuntimeException ex) {
            return OAuth2TokenValidatorResult.failure(INVALID_SESSION);
        }

        Object verClaim = jwt.getClaim("ver");
        if (!(verClaim instanceof Number verNumber)) {
            return OAuth2TokenValidatorResult.failure(INVALID_SESSION);
        }
        int tokenVer = verNumber.intValue();

        AuthState state = loadState(userId);
        if (state == null || !state.active() || state.tokenVersion() != tokenVer) {
            return OAuth2TokenValidatorResult.failure(INVALID_SESSION);
        }
        return OAuth2TokenValidatorResult.success();
    }

    void cache(Account user) {
        if (user == null || user.id == null) return;
        String value = encode(user.currentTokenVersion(), user.isActive());
        redis.opsForValue().set(cacheKey(user.id), value, CACHE_TTL);
    }

    void evict(long userId) {
        redis.delete(cacheKey(userId));
    }

    private AuthState loadState(long userId) {
        String key = cacheKey(userId);
        String cached = redis.opsForValue().get(key);
        if (cached != null) {
            AuthState parsed = decode(cached);
            if (parsed != null) return parsed;
        }
        Account user = accounts.selectById(userId);
        if (user == null) return null;
        AuthState state = new AuthState(user.currentTokenVersion(), user.isActive());
        redis.opsForValue().set(key, encode(state.tokenVersion(), state.active()), CACHE_TTL);
        return state;
    }

    static String cacheKey(long userId) {
        return KEY_PREFIX + userId;
    }

    private static String encode(int version, boolean active) {
        return version + ":" + (active ? "ACTIVE" : "DISABLED");
    }

    private static AuthState decode(String raw) {
        int sep = raw.indexOf(':');
        if (sep <= 0) return null;
        try {
            int version = Integer.parseInt(raw.substring(0, sep));
            boolean active = "ACTIVE".equals(raw.substring(sep + 1));
            return new AuthState(version, active);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private record AuthState(int tokenVersion, boolean active) {}
}
