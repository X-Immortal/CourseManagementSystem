package edu.course.identity;

import edu.course.shared.DomainException;
import edu.course.shared.ErrorCode;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.regex.Pattern;

public final class PasswordPolicy {
    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[a-zA-Z0-9_-]{4,32}$");
    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,63}$");
    private static final Pattern PHONE_PATTERN = Pattern.compile("^[0-9+\\-()\\s]{6,20}$");
    private static final String UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String LOWER = "abcdefghjkmnpqrstuvwxyz";
    private static final String DIGITS = "23456789";
    private static final String SYMBOLS = "!@#$%^&*";
    private static final String ALL = UPPER + LOWER + DIGITS + SYMBOLS;
    private static final SecureRandom RANDOM = new SecureRandom();

    private PasswordPolicy() {}

    public static String normalizeUsername(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "请输入用户名");
        }
        String value = raw.strip();
        if (!USERNAME_PATTERN.matcher(value).matches()) {
            throw new DomainException(
                    ErrorCode.INVALID_INPUT, "用户名需为 4–32 位字母、数字、下划线或短横线");
        }
        return value;
    }

    public static String normalizeDisplayName(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "请输入姓名或昵称");
        }
        String value = raw.strip();
        if (value.length() > 50) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "姓名或昵称不能超过 50 个字符");
        }
        return value;
    }

    public static String normalizeRequiredEmail(String raw) {
        String email = normalizeOptionalEmail(raw);
        if (email == null) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "请输入邮箱地址");
        }
        return email;
    }

    public static String normalizeOptionalEmail(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.strip().toLowerCase(Locale.ROOT);
        if (value.length() > 120 || !EMAIL_PATTERN.matcher(value).matches()) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "邮箱格式不正确");
        }
        return value;
    }

    public static String normalizeOptionalPhone(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.strip();
        if (!PHONE_PATTERN.matcher(value).matches()) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "手机号格式不正确");
        }
        return value;
    }

    public static String normalizeOptionalText(String raw, int maxLength, String label) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.strip();
        if (value.length() > maxLength) {
            throw new DomainException(
                    ErrorCode.INVALID_INPUT, label + "不能超过 " + maxLength + " 个字符");
        }
        return value;
    }

    public static Integer normalizeOptionalEntryYear(Integer year) {
        if (year == null) {
            return null;
        }
        if (year < 1990 || year > 2100) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "入学年份需在 1990 至 2100 之间");
        }
        return year;
    }

    public static void validatePassword(String password, String username) {
        if (password == null || password.length() < 8 || password.length() > 120) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "密码长度需在 8 至 120 位之间");
        }
        boolean hasLetter = false;
        boolean hasDigit = false;
        for (int i = 0; i < password.length(); i++) {
            char ch = password.charAt(i);
            if (Character.isLetter(ch)) hasLetter = true;
            if (Character.isDigit(ch)) hasDigit = true;
        }
        if (!hasLetter || !hasDigit) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "密码需同时包含字母和数字");
        }
        if (username != null && !username.isBlank() && password.equalsIgnoreCase(username.strip())) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "密码不能与用户名相同");
        }
    }

    public static String generateTemporaryPassword() {
        char[] chars = new char[12];
        chars[0] = UPPER.charAt(RANDOM.nextInt(UPPER.length()));
        chars[1] = LOWER.charAt(RANDOM.nextInt(LOWER.length()));
        chars[2] = DIGITS.charAt(RANDOM.nextInt(DIGITS.length()));
        chars[3] = SYMBOLS.charAt(RANDOM.nextInt(SYMBOLS.length()));
        for (int i = 4; i < chars.length; i++) {
            chars[i] = ALL.charAt(RANDOM.nextInt(ALL.length()));
        }
        for (int i = chars.length - 1; i > 0; i--) {
            int j = RANDOM.nextInt(i + 1);
            char tmp = chars[i];
            chars[i] = chars[j];
            chars[j] = tmp;
        }
        return new String(chars);
    }
}
