package com.najda.backend.auth.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.najda.backend.auth.dto.RegisterCitizenRequest;
import com.najda.backend.exceptions.EmailNotVerifiedException;
import com.najda.backend.exceptions.TooManyRequestsException;
import com.najda.backend.legal.service.LegalConsentService;
import com.najda.backend.security.ratelimit.InMemoryRateLimiter;
import com.najda.backend.security.ratelimit.ProtectionProperties;
import com.najda.backend.security.token.VerifiedToken;
import com.najda.backend.support.MovableClock;
import com.najda.backend.user.mapper.UserMapper;
import com.najda.backend.user.model.Role;
import com.najda.backend.user.model.User;
import com.najda.backend.user.repository.RoleRepository;
import com.najda.backend.user.repository.UserRepository;
import com.najda.backend.user.service.FirebaseClaimsService;
import com.najda.backend.user.service.ProfileCompletionEvaluator;
import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class SignupProtectionTest {

    private final MovableClock clock = new MovableClock();
    private final UserRepository users = mock(UserRepository.class);
    private final RoleRepository roles = mock(RoleRepository.class);
    private final SignupBrake brake =
            new SignupBrake(new InMemoryRateLimiter(clock), new ProtectionProperties("", 1200, 120, 3, 2));
    private final AuthServiceImpl auth = new AuthServiceImpl(
            users, roles, mock(FirebaseClaimsService.class), mock(UserMapper.class), null, null, null, null,
            mock(ProfileCompletionEvaluator.class), null, null, null, mock(LegalConsentService.class), brake);

    private final RegisterCitizenRequest form = new RegisterCitizenRequest("Mona", "Said", "someone-else@example.com", null, null, null);

    @BeforeEach
    void citizenRole() {
        when(users.findByFirebaseUid(anyString())).thenReturn(Optional.empty());
        when(roles.findByRoleNameIgnoreCase("CITIZEN")).thenReturn(Optional.of(new Role()));
        when(users.save(any())).thenAnswer(call -> {
            User saved = call.getArgument(0);
            saved.setId(1L);
            return saved;
        });
    }

    @Test
    void anIdentityWithoutAProvenEmailGetsNoAccount() {
        assertThrows(EmailNotVerifiedException.class, () -> register(new VerifiedToken("bot", "bot@example.com", false, null)));
        assertThrows(EmailNotVerifiedException.class, () -> register(new VerifiedToken("bot", null, false, "+201000000000")));
        verify(users, never()).save(any());
    }

    @Test
    void theAccountGetsTheProvenEmailWhateverTheRequestSays() {
        register(person(1));
        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).save(saved.capture());
        assertEquals("person1@example.com", saved.getValue().getEmail());
    }

    @Test
    void aWaveOfSignupsFromManyAddressesStopsAndLaterEnds() {
        for (int i = 0; i < 3; i++) register(person(i));
        TooManyRequestsException refused = assertThrows(TooManyRequestsException.class, () -> register(person(4)));
        assertTrue(refused.getMessage().contains("122"));

        clock.advance(Duration.ofHours(1));
        assertDoesNotThrow(() -> register(person(5)));
    }

    @Test
    void refusedIdentitiesDoNotUseUpTheRoomForRealPeople() {
        for (int i = 0; i < 50; i++) {
            assertThrows(EmailNotVerifiedException.class, () -> register(new VerifiedToken("bot", "bot@example.com", false, null)));
        }
        assertDoesNotThrow(() -> register(person(1)));
    }

    @Test
    void emailedCodesHaveTheirOwnLimit() {
        brake.beforeSendingCode();
        brake.beforeSendingCode();
        assertThrows(TooManyRequestsException.class, brake::beforeSendingCode);
        assertDoesNotThrow(() -> register(person(1)));
    }

    private void register(VerifiedToken identity) {
        auth.registerCitizen(identity, form);
    }

    private static VerifiedToken person(int number) {
        return new VerifiedToken("uid-" + number, "person" + number + "@example.com", true, null);
    }
}
