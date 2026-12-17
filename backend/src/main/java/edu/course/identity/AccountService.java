package edu.course.identity;

import edu.course.program.ProgramModels;
import edu.course.program.ProgramService;
import edu.course.shared.AuditAction;
import edu.course.shared.AuditTrail;
import edu.course.shared.DomainException;
import edu.course.shared.ErrorCode;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Service
public class AccountService {
    private final AccountMapper accounts;
    private final BCryptPasswordEncoder passwords;
    private final SessionService sessions;
    private final CaptchaService captcha;
    private final ProgramService programs;
    private final AuditTrail audit;
    private final boolean registrationEnabled;

    AccountService(
            AccountMapper accounts,
            BCryptPasswordEncoder passwords,
            SessionService sessions,
            CaptchaService captcha,
            ProgramService programs,
            AuditTrail audit,
            @Value("${app.security.registration.enabled:true}") boolean registrationEnabled) {
        this.accounts = accounts;
        this.passwords = passwords;
        this.sessions = sessions;
        this.captcha = captcha;
        this.programs = programs;
        this.audit = audit;
        this.registrationEnabled = registrationEnabled;
    }

    public record ProgramSummary(long id, String code, String name, String major, int entryYear) {}

    public record AccountProfile(
            long id,
            String username,
            String displayName,
            Role role,
            AccountStatus status,
            String department,
            String major,
            Integer entryYear,
            String email,
            String phone,
            boolean mustChangePassword,
            Instant lastLoginAt,
            Instant passwordChangedAt,
            Instant createdAt,
            ProgramSummary boundProgram) {}

    public record RegistrationOptions(
            boolean registrationEnabled, List<String> majors, List<Integer> entryYears) {}

    public record AdminAccountPage(List<AccountProfile> items, long total, int page, int size) {}

    public record AdminPasswordResult(AccountProfile account, String temporaryPassword) {}

    public record RegisterInput(
            String username,
            String displayName,
            String email,
            String emailCode,
            String password,
            String major,
            Integer entryYear,
            String department,
            String phone,
            String website) {}

    public record UpdateProfileInput(
            String displayName,
            String department,
            String major,
            Integer entryYear,
            String phone,
            Boolean rebindProgram) {}

    public record ChangeEmailInput(String newEmail, String emailCode, String currentPassword) {}

    public record ChangePasswordInput(String currentPassword, String newPassword) {}

    public record ResetPasswordInput(String email, String emailCode, String newPassword) {}

    public record AdminCreateInput(
            String username,
            String displayName,
            Role role,
            String password,
            String department,
            String major,
            Integer entryYear,
            String email,
            String phone,
            Boolean mustChangePassword) {}

    public record AdminUpdateInput(
            String displayName,
            String department,
            String major,
            Integer entryYear,
            String email,
            String phone,
            Boolean rebindProgram) {}

    public RegistrationOptions registrationOptions() {
        var programOptions = programs.registrationOptions();
        return new RegistrationOptions(
                registrationEnabled, programOptions.majors(), programOptions.entryYears());
    }

    public CaptchaService.EmailCodeDispatch sendEmailCode(
            VerificationMailSender.Scene scene,
            String rawEmail,
            String portal,
            String captchaId,
            String captchaCode,
            String clientIp) {
        String email = PasswordPolicy.normalizeRequiredEmail(rawEmail);
        boolean shouldDeliver = true;
        if (scene == VerificationMailSender.Scene.REGISTER) {
            if (!registrationEnabled) {
                throw new DomainException(ErrorCode.FORBIDDEN, "当前暂未开放自助注册");
            }
            if (accounts.existsByEmailExcluding(email, null)) {
                throw new DomainException(ErrorCode.CONFLICT, "该邮箱已被注册，请直接登录或找回密码");
            }
        } else if (scene == VerificationMailSender.Scene.CHANGE_EMAIL) {
            if (accounts.existsByEmailExcluding(email, null)) {
                throw new DomainException(ErrorCode.CONFLICT, "该邮箱已被其他账号使用");
            }
        } else if (scene == VerificationMailSender.Scene.RESET_PASSWORD) {
            Role role = parsePortalOrNull(portal);
            Account target =
                    role != null
                            ? accounts.findByEmailAndRole(email, role.name())
                            : accounts.findByEmail(email);
            shouldDeliver = target != null && target.isActive();
        }
        return captcha.sendEmailCode(scene, email, captchaId, captchaCode, clientIp, shouldDeliver);
    }

    @Transactional
    SessionService.Issued registerStudent(RegisterInput input, String clientIp) {
        if (!registrationEnabled) {
            throw new DomainException(ErrorCode.FORBIDDEN, "当前暂未开放自助注册");
        }
        if (input.website() != null && !input.website().isBlank()) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "请求校验失败");
        }
        captcha.enforceRateLimit(
                "register", clientIp, 10, Duration.ofHours(1), "当前网络注册过于频繁，请稍后再试");

        String username = PasswordPolicy.normalizeUsername(input.username());
        String displayName = PasswordPolicy.normalizeDisplayName(input.displayName());
        String email = PasswordPolicy.normalizeRequiredEmail(input.email());
        PasswordPolicy.validatePassword(input.password(), username);
        String major = PasswordPolicy.normalizeOptionalText(input.major(), 100, "专业");
        Integer entryYear = PasswordPolicy.normalizeOptionalEntryYear(input.entryYear());
        String department = PasswordPolicy.normalizeOptionalText(input.department(), 100, "院系");
        String phone = PasswordPolicy.normalizeOptionalPhone(input.phone());

        if (accounts.existsByUsername(username)) {
            throw new DomainException(ErrorCode.CONFLICT, "该用户名已被注册");
        }
        if (accounts.existsByEmailExcluding(email, null)) {
            throw new DomainException(ErrorCode.CONFLICT, "该邮箱已被注册");
        }

        captcha.verifyEmailCode(VerificationMailSender.Scene.REGISTER, email, input.emailCode());

        Instant now = Instant.now();
        Account account = new Account();
        account.username = username;
        account.passwordHash = passwords.encode(input.password());
        account.displayName = displayName;
        account.role = Role.STUDENT;
        account.status = AccountStatus.ACTIVE;
        account.major = major;
        account.entryYear = entryYear;
        account.department = department;
        account.email = email;
        account.phone = phone;
        account.tokenVersion = 1;
        account.mustChangePassword = false;
        account.lastLoginAt = now;
        account.passwordChangedAt = now;
        account.createdAt = now;
        account.updatedAt = now;

        try {
            accounts.insert(account);
        } catch (DuplicateKeyException ex) {
            throw new DomainException(ErrorCode.CONFLICT, "用户名或邮箱已被注册");
        }

        if (major != null && entryYear != null) {
            programs.bindMatchingProgram(account.id, account.id, major, entryYear);
        }
        audit.record(
                account.id,
                AuditAction.REGISTER_ACCOUNT,
                null,
                account.id,
                "学生自助注册账号 " + account.username);
        return sessions.issueNewSession(account);
    }

    public AccountProfile profile(long userId) {
        Account account = requireAccount(userId);
        return toProfile(account);
    }

    @Transactional
    public AccountProfile updateProfile(long userId, UpdateProfileInput input) {
        Account account = accounts.lockById(userId);
        if (account == null) {
            throw new DomainException(ErrorCode.NOT_FOUND, "账号不存在");
        }
        String displayName = PasswordPolicy.normalizeDisplayName(input.displayName());
        String department = PasswordPolicy.normalizeOptionalText(input.department(), 100, "院系");
        String major = PasswordPolicy.normalizeOptionalText(input.major(), 100, "专业");
        Integer entryYear = PasswordPolicy.normalizeOptionalEntryYear(input.entryYear());
        String phone = PasswordPolicy.normalizeOptionalPhone(input.phone());

        account.displayName = displayName;
        account.department = department;
        account.phone = phone;
        if (account.role == Role.STUDENT) {
            account.major = major;
            account.entryYear = entryYear;
        }
        account.updatedAt = Instant.now();
        accounts.updateById(account);

        if (account.role == Role.STUDENT
                && !Boolean.FALSE.equals(input.rebindProgram())
                && major != null
                && entryYear != null) {
            programs.bindMatchingProgram(userId, userId, major, entryYear);
        }

        audit.record(userId, AuditAction.UPDATE_PROFILE, null, userId, "更新个人账号资料");
        return toProfile(account);
    }

    @Transactional
    public AccountProfile changeEmail(long userId, ChangeEmailInput input) {
        Account account = accounts.lockById(userId);
        if (account == null) {
            throw new DomainException(ErrorCode.NOT_FOUND, "账号不存在");
        }
        if (input.currentPassword() == null
                || !passwords.matches(input.currentPassword(), account.passwordHash)) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "当前密码不正确");
        }
        String newEmail = PasswordPolicy.normalizeRequiredEmail(input.newEmail());
        if (accounts.existsByEmailExcluding(newEmail, userId)) {
            throw new DomainException(ErrorCode.CONFLICT, "该邮箱已被其他账号使用");
        }
        captcha.verifyEmailCode(
                VerificationMailSender.Scene.CHANGE_EMAIL, newEmail, input.emailCode());

        account.email = newEmail;
        account.updatedAt = Instant.now();
        try {
            accounts.updateById(account);
        } catch (DuplicateKeyException ex) {
            throw new DomainException(ErrorCode.CONFLICT, "该邮箱已被其他账号使用");
        }
        audit.record(userId, AuditAction.CHANGE_EMAIL, null, userId, "更换绑定邮箱");
        return toProfile(account);
    }

    @Transactional
    SessionService.Issued changePassword(long userId, Role role, ChangePasswordInput input) {
        Account account = accounts.lockById(userId);
        if (account == null || account.role != role) {
            throw new DomainException(ErrorCode.NOT_FOUND, "账号不存在");
        }
        if (input.currentPassword() == null
                || !passwords.matches(input.currentPassword(), account.passwordHash)) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "当前密码不正确");
        }
        PasswordPolicy.validatePassword(input.newPassword(), account.username);
        if (input.currentPassword().equals(input.newPassword())) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "新密码不能与当前密码相同");
        }

        Instant now = Instant.now();
        account.passwordHash = passwords.encode(input.newPassword());
        account.passwordChangedAt = now;
        account.mustChangePassword = false;
        account.tokenVersion = account.currentTokenVersion() + 1;
        account.updatedAt = now;
        accounts.updateById(account);

        sessions.revokeAllSessions(account.role, account.id);
        audit.record(userId, AuditAction.CHANGE_PASSWORD, null, userId, "修改账号登录密码");
        return sessions.issueNewSession(account);
    }

    @Transactional
    SessionService.Issued revokeOtherSessions(long userId, Role role) {
        Account account = accounts.lockById(userId);
        if (account == null || account.role != role) {
            throw new DomainException(ErrorCode.NOT_FOUND, "账号不存在");
        }
        account.tokenVersion = account.currentTokenVersion() + 1;
        account.updatedAt = Instant.now();
        accounts.updateById(account);

        sessions.revokeAllSessions(account.role, account.id);
        audit.record(userId, AuditAction.REVOKE_SESSIONS, null, userId, "退出其他设备登录会话");
        return sessions.issueNewSession(account);
    }

    @Transactional
    public void resetPasswordByEmail(Role role, ResetPasswordInput input, String clientIp) {
        captcha.enforceRateLimit(
                "reset", clientIp, 10, Duration.ofHours(1), "重置密码操作过于频繁，请稍后再试");
        String email = PasswordPolicy.normalizeRequiredEmail(input.email());
        captcha.verifyEmailCode(
                VerificationMailSender.Scene.RESET_PASSWORD, email, input.emailCode());

        Account account = accounts.findByEmailAndRole(email, role.name());
        if (account == null) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "邮箱验证码无效或已过期，请重新获取");
        }
        account = accounts.lockById(account.id);
        if (account == null || !account.isActive()) {
            throw new DomainException(ErrorCode.FORBIDDEN, "该账号已被停用，请联系教务管理员");
        }
        PasswordPolicy.validatePassword(input.newPassword(), account.username);

        Instant now = Instant.now();
        account.passwordHash = passwords.encode(input.newPassword());
        account.passwordChangedAt = now;
        account.mustChangePassword = false;
        account.tokenVersion = account.currentTokenVersion() + 1;
        account.updatedAt = now;
        accounts.updateById(account);

        sessions.revokeAllSessions(account.role, account.id);
        captcha.clearLoginFailures(account.role, account.username);
        captcha.clearLoginFailures(account.role, email);
        audit.record(
                account.id,
                AuditAction.RESET_PASSWORD_BY_EMAIL,
                null,
                account.id,
                "通过邮箱验证码重置密码");
    }

    public AdminAccountPage adminListAccounts(
            String role,
            String status,
            String major,
            Integer entryYear,
            String keyword,
            int page,
            int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        int offset = (safePage - 1) * safeSize;
        String cleanRole = normalizeEnumFilter(role);
        String cleanStatus = normalizeEnumFilter(status);
        String cleanMajor = major == null || major.isBlank() ? null : major.strip();
        String cleanKeyword = keyword == null || keyword.isBlank() ? null : keyword.strip();

        long total = accounts.countAccounts(cleanRole, cleanStatus, cleanMajor, entryYear, cleanKeyword);
        List<AccountProfile> items =
                accounts
                        .searchAccounts(
                                cleanRole,
                                cleanStatus,
                                cleanMajor,
                                entryYear,
                                cleanKeyword,
                                safeSize,
                                offset)
                        .stream()
                        .map(this::toProfileWithoutProgram)
                        .toList();
        return new AdminAccountPage(items, total, safePage, safeSize);
    }

    public AccountProfile adminGetAccount(long id) {
        return toProfile(requireAccount(id));
    }

    @Transactional
    public AdminPasswordResult adminCreateAccount(long actorId, AdminCreateInput input) {
        if (input.role() == null) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "请选择账号角色");
        }
        String username = PasswordPolicy.normalizeUsername(input.username());
        String displayName = PasswordPolicy.normalizeDisplayName(input.displayName());
        String email = PasswordPolicy.normalizeOptionalEmail(input.email());
        String phone = PasswordPolicy.normalizeOptionalPhone(input.phone());
        String department = PasswordPolicy.normalizeOptionalText(input.department(), 100, "院系");
        String major =
                input.role() == Role.STUDENT
                        ? PasswordPolicy.normalizeOptionalText(input.major(), 100, "专业")
                        : null;
        Integer entryYear =
                input.role() == Role.STUDENT
                        ? PasswordPolicy.normalizeOptionalEntryYear(input.entryYear())
                        : null;

        String rawPassword =
                (input.password() == null || input.password().isBlank())
                        ? PasswordPolicy.generateTemporaryPassword()
                        : input.password();
        PasswordPolicy.validatePassword(rawPassword, username);

        if (accounts.existsByUsername(username)) {
            throw new DomainException(ErrorCode.CONFLICT, "该用户名已存在");
        }
        if (email != null && accounts.existsByEmailExcluding(email, null)) {
            throw new DomainException(ErrorCode.CONFLICT, "该邮箱已被其他账号使用");
        }

        Instant now = Instant.now();
        Account account = new Account();
        account.username = username;
        account.passwordHash = passwords.encode(rawPassword);
        account.displayName = displayName;
        account.role = input.role();
        account.status = AccountStatus.ACTIVE;
        account.department = department;
        account.major = major;
        account.entryYear = entryYear;
        account.email = email;
        account.phone = phone;
        account.tokenVersion = 1;
        account.mustChangePassword = !Boolean.FALSE.equals(input.mustChangePassword());
        account.passwordChangedAt = now;
        account.createdAt = now;
        account.updatedAt = now;

        try {
            accounts.insert(account);
        } catch (DuplicateKeyException ex) {
            throw new DomainException(ErrorCode.CONFLICT, "用户名或邮箱已存在");
        }

        if (account.role == Role.STUDENT && major != null && entryYear != null) {
            programs.bindMatchingProgram(actorId, account.id, major, entryYear);
        }

        audit.record(
                actorId,
                AuditAction.ADMIN_CREATE_ACCOUNT,
                null,
                account.id,
                "创建" + roleLabel(account.role) + "账号 " + account.username);
        return new AdminPasswordResult(toProfile(account), rawPassword);
    }

    @Transactional
    public AccountProfile adminUpdateAccount(long actorId, long targetId, AdminUpdateInput input) {
        Account account = accounts.lockById(targetId);
        if (account == null) {
            throw new DomainException(ErrorCode.NOT_FOUND, "账号不存在");
        }
        String displayName = PasswordPolicy.normalizeDisplayName(input.displayName());
        String department = PasswordPolicy.normalizeOptionalText(input.department(), 100, "院系");
        String email = PasswordPolicy.normalizeOptionalEmail(input.email());
        String phone = PasswordPolicy.normalizeOptionalPhone(input.phone());
        if (email != null && accounts.existsByEmailExcluding(email, targetId)) {
            throw new DomainException(ErrorCode.CONFLICT, "该邮箱已被其他账号使用");
        }

        account.displayName = displayName;
        account.department = department;
        account.email = email;
        account.phone = phone;
        if (account.role == Role.STUDENT) {
            account.major = PasswordPolicy.normalizeOptionalText(input.major(), 100, "专业");
            account.entryYear = PasswordPolicy.normalizeOptionalEntryYear(input.entryYear());
        }
        account.updatedAt = Instant.now();
        try {
            accounts.updateById(account);
        } catch (DuplicateKeyException ex) {
            throw new DomainException(ErrorCode.CONFLICT, "该邮箱已被其他账号使用");
        }

        if (account.role == Role.STUDENT
                && Boolean.TRUE.equals(input.rebindProgram())
                && account.major != null
                && account.entryYear != null) {
            programs.bindMatchingProgram(actorId, targetId, account.major, account.entryYear);
        }

        audit.record(
                actorId,
                AuditAction.ADMIN_UPDATE_ACCOUNT,
                null,
                targetId,
                "更新账号 " + account.username + " 信息");
        return toProfile(account);
    }

    @Transactional
    public AccountProfile adminToggleStatus(long actorId, long targetId, AccountStatus status) {
        if (status == null) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "请指定目标状态");
        }
        Account account = accounts.lockById(targetId);
        if (account == null) {
            throw new DomainException(ErrorCode.NOT_FOUND, "账号不存在");
        }
        if (status == AccountStatus.DISABLED) {
            if (actorId == targetId) {
                throw new DomainException(ErrorCode.CONFLICT, "不能停用当前正在使用的管理员账号");
            }
            if (account.role == Role.ADMIN
                    && account.isActive()
                    && accounts.countActiveAdmins() <= 1) {
                throw new DomainException(ErrorCode.CONFLICT, "至少需保留一名活跃教务管理员");
            }
        }
        account.status = status;
        if (status == AccountStatus.DISABLED) {
            account.tokenVersion = account.currentTokenVersion() + 1;
        }
        account.updatedAt = Instant.now();
        accounts.updateById(account);

        if (status == AccountStatus.DISABLED) {
            sessions.revokeAllSessions(account.role, account.id);
        }
        audit.record(
                actorId,
                AuditAction.ADMIN_TOGGLE_ACCOUNT_STATUS,
                null,
                targetId,
                (status == AccountStatus.DISABLED ? "停用" : "启用") + "账号 " + account.username);
        return toProfileWithoutProgram(account);
    }

    @Transactional
    public AdminPasswordResult adminResetPassword(
            long actorId, long targetId, String customPassword) {
        Account account = accounts.lockById(targetId);
        if (account == null) {
            throw new DomainException(ErrorCode.NOT_FOUND, "账号不存在");
        }
        String rawPassword =
                (customPassword == null || customPassword.isBlank())
                        ? PasswordPolicy.generateTemporaryPassword()
                        : customPassword;
        PasswordPolicy.validatePassword(rawPassword, account.username);

        Instant now = Instant.now();
        account.passwordHash = passwords.encode(rawPassword);
        account.passwordChangedAt = now;
        account.mustChangePassword = true;
        account.tokenVersion = account.currentTokenVersion() + 1;
        account.updatedAt = now;
        accounts.updateById(account);

        sessions.revokeAllSessions(account.role, account.id);
        captcha.clearLoginFailures(account.role, account.username);
        if (account.email != null) {
            captcha.clearLoginFailures(account.role, account.email);
        }

        audit.record(
                actorId,
                AuditAction.ADMIN_RESET_PASSWORD,
                null,
                targetId,
                "重置账号 " + account.username + " 密码");
        return new AdminPasswordResult(toProfileWithoutProgram(account), rawPassword);
    }

    private Account requireAccount(long id) {
        Account account = accounts.selectById(id);
        if (account == null) {
            throw new DomainException(ErrorCode.NOT_FOUND, "账号不存在");
        }
        return account;
    }

    private AccountProfile toProfile(Account account) {
        ProgramSummary bound = null;
        if (account.role == Role.STUDENT) {
            ProgramModels.Plan plan = programs.studentPlan(account.id);
            if (plan != null && plan.version() != null) {
                var v = plan.version();
                bound = new ProgramSummary(v.id(), v.code(), v.name(), v.major(), v.entryYear());
            }
        }
        return toProfile(account, bound);
    }

    private AccountProfile toProfileWithoutProgram(Account account) {
        return toProfile(account, null);
    }

    private static AccountProfile toProfile(Account account, ProgramSummary bound) {
        return new AccountProfile(
                account.id,
                account.username,
                account.displayName,
                account.role,
                account.status == null ? AccountStatus.ACTIVE : account.status,
                account.department,
                account.major,
                account.entryYear,
                account.email,
                account.phone,
                account.requiresPasswordChange(),
                account.lastLoginAt,
                account.passwordChangedAt,
                account.createdAt,
                bound);
    }

    private static Role parsePortalOrNull(String portal) {
        if (portal == null || portal.isBlank()) return null;
        try {
            return Role.valueOf(portal.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static String normalizeEnumFilter(String raw) {
        if (raw == null || raw.isBlank()) return null;
        return raw.strip().toUpperCase(Locale.ROOT);
    }

    private static String roleLabel(Role role) {
        return switch (role) {
            case STUDENT -> "学生";
            case TEACHER -> "教师";
            case ADMIN -> "教务管理员";
        };
    }
}
