package edu.course.shared;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class ProblemHandler {
    @ExceptionHandler(DomainException.class)
    ProblemDetail domain(DomainException exception) {
        var detail = problem(exception.code().status, exception.code(), exception.getMessage());
        if (!exception.reasons().isEmpty()) detail.setProperty("reasons", exception.reasons());
        return detail;
    }

    @ExceptionHandler(DuplicateKeyException.class)
    ProblemDetail duplicate() {
        return problem(HttpStatus.CONFLICT, ErrorCode.CONFLICT, "该记录已存在，请刷新后核对");
    }

    private static ProblemDetail problem(HttpStatus status, ErrorCode code, String message) {
        var detail = ProblemDetail.forStatusAndDetail(status, message);
        detail.setProperty("code", code);
        return detail;
    }
}
