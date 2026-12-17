package edu.course.identity;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/accounts")
class AdminAccountController {
    private final AccountService accounts;

    AdminAccountController(AccountService accounts) {
        this.accounts = accounts;
    }

    record CreateRequest(
            @NotBlank @Size(max = 32) String username,
            @NotBlank @Size(max = 50) String displayName,
            @NotNull Role role,
            @Size(max = 120) String password,
            @Size(max = 100) String department,
            @Size(max = 100) String major,
            Integer entryYear,
            @Size(max = 120) String email,
            @Size(max = 20) String phone,
            Boolean mustChangePassword) {}

    record UpdateRequest(
            @NotBlank @Size(max = 50) String displayName,
            @Size(max = 100) String department,
            @Size(max = 100) String major,
            Integer entryYear,
            @Size(max = 120) String email,
            @Size(max = 20) String phone,
            Boolean rebindProgram) {}

    record StatusRequest(@NotNull AccountStatus status) {}

    record ResetPasswordRequest(@Size(max = 120) String password) {}

    @GetMapping
    AccountService.AdminAccountPage list(
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String major,
            @RequestParam(required = false) Integer entryYear,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return accounts.adminListAccounts(role, status, major, entryYear, keyword, page, size);
    }

    @GetMapping("/{id}")
    AccountService.AccountProfile get(@PathVariable long id) {
        return accounts.adminGetAccount(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    AccountService.AdminPasswordResult create(
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateRequest input) {
        return accounts.adminCreateAccount(
                Actor.id(jwt),
                new AccountService.AdminCreateInput(
                        input.username(),
                        input.displayName(),
                        input.role(),
                        input.password(),
                        input.department(),
                        input.major(),
                        input.entryYear(),
                        input.email(),
                        input.phone(),
                        input.mustChangePassword()));
    }

    @PatchMapping("/{id}")
    AccountService.AccountProfile update(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id,
            @Valid @RequestBody UpdateRequest input) {
        return accounts.adminUpdateAccount(
                Actor.id(jwt),
                id,
                new AccountService.AdminUpdateInput(
                        input.displayName(),
                        input.department(),
                        input.major(),
                        input.entryYear(),
                        input.email(),
                        input.phone(),
                        input.rebindProgram()));
    }

    @PostMapping("/{id}/status")
    AccountService.AccountProfile toggleStatus(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id,
            @Valid @RequestBody StatusRequest input) {
        return accounts.adminToggleStatus(Actor.id(jwt), id, input.status());
    }

    @PostMapping("/{id}/reset-password")
    AccountService.AdminPasswordResult resetPassword(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id,
            @RequestBody(required = false) ResetPasswordRequest input) {
        return accounts.adminResetPassword(
                Actor.id(jwt), id, input == null ? null : input.password());
    }
}
