package edu.course.identity;

import edu.course.shared.DomainException;
import edu.course.shared.ErrorCode;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class CaptchaService {
    static final Duration IMAGE_CAPTCHA_TTL = Duration.ofMinutes(5);
    static final Duration EMAIL_CODE_TTL = Duration.ofMinutes(10);
    static final Duration EMAIL_COOLDOWN_TTL = Duration.ofSeconds(60);
    static final Duration EMAIL_DAILY_TTL = Duration.ofHours(24);
    static final Duration LOGIN_FAIL_TTL = Duration.ofMinutes(15);
    static final Duration LOGIN_LOCK_TTL = Duration.ofMinutes(15);

    static final int LOGIN_CAPTCHA_THRESHOLD = 3;
    static final int LOGIN_LOCK_THRESHOLD = 5;
    static final int EMAIL_MAX_ATTEMPTS = 5;
    static final int EMAIL_DAILY_LIMIT = 10;

    private static final String CAPTCHA_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final SecureRandom RANDOM = new SecureRandom();

    private static final DefaultRedisScript<String> GET_AND_DELETE =
            new DefaultRedisScript<>(
                    """
                    local v = redis.call('get', KEYS[1])
                    if v then redis.call('del', KEYS[1]) end
                    return v
                    """,
                    String.class);

    private static final DefaultRedisScript<Long> INCREMENT_WITH_TTL =
            new DefaultRedisScript<>(
                    """
                    local current = redis.call('incr', KEYS[1])
                    if current == 1 then
                        redis.call('expire', KEYS[1], tonumber(ARGV[1]))
                    end
                    return current
                    """,
                    Long.class);

    private final StringRedisTemplate redis;
    private final VerificationMailSender mailSender;
    private final boolean exposeDevCode;

    CaptchaService(
            StringRedisTemplate redis,
            VerificationMailSender mailSender,
            @Value("${app.security.captcha.expose-dev-code:false}") boolean exposeDevCode) {
        this.redis = redis;
        this.mailSender = mailSender;
        this.exposeDevCode = exposeDevCode;
    }

    public record ImageCaptcha(String captchaId, String imageDataUrl, long expiresInSeconds) {}

    public record EmailCodeDispatch(
            boolean sent, long cooldownSeconds, long expiresInSeconds, String devCode) {}

    public ImageCaptcha createImageCaptcha(String clientIp) {
        enforceRateLimit("captcha", clientIp, 30, Duration.ofMinutes(1), "获取图形验证码过于频繁，请稍后再试");
        String code = randomCode(4);
        String id = randomId();
        redis.opsForValue().set(imageKey(id), code, IMAGE_CAPTCHA_TTL);
        return new ImageCaptcha(id, buildSvgDataUrl(code), IMAGE_CAPTCHA_TTL.toSeconds());
    }

    public void verifyImageCaptcha(String captchaId, String captchaCode) {
        if (captchaId == null
                || captchaId.isBlank()
                || captchaCode == null
                || captchaCode.isBlank()) {
            throw new DomainException(
                    ErrorCode.INVALID_INPUT,
                    "请输入图形验证码",
                    List.of(),
                    Map.of("captchaRequired", true));
        }
        String expected = redis.execute(GET_AND_DELETE, List.of(imageKey(captchaId.strip())));
        if (expected == null || !expected.equalsIgnoreCase(captchaCode.strip())) {
            throw new DomainException(
                    ErrorCode.INVALID_INPUT,
                    "图形验证码错误或已失效，请刷新后重试",
                    List.of(),
                    Map.of("captchaRequired", true));
        }
    }

    public EmailCodeDispatch sendEmailCode(
            VerificationMailSender.Scene scene,
            String rawEmail,
            String captchaId,
            String captchaCode,
            String clientIp,
            boolean shouldDeliver) {
        enforceRateLimit(
                "send-code", clientIp, 15, Duration.ofHours(1), "发送验证码过于频繁，请稍后再试");
        verifyImageCaptcha(captchaId, captchaCode);
        String email = PasswordPolicy.normalizeRequiredEmail(rawEmail);
        String hash = sha256(email);

        String cooldownKey = "course:captcha:cooldown:" + scene.name() + ":" + hash;
        Boolean acquired =
                redis.opsForValue().setIfAbsent(cooldownKey, "1", EMAIL_COOLDOWN_TTL);
        if (!Boolean.TRUE.equals(acquired)) {
            Long ttl = redis.getExpire(cooldownKey);
            long wait = ttl != null && ttl > 0 ? ttl : EMAIL_COOLDOWN_TTL.toSeconds();
            throw new DomainException(
                    ErrorCode.TOO_MANY_REQUESTS,
                    "验证码发送过于频繁，请在 " + wait + " 秒后重试",
                    List.of(),
                    Map.of("retryAfterSeconds", wait));
        }

        String dailyKey = "course:captcha:daily:" + hash;
        Long dailyCount =
                redis.execute(
                        INCREMENT_WITH_TTL,
                        List.of(dailyKey),
                        Long.toString(EMAIL_DAILY_TTL.toSeconds()));
        if (dailyCount != null && dailyCount > EMAIL_DAILY_LIMIT) {
            throw new DomainException(
                    ErrorCode.TOO_MANY_REQUESTS,
                    "该邮箱今日验证码发送次数已达上限，请明日再试",
                    List.of(),
                    Map.of("retryAfterSeconds", 3600));
        }

        if (!shouldDeliver) {
            return new EmailCodeDispatch(
                    true, EMAIL_COOLDOWN_TTL.toSeconds(), EMAIL_CODE_TTL.toSeconds(), null);
        }

        String code = String.format("%06d", RANDOM.nextInt(1_000_000));
        String key = emailCodeKey(scene, hash);
        redis.opsForHash().putAll(key, Map.of("code", code, "attempts", "0"));
        redis.expire(key, EMAIL_CODE_TTL);
        try {
            mailSender.sendCode(email, scene, code, EMAIL_CODE_TTL);
        } catch (RuntimeException ex) {
            redis.delete(List.of(cooldownKey, key));
            redis.opsForValue().decrement(dailyKey);
            throw ex;
        }
        return new EmailCodeDispatch(
                true,
                EMAIL_COOLDOWN_TTL.toSeconds(),
                EMAIL_CODE_TTL.toSeconds(),
                exposeDevCode && !mailSender.isExternalDelivery() ? code : null);
    }

    public void verifyEmailCode(
            VerificationMailSender.Scene scene, String rawEmail, String submittedCode) {
        String email = PasswordPolicy.normalizeRequiredEmail(rawEmail);
        if (submittedCode == null || !submittedCode.strip().matches("^\\d{6}$")) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "请输入 6 位邮箱验证码");
        }
        String key = emailCodeKey(scene, sha256(email));
        Object storedObj = redis.opsForHash().get(key, "code");
        if (storedObj == null) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "邮箱验证码无效或已过期，请重新获取");
        }
        String stored = storedObj.toString();
        if (stored.equals(submittedCode.strip())) {
            redis.delete(key);
            return;
        }
        Long attempts = redis.opsForHash().increment(key, "attempts", 1L);
        if (attempts != null && attempts >= EMAIL_MAX_ATTEMPTS) {
            redis.delete(key);
            throw new DomainException(
                    ErrorCode.INVALID_INPUT, "邮箱验证码连续错误次数过多，已作废，请重新获取");
        }
        throw new DomainException(ErrorCode.INVALID_INPUT, "邮箱验证码错误，请核对后重试");
    }

    public void enforceRateLimit(
            String action, String clientIp, int maxRequests, Duration window, String message) {
        String ip = (clientIp == null || clientIp.isBlank()) ? "unknown" : clientIp.strip();
        String key = "course:auth:rate:" + action + ":" + sha256(ip);
        Long count =
                redis.execute(
                        INCREMENT_WITH_TTL,
                        List.of(key),
                        Long.toString(window.toSeconds()));
        if (count != null && count > maxRequests) {
            Long ttl = redis.getExpire(key);
            long wait = ttl != null && ttl > 0 ? ttl : window.toSeconds();
            throw new DomainException(
                    ErrorCode.TOO_MANY_REQUESTS,
                    message,
                    List.of(),
                    Map.of("retryAfterSeconds", wait));
        }
    }

    public void checkLoginAllowed(
            Role role, String identifier, String captchaId, String captchaCode) {
        String norm = normalizeIdentifier(identifier);
        String lockKey = loginLockKey(role, norm);
        if (Boolean.TRUE.equals(redis.hasKey(lockKey))) {
            Long ttl = redis.getExpire(lockKey);
            long waitSeconds = ttl != null && ttl > 0 ? ttl : LOGIN_LOCK_TTL.toSeconds();
            long waitMinutes = Math.max(1L, (waitSeconds + 59) / 60);
            throw new DomainException(
                    ErrorCode.TOO_MANY_REQUESTS,
                    "登录失败次数过多，账号已暂时锁定，请在约 " + waitMinutes + " 分钟后再试",
                    List.of(),
                    Map.of("retryAfterSeconds", waitSeconds, "accountLocked", true));
        }
        if (currentLoginFailures(role, norm) >= LOGIN_CAPTCHA_THRESHOLD) {
            verifyImageCaptcha(captchaId, captchaCode);
        }
    }

    public boolean recordLoginFailure(Role role, String identifier) {
        String norm = normalizeIdentifier(identifier);
        String failKey = loginFailKey(role, norm);
        Long failures =
                redis.execute(
                        INCREMENT_WITH_TTL,
                        List.of(failKey),
                        Long.toString(LOGIN_FAIL_TTL.toSeconds()));
        long count = failures == null ? 1L : failures;
        if (count >= LOGIN_LOCK_THRESHOLD) {
            redis.opsForValue().set(loginLockKey(role, norm), "1", LOGIN_LOCK_TTL);
        }
        return count >= LOGIN_CAPTCHA_THRESHOLD;
    }

    public void clearLoginFailures(Role role, String identifier) {
        String norm = normalizeIdentifier(identifier);
        redis.delete(List.of(loginFailKey(role, norm), loginLockKey(role, norm)));
    }

    public long currentLoginFailures(Role role, String identifier) {
        String raw = redis.opsForValue().get(loginFailKey(role, normalizeIdentifier(identifier)));
        if (raw == null) return 0L;
        try {
            return Long.parseLong(raw);
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }

    public static String extractClientIp(HttpServletRequest request) {
        if (request == null) return "unknown";
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int comma = forwarded.indexOf(',');
            return (comma > 0 ? forwarded.substring(0, comma) : forwarded).strip();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.strip();
        }
        return request.getRemoteAddr() == null ? "unknown" : request.getRemoteAddr();
    }

    private static String normalizeIdentifier(String identifier) {
        return identifier == null ? "" : identifier.strip().toLowerCase(Locale.ROOT);
    }

    private static String imageKey(String id) {
        return "course:captcha:img:" + id;
    }

    private static String emailCodeKey(VerificationMailSender.Scene scene, String emailHash) {
        return "course:captcha:email:" + scene.name() + ":" + emailHash;
    }

    private static String loginFailKey(Role role, String identifier) {
        return "course:auth:fail:" + role.name() + ":" + sha256(identifier);
    }

    private static String loginLockKey(Role role, String identifier) {
        return "course:auth:lock:" + role.name() + ":" + sha256(identifier);
    }

    private static String randomId() {
        byte[] bytes = new byte[18];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String randomCode(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(CAPTCHA_ALPHABET.charAt(RANDOM.nextInt(CAPTCHA_ALPHABET.length())));
        }
        return sb.toString();
    }

    private static String sha256(String value) {
        try {
            byte[] digest =
                    MessageDigest.getInstance("SHA-256")
                            .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    static String buildSvgDataUrl(String code) {
        StringBuilder svg = new StringBuilder();
        svg.append("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"120\" height=\"40\" viewBox=\"0 0 120 40\">");
        svg.append("<rect width=\"120\" height=\"40\" rx=\"6\" fill=\"#f1f5f9\"/>");
        String[] colors = {"#0f766e", "#1d4ed8", "#7c2d12", "#4338ca", "#0369a1"};
        for (int i = 0; i < 4; i++) {
            int x1 = RANDOM.nextInt(30);
            int y1 = RANDOM.nextInt(40);
            int x2 = 90 + RANDOM.nextInt(30);
            int y2 = RANDOM.nextInt(40);
            String stroke = colors[RANDOM.nextInt(colors.length)];
            svg.append("<line x1=\"").append(x1).append("\" y1=\"").append(y1)
                    .append("\" x2=\"").append(x2).append("\" y2=\"").append(y2)
                    .append("\" stroke=\"").append(stroke).append("\" stroke-opacity=\"0.28\" stroke-width=\"1.4\"/>");
        }
        for (int i = 0; i < code.length(); i++) {
            int x = 16 + i * 24 + RANDOM.nextInt(5);
            int y = 26 + RANDOM.nextInt(6) - 2;
            int rot = RANDOM.nextInt(25) - 12;
            String fill = colors[RANDOM.nextInt(colors.length)];
            svg.append("<text x=\"").append(x).append("\" y=\"").append(y)
                    .append("\" fill=\"").append(fill)
                    .append("\" font-family=\"monospace, sans-serif\" font-size=\"22\" font-weight=\"700\"")
                    .append(" transform=\"rotate(").append(rot).append(" ").append(x).append(" ").append(y).append(")\">")
                    .append(code.charAt(i))
                    .append("</text>");
        }
        svg.append("</svg>");
        String base64 = Base64.getEncoder().encodeToString(svg.toString().getBytes(StandardCharsets.UTF_8));
        return "data:image/svg+xml;base64," + base64;
    }
}
