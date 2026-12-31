package com.najda.backend.security.token;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseToken;
import org.springframework.stereotype.Component;

@Component
public class FirebaseTokenVerifier implements TokenVerifier {

    @Override
    public VerifiedToken verify(String idToken) throws InvalidTokenException {
        try {
            FirebaseToken token = FirebaseAuth.getInstance().verifyIdToken(idToken);
            return new VerifiedToken(token.getUid(), token.getEmail(), token.isEmailVerified(), (String) token.getClaims().get("phone_number"));
        } catch (FirebaseAuthException | IllegalArgumentException e) {
            throw new InvalidTokenException("Firebase token verification failed", e);
        }
    }
}
