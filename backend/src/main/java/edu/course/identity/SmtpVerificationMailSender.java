package edu.course.identity;

import edu.course.shared.DomainException;
import edu.course.shared.ErrorCode;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Properties;

@Component
@ConditionalOnProperty(name = "app.mail.mode", havingValue = "smtp")
class SmtpVerificationMailSender implements VerificationMailSender {
    private static final Logger log = LoggerFactory.getLogger(SmtpVerificationMailSender.class);
    private static final String DEFAULT_LOCAL_FROM = "noreply@course-system.local";
    private static final int SMTP_TIMEOUT_MS = 10_000;

    private final JavaMailSender mailSender;
    private final String fromAddress;

    @Autowired
    SmtpVerificationMailSender(
            @Value("${app.mail.from:noreply@course-system.local}") String from,
            @Value("${app.mail.smtp-host:}") String smtpHost,
            @Value("${app.mail.smtp-port:587}") int smtpPort,
            @Value("${app.mail.smtp-username:}") String smtpUsername,
            @Value("${app.mail.smtp-password:}") String smtpPassword,
            @Value("${app.mail.smtp-starttls:true}") boolean starttls,
            @Value("${app.mail.smtp-ssl:false}") boolean ssl) {
        this(
                buildMailSender(smtpHost, smtpPort, smtpUsername, smtpPassword, starttls, ssl),
                resolveFromAddress(from, smtpUsername));
    }

    SmtpVerificationMailSender(JavaMailSender mailSender, String fromAddress) {
        this.mailSender = mailSender;
        this.fromAddress = fromAddress;
    }

    static JavaMailSenderImpl buildMailSender(
            String smtpHost,
            int smtpPort,
            String smtpUsername,
            String smtpPassword,
            boolean starttls,
            boolean ssl) {
        if (smtpHost == null || smtpHost.isBlank()) {
            throw new IllegalStateException(
                    "app.mail.mode=smtp 需要配置 app.mail.smtp-host（环境变量 APP_MAIL_SMTP_HOST）");
        }
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(smtpHost.strip());
        sender.setPort(smtpPort);
        sender.setDefaultEncoding(StandardCharsets.UTF_8.name());

        boolean hasAuth = smtpUsername != null && !smtpUsername.isBlank();
        if (hasAuth) {
            sender.setUsername(smtpUsername.strip());
            sender.setPassword(smtpPassword == null ? "" : smtpPassword);
        }

        boolean useSsl = ssl || smtpPort == 465;
        Properties props = sender.getJavaMailProperties();
        props.put("mail.transport.protocol", "smtp");
        props.put("mail.smtp.auth", Boolean.toString(hasAuth));
        props.put("mail.smtp.ssl.enable", Boolean.toString(useSsl));
        props.put("mail.smtp.starttls.enable", Boolean.toString(!useSsl && starttls));
        props.put("mail.smtp.starttls.required", Boolean.toString(!useSsl && starttls));
        props.put("mail.smtp.connectiontimeout", Integer.toString(SMTP_TIMEOUT_MS));
        props.put("mail.smtp.timeout", Integer.toString(SMTP_TIMEOUT_MS));
        props.put("mail.smtp.writetimeout", Integer.toString(SMTP_TIMEOUT_MS));
        return sender;
    }

    static String resolveFromAddress(String configuredFrom, String smtpUsername) {
        String trimmedFrom = configuredFrom == null ? "" : configuredFrom.strip();
        String trimmedUser = smtpUsername == null ? "" : smtpUsername.strip();
        if ((trimmedFrom.isEmpty() || DEFAULT_LOCAL_FROM.equalsIgnoreCase(trimmedFrom))
                && trimmedUser.contains("@")) {
            return trimmedUser;
        }
        if (trimmedFrom.isEmpty()) {
            throw new IllegalStateException(
                    "app.mail.mode=smtp 需要配置 app.mail.from 或邮箱格式的 app.mail.smtp-username");
        }
        return trimmedFrom;
    }

    @Override
    public void sendCode(String toEmail, Scene scene, String code, Duration ttl) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(toEmail);
        message.setSubject("[选课系统] " + scene.label() + "验证码");
        message.setText(
                """
                您好：

                您正在进行「%s」操作，本次邮箱验证码为：%s

                验证码有效期为 %d 分钟，请勿向他人泄露。如非本人操作，请忽略本邮件。
                """
                        .formatted(scene.label(), code, Math.max(1, ttl.toMinutes())));
        try {
            mailSender.send(message);
            log.info(
                    "[VerificationMail] 已通过 SMTP 发送验证码 scene={} to={}",
                    scene.name(),
                    maskEmail(toEmail));
        } catch (MailException ex) {
            log.error(
                    "[VerificationMail] SMTP 发送验证码失败 scene={} to={} error={}",
                    scene.name(),
                    maskEmail(toEmail),
                    ex.getMessage(),
                    ex);
            throw new DomainException(
                    ErrorCode.SERVICE_UNAVAILABLE, "验证码邮件发送失败，请检查邮箱配置或稍后重试");
        }
    }

    @Override
    public boolean isExternalDelivery() {
        return true;
    }

    private static String maskEmail(String email) {
        int at = email.indexOf('@');
        if (at <= 1) return "***";
        return email.charAt(0) + "***" + email.substring(at);
    }
}
