package edu.course.identity;

import static org.junit.jupiter.api.Assertions.*;

import edu.course.shared.DomainException;
import edu.course.shared.ErrorCode;

import jakarta.mail.internet.MimeMessage;

import org.junit.jupiter.api.Test;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.io.InputStream;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

class SmtpVerificationMailSenderTest {

    @Test
    void buildsStarttlsAndSslSendersCorrectly() {
        JavaMailSenderImpl tlsSender =
                SmtpVerificationMailSender.buildMailSender(
                        "smtp.example.com", 587, "user@example.com", "secret", true, false);
        assertEquals("smtp.example.com", tlsSender.getHost());
        assertEquals(587, tlsSender.getPort());
        assertEquals("user@example.com", tlsSender.getUsername());
        assertEquals("true", tlsSender.getJavaMailProperties().getProperty("mail.smtp.auth"));
        assertEquals(
                "true", tlsSender.getJavaMailProperties().getProperty("mail.smtp.starttls.enable"));
        assertEquals(
                "false", tlsSender.getJavaMailProperties().getProperty("mail.smtp.ssl.enable"));

        JavaMailSenderImpl sslSender =
                SmtpVerificationMailSender.buildMailSender(
                        "smtp.qq.com", 465, "12345@qq.com", "authcode", true, false);
        assertEquals("true", sslSender.getJavaMailProperties().getProperty("mail.smtp.ssl.enable"));
        assertEquals(
                "false",
                sslSender.getJavaMailProperties().getProperty("mail.smtp.starttls.enable"));
    }

    @Test
    void fallsBackFromAddressToSmtpUsernameWhenDefaultLocal() {
        assertEquals(
                "sender@qq.com",
                SmtpVerificationMailSender.resolveFromAddress(
                        "noreply@course-system.local", "sender@qq.com"));
        assertEquals(
                "custom@nju.edu.cn",
                SmtpVerificationMailSender.resolveFromAddress(
                        "custom@nju.edu.cn", "sender@qq.com"));
    }

    @Test
    void rejectsBlankSmtpHost() {
        IllegalStateException ex =
                assertThrows(
                        IllegalStateException.class,
                        () ->
                                SmtpVerificationMailSender.buildMailSender(
                                        "  ", 587, "u@example.com", "p", true, false));
        assertTrue(ex.getMessage().contains("APP_MAIL_SMTP_HOST"));
    }

    @Test
    void formatsAndSendsVerificationMail() {
        List<SimpleMailMessage> sent = new ArrayList<>();
        StubMailSender stub = new StubMailSender(sent, false);
        SmtpVerificationMailSender sender = new SmtpVerificationMailSender(stub, "bot@nju.edu.cn");

        sender.sendCode(
                "student@smail.nju.edu.cn",
                VerificationMailSender.Scene.CHANGE_EMAIL,
                "654321",
                Duration.ofMinutes(10));

        assertTrue(sender.isExternalDelivery());
        assertEquals(1, sent.size());
        SimpleMailMessage msg = sent.getFirst();
        assertEquals("bot@nju.edu.cn", msg.getFrom());
        assertArrayEquals(new String[] {"student@smail.nju.edu.cn"}, msg.getTo());
        assertEquals("[选课系统] 更换绑定邮箱验证码", msg.getSubject());
        assertNotNull(msg.getText());
        assertTrue(msg.getText().contains("654321"));
        assertTrue(msg.getText().contains("10 分钟"));
    }

    @Test
    void translatesMailExceptionToServiceUnavailable() {
        StubMailSender stub = new StubMailSender(new ArrayList<>(), true);
        SmtpVerificationMailSender sender = new SmtpVerificationMailSender(stub, "bot@nju.edu.cn");

        DomainException ex =
                assertThrows(
                        DomainException.class,
                        () ->
                                sender.sendCode(
                                        "student@smail.nju.edu.cn",
                                        VerificationMailSender.Scene.REGISTER,
                                        "123456",
                                        Duration.ofMinutes(10)));
        assertEquals(ErrorCode.SERVICE_UNAVAILABLE, ex.code());
    }

    private static final class StubMailSender implements JavaMailSender {
        private final List<SimpleMailMessage> sent;
        private final boolean shouldFail;

        StubMailSender(List<SimpleMailMessage> sent, boolean shouldFail) {
            this.sent = sent;
            this.shouldFail = shouldFail;
        }

        @Override
        public void send(SimpleMailMessage simpleMessage) {
            if (shouldFail) throw new MailSendException("SMTP connection refused");
            sent.add(simpleMessage);
        }

        @Override
        public void send(SimpleMailMessage... simpleMessages) {
            for (SimpleMailMessage m : simpleMessages) send(m);
        }

        @Override
        public MimeMessage createMimeMessage() {
            throw new UnsupportedOperationException();
        }

        @Override
        public MimeMessage createMimeMessage(InputStream contentStream) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void send(MimeMessage mimeMessage) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void send(MimeMessage... mimeMessages) {
            throw new UnsupportedOperationException();
        }
    }
}
