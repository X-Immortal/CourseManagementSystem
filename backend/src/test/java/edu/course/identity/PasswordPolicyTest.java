package edu.course.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import edu.course.shared.DomainException;
import edu.course.shared.ErrorCode;

import org.junit.jupiter.api.Test;

class PasswordPolicyTest {

    @Test
    void validatesUsernameEmailAndPhoneNormalization() {
        assertThat(PasswordPolicy.normalizeUsername("  stu_2026-01 ")).isEqualTo("stu_2026-01");
        assertThat(PasswordPolicy.normalizeRequiredEmail("  User@Example.EDU.CN "))
                .isEqualTo("user@example.edu.cn");
        assertThat(PasswordPolicy.normalizeOptionalEmail("   ")).isNull();
        assertThat(PasswordPolicy.normalizeOptionalPhone(" 13800138000 "))
                .isEqualTo("13800138000");

        assertThatThrownBy(() -> PasswordPolicy.normalizeUsername("ab"))
                .isInstanceOf(DomainException.class)
                .extracting("code")
                .isEqualTo(ErrorCode.INVALID_INPUT);
        assertThatThrownBy(() -> PasswordPolicy.normalizeRequiredEmail("not-an-email"))
                .isInstanceOf(DomainException.class)
                .extracting("code")
                .isEqualTo(ErrorCode.INVALID_INPUT);
    }

    @Test
    void enforcesPasswordStrengthAndGeneratesStrongTemporaryPasswords() {
        PasswordPolicy.validatePassword("Course2026!", "student01");

        assertThatThrownBy(() -> PasswordPolicy.validatePassword("short1", "student01"))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> PasswordPolicy.validatePassword("onlyletters", "student01"))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> PasswordPolicy.validatePassword("12345678", "student01"))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> PasswordPolicy.validatePassword("student01", "student01"))
                .isInstanceOf(DomainException.class);

        for (int i = 0; i < 10; i++) {
            String temp = PasswordPolicy.generateTemporaryPassword();
            assertThat(temp).hasSize(12);
            PasswordPolicy.validatePassword(temp, "someone");
        }
    }

    @Test
    void svgCaptchaGeneratesValidBase64DataUrl() {
        String dataUrl = CaptchaService.buildSvgDataUrl("AB79");
        assertThat(dataUrl).startsWith("data:image/svg+xml;base64,");
    }
}
