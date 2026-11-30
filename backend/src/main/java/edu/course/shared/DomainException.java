package edu.course.shared;

import java.util.List;

public class DomainException extends RuntimeException {
    private final ErrorCode code;

    private final List<?> reasons;

    public DomainException(ErrorCode code, String message) {
        this(code, message, List.of());
    }

    public DomainException(ErrorCode code, String message, List<?> reasons) {
        super(message);
        this.code = code;
        this.reasons = List.copyOf(reasons);
    }

    public List<?> reasons() {
        return reasons;
    }

    public ErrorCode code() {
        return code;
    }
}
