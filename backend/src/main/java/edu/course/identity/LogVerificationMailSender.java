package edu.course.identity;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
@ConditionalOnProperty(name = "app.mail.mode", havingValue = "log", matchIfMissing = true)
class LogVerificationMailSender implements VerificationMailSender {
    private static final Logger log = LoggerFactory.getLogger(LogVerificationMailSender.class);
    private final String mode;

    LogVerificationMailSender(@Value("${app.mail.mode:log}") String mode) {
        this.mode = mode;
    }

    @Override
    public void sendCode(String toEmail, Scene scene, String code, Duration ttl) {
        if (!"log".equalsIgnoreCase(mode)) {
            log.warn(
                    "app.mail.mode={} 当前未启用外部 SMTP 传输器，已回退至日志输出验证码。目标邮箱: {}",
                    mode,
                    maskEmail(toEmail));
        }
        log.info(
                "[VerificationCode] scene={} to={} code={} ttlMinutes={}",
                scene.name(),
                toEmail,
                code,
                ttl.toMinutes());
    }

    private static String maskEmail(String email) {
        int at = email.indexOf('@');
        if (at <= 1) return "***";
        return email.charAt(0) + "***" + email.substring(at);
    }
}
