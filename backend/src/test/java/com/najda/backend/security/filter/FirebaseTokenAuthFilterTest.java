package com.najda.backend.security.filter;

import static com.najda.backend.support.TestUsers.disabled;
import static com.najda.backend.support.TestUsers.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.najda.backend.security.configuration.ApiAuthenticationEntryPoint;
import com.najda.backend.security.token.InvalidTokenException;
import com.najda.backend.security.token.TokenVerifier;
import com.najda.backend.security.token.VerifiedToken;
import com.najda.backend.user.model.User;
import com.najda.backend.user.repository.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

class FirebaseTokenAuthFilterTest {

    private final UserRepository users = mock(UserRepository.class);
    private final TokenVerifier verifier = mock(TokenVerifier.class);
    private final FirebaseTokenAuthFilter filter = new FirebaseTokenAuthFilter(users, verifier);
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void anEnabledAccountIsSignedIn() throws Exception {
        call("GET", "/api/incidents/mine", Optional.of(user(1, "CITIZEN")));
        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void aDisabledAccountIsTreatedAsSignedOutAndToldWhy() throws Exception {
        MockHttpServletRequest request = call("GET", "/api/incidents/queue", Optional.of(disabled(1, "DISPATCHER")));
        assertNull(SecurityContextHolder.getContext().getAuthentication());

        new ApiAuthenticationEntryPoint().commence(request, response, null);
        assertEquals(403, response.getStatus());
        assertTrue(response.getContentAsString().contains("ACCOUNT_DISABLED"));
    }

    @Test
    void aDisabledAccountCanStillReadItsOwnProfileSoTheAppCanExplain() throws Exception {
        call("GET", "/api/auth/me", Optional.of(disabled(1, "CITIZEN")));
        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void aNewPersonWithoutAnAccountKeepsTheirProvenIdentityForRegistration() throws Exception {
        MockHttpServletRequest request = call("POST", "/api/auth/register/citizen", Optional.empty());
        assertEquals("uid", request.getAttribute("firebaseUid"));
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void anInvalidTokenIsRefused() throws Exception {
        when(verifier.verify("bad")).thenThrow(new InvalidTokenException("no", new IllegalArgumentException("expired")));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/incidents/mine");
        request.addHeader("Authorization", "Bearer bad");
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(401, response.getStatus());
        assertNull(chain.getRequest());
    }

    private MockHttpServletRequest call(String method, String path, Optional<User> account) throws Exception {
        when(verifier.verify("good")).thenReturn(new VerifiedToken("uid", "a@example.com", true, null));
        when(users.findByFirebaseUidWithAssociations("uid")).thenReturn(account);
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.addHeader("Authorization", "Bearer good");
        filter.doFilter(request, response, new MockFilterChain());
        return request;
    }
}
