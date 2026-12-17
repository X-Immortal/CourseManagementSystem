package edu.course.identity;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
class AccountController {
    private final AccountService accounts;
    private final CaptchaService captcha;

    AccountController(AccountService accounts, CaptchaService captcha) {
        this.accounts = accounts;
        this.captcha = captcha;
    }

    record SendEmailCodeRequest(
            @NotNull VerificationMailSender.Scene scene,
            @NotBlank @Size(max = 120) String email,
            @Size(max = 32) String portal,
            @NotBlank @Size(max = 64) String captchaId,
            @NotBlank @Size(max = 16) String captchaCode) {}

    record RegisterRequest(
            @NotBlank @Size(max = 32) String username,
            @NotBlank @Size(max = 50) String displayName,
            @NotBlank @Size(max = 120) String email,
            @NotBlank @Size(max = 16) String emailCode,
            @NotBlank @Size(max = 120) String password,
            @Size(max = 100) String major,
            Integer entryYear,
            @Size(max = 100) String department,
            @Size(max = 20) String phone,
            @Size(max = 100) String website) {}

    record UpdateProfileRequest(
            @NotBlank @Size(max = 50) String displayName,
            @Size(max = 100) String department,
            @Size(max = 100) String major,
            Integer entryYear,
            @Size(max = 20) String phone,
            Boolean rebindProgram) {}

    record ChangeEmailRequest(
            @NotBlank @Size(max = 120) String newEmail,
            @NotBlank @Size(max = 16) String emailCode,
            @NotBlank @Size(max = 120) String currentPassword) {}

    @io.swagger.v3.oas.annotations.security.SecurityRequirements
    @GetMapping("/auth/captcha")
    CaptchaService.ImageCaptcha imageCaptcha(HttpServletRequest request) {
        return captcha.createImageCaptcha(CaptchaService.extractClientIp(request));
    }

    @io.swagger.v3.oas.annotations.security.SecurityRequirements
    @PostMapping(path = "/auth/email-code", headers = "X-Requested-With=CourseManagementSystem")
    ResponseEntity<CaptchaService.EmailCodeDispatch> sendEmailCode(
            @Valid @RequestBody SendEmailCodeRequest input, HttpServletRequest request) {
        var dispatch =
                accounts.sendEmailCode(
                        input.scene(),
                        input.email(),
                        input.portal(),
                        input.captchaId(),
                        input.captchaCode(),
                        CaptchaService.extractClientIp(request));
        return ResponseEntity.accepted().body(dispatch);
    }

    @io.swagger.v3.oas.annotations.security.SecurityRequirements
    @GetMapping("/auth/student/registration-options")
    AccountService.RegistrationOptions registrationOptions() {
        return accounts.registrationOptions();
    }

    @io.swagger.v3.oas.annotations.security.SecurityRequirements
    @PostMapping(
            path = "/auth/student/register",
            headers = "X-Requested-With=CourseManagementSystem")
    ResponseEntity<SessionService.Session> registerStudent(
            @Valid @RequestBody RegisterRequest input, HttpServletRequest request) {
        var issued =
                accounts.registerStudent(
                        new AccountService.RegisterInput(
                                input.username(),
                                input.displayName(),
                                input.email(),
                                input.emailCode(),
                                input.password(),
                                input.major(),
                                input.entryYear(),
                                input.department(),
                                input.phone(),
                                input.website()),
                        CaptchaService.extractClientIp(request));
        return SessionController.sessionResponse(HttpStatus.CREATED, "student", issued, request);
    }

    @GetMapping("/account/profile")
    AccountService.AccountProfile profile(@AuthenticationPrincipal Jwt jwt) {
        return accounts.profile(Actor.id(jwt));
    }

    @PatchMapping("/account/profile")
    AccountService.AccountProfile updateProfile(
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody UpdateProfileRequest input) {
        return accounts.updateProfile(
                Actor.id(jwt),
                new AccountService.UpdateProfileInput(
                        input.displayName(),
                        input.department(),
                        input.major(),
                        input.entryYear(),
                        input.phone(),
                        input.rebindProgram()));
    }

    @PostMapping("/account/email")
    AccountService.AccountProfile changeEmail(
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ChangeEmailRequest input) {
        return accounts.changeEmail(
                Actor.id(jwt),
                new AccountService.ChangeEmailInput(
                        input.newEmail(), input.emailCode(), input.currentPassword()));
    }
}
