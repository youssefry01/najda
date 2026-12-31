package com.najda.backend.security.token;

/** The ID token is missing, malformed, expired or not issued for this Firebase project. */
public class InvalidTokenException extends Exception {

    public InvalidTokenException(String message, Throwable cause) {
        super(message, cause);
    }
}
