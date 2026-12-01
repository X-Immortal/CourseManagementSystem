package edu.course.identity;

import org.springframework.security.oauth2.jwt.Jwt;

public final class Actor {
    private Actor() {}

    public static long id(Jwt jwt) {
        return Long.parseLong(jwt.getSubject());
    }
}
