package com.najda.backend.security.token;

/** Proves who holds an ID token. The one door to Firebase verification for both REST calls and the WebSocket. */
public interface TokenVerifier {

    VerifiedToken verify(String idToken) throws InvalidTokenException;
}
