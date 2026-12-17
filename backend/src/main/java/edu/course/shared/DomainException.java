package edu.course.shared;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class DomainException extends RuntimeException {
    private final ErrorCode code;

    private final List<?> reasons;

    private final Map<String, Object> properties;

    public DomainException(ErrorCode code, String message) {
        this(code, message, List.of(), Map.of());
    }

    public DomainException(ErrorCode code, String message, List<?> reasons) {
        this(code, message, reasons, Map.of());
    }

    public DomainException(
            ErrorCode code, String message, List<?> reasons, Map<String, Object> properties) {
        super(message);
        this.code = code;
        this.reasons = List.copyOf(reasons);
        this.properties =
                properties == null || properties.isEmpty()
                        ? Map.of()
                        : Collections.unmodifiableMap(new LinkedHashMap<>(properties));
    }

    public List<?> reasons() {
        return reasons;
    }

    public Map<String, Object> properties() {
        return properties;
    }

    public ErrorCode code() {
        return code;
    }
}
