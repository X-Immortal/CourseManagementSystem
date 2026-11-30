package edu.course.shared;

import org.springframework.http.HttpStatus;

public enum ErrorCode {
    INVALID_INPUT(HttpStatus.BAD_REQUEST), NOT_FOUND(HttpStatus.NOT_FOUND),
    FORBIDDEN(HttpStatus.FORBIDDEN), CONFLICT(HttpStatus.CONFLICT);
    final HttpStatus status;
    ErrorCode(HttpStatus status) {
        this.status = status;
    }
}
