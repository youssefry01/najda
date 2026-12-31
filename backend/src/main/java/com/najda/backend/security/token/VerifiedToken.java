package com.najda.backend.security.token;

/** The parts of a verified Firebase ID token the application uses. */
public record VerifiedToken(String uid, String email, boolean emailVerified, String phoneNumber) {}
