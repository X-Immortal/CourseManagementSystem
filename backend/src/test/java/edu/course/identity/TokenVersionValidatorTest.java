package edu.course.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.Map;

class TokenVersionValidatorTest {

    @Test
    void acceptsActiveAccountWithMatchingCachedVersion() {
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        AccountMapper accounts = mock(AccountMapper.class);
        when(redis.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(TokenVersionValidator.cacheKey(7L))).thenReturn("3:ACTIVE");

        TokenVersionValidator validator = new TokenVersionValidator(redis, accounts);
        var result = validator.validate(jwt("7", 3));

        assertThat(result.hasErrors()).isFalse();
        verifyNoInteractions(accounts);
    }

    @Test
    void rejectsStaleTokenVersionImmediately() {
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        AccountMapper accounts = mock(AccountMapper.class);
        when(redis.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(TokenVersionValidator.cacheKey(7L))).thenReturn("4:ACTIVE");

        TokenVersionValidator validator = new TokenVersionValidator(redis, accounts);
        var result = validator.validate(jwt("7", 3));

        assertThat(result.hasErrors()).isTrue();
    }

    @Test
    void loadsFromDatabaseOnCacheMissAndRejectsDisabledAccount() {
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        AccountMapper accounts = mock(AccountMapper.class);
        when(redis.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(TokenVersionValidator.cacheKey(9L))).thenReturn(null);

        Account disabled = new Account();
        disabled.id = 9L;
        disabled.tokenVersion = 2;
        disabled.status = AccountStatus.DISABLED;
        when(accounts.selectById(9L)).thenReturn(disabled);

        TokenVersionValidator validator = new TokenVersionValidator(redis, accounts);
        var result = validator.validate(jwt("9", 2));

        assertThat(result.hasErrors()).isTrue();
        verify(valueOps).set(TokenVersionValidator.cacheKey(9L), "2:DISABLED", TokenVersionValidator.CACHE_TTL);
    }

    @Test
    void rejectsMissingVersionClaim() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        AccountMapper accounts = mock(AccountMapper.class);
        TokenVersionValidator validator = new TokenVersionValidator(redis, accounts);

        Jwt noVer =
                new Jwt(
                        "tok",
                        Instant.now(),
                        Instant.now().plusSeconds(60),
                        Map.of("alg", "RS256"),
                        Map.of("sub", "7", "role", "STUDENT"));
        assertThat(validator.validate(noVer).hasErrors()).isTrue();
    }

    private static Jwt jwt(String subject, int ver) {
        return new Jwt(
                "tok",
                Instant.now(),
                Instant.now().plusSeconds(60),
                Map.of("alg", "RS256"),
                Map.of("sub", subject, "role", "STUDENT", "ver", ver));
    }
}
