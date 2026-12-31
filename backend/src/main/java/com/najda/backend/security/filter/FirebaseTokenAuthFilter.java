package com.najda.backend.security.filter;

import com.najda.backend.security.token.InvalidTokenException;
import com.najda.backend.security.token.TokenVerifier;
import com.najda.backend.security.token.VerifiedToken;
import com.najda.backend.user.model.User;
import com.najda.backend.user.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Verifies the Firebase ID token on every request. The verified UID/email/phone are always exposed as request
 * attributes ("firebaseUid", "firebaseEmail", "firebasePhone"): this is what lets a brand-new citizen's
 * registration call prove they hold a valid Firebase identity before any User row exists for them.
 *
 * If a matching User exists, the Spring Security Authentication is set so @PreAuthorize/@AuthenticationPrincipal
 * work for every registered caller -- unless the account is disabled. A disabled account may only read its own
 * profile, which is how the apps learn to show the "account disabled" screen; everything else treats it as
 * signed out (see {@link #ACCOUNT_DISABLED}).
 */
@Component
public class FirebaseTokenAuthFilter extends OncePerRequestFilter {

    /** Set on requests from a disabled account, so the refusal can say why. */
    public static final String ACCOUNT_DISABLED = "accountDisabled";

    /** The {@link VerifiedToken} of the request: proof of who is calling, also before they have an account here. */
    public static final String IDENTITY = "verifiedIdentity";

    private static final String OWN_PROFILE_PATH = "/api/auth/me";
    private static final String BEARER = "Bearer ";

    private final UserRepository userRepository;
    private final TokenVerifier tokenVerifier;

    public FirebaseTokenAuthFilter(UserRepository userRepository, TokenVerifier tokenVerifier) {
        this.userRepository = userRepository;
        this.tokenVerifier = tokenVerifier;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return "OPTIONS".equalsIgnoreCase(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith(BEARER)) {
            try {
                authenticate(request, tokenVerifier.verify(header.substring(BEARER.length())));
            } catch (InvalidTokenException e) {
                logger.warn("Rejected an invalid Firebase token: " + e.getCause().getMessage());
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setContentType("application/json");
                response.getWriter().write("{\"error\":\"Firebase token verification failed\"}");
                return;
            }
        }
        filterChain.doFilter(request, response);
    }

    private void authenticate(HttpServletRequest request, VerifiedToken token) {
        request.setAttribute(IDENTITY, token);
        request.setAttribute("firebaseUid", token.uid());
        request.setAttribute("firebaseEmail", token.email());
        request.setAttribute("firebasePhone", token.phoneNumber());

        Optional<User> found = userRepository.findByFirebaseUidWithAssociations(token.uid());
        if (found.isEmpty()) {
            return;   // a first-time registration call: valid token, no account yet
        }

        User user = found.get();
        if (!user.isEnabled() && !readsOwnProfile(request)) {
            request.setAttribute(ACCOUNT_DISABLED, true);
            return;
        }
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
    }

    private static boolean readsOwnProfile(HttpServletRequest request) {
        return "GET".equals(request.getMethod()) && OWN_PROFILE_PATH.equals(request.getRequestURI());
    }
}
