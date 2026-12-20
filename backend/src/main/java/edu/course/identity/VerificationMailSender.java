package edu.course.identity;

import java.time.Duration;

public interface VerificationMailSender {
    enum Scene {
        REGISTER("账号注册"),
        RESET_PASSWORD("重置密码"),
        CHANGE_EMAIL("更换绑定邮箱");

        private final String label;

        Scene(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    void sendCode(String toEmail, Scene scene, String code, Duration ttl);

    default boolean isExternalDelivery() {
        return false;
    }
}
