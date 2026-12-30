package com.najda.backend.user;

import static com.najda.backend.support.TestUsers.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.najda.backend.audit.model.AuditLog;
import com.najda.backend.audit.repository.AuditLogRepository;
import com.najda.backend.facility.repository.FacilityRepository;
import com.najda.backend.facility.service.FacilityService;
import com.najda.backend.user.mapper.UserMapper;
import com.najda.backend.user.model.User;
import com.najda.backend.user.repository.UserRepository;
import com.najda.backend.user.service.ProfileCompletionEvaluator;
import com.najda.backend.user.service.UserEventPublisher;
import com.najda.backend.user.service.UserServiceImpl;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

/** An Admin must never be able to change, lock out or take over a Super Admin. */
@ExtendWith(MockitoExtension.class)
class SuperAdminProtectionTest {

    @Mock private UserRepository users;
    @Mock private UserMapper mapper;
    @Mock private AuditLogRepository auditLogs;
    @Mock private FacilityRepository facilities;
    @Mock private FacilityService facilityService;
    @Mock private ProfileCompletionEvaluator evaluator;
    @Mock private UserEventPublisher events;
    @InjectMocks private UserServiceImpl service;

    private final User admin = user(1, "ADMIN");
    private final User superAdmin = user(2, "SUPER_ADMIN");
    private final User citizen = user(3, "CITIZEN");

    @BeforeEach
    void signInAsAdmin() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(admin, null, admin.getAuthorities()));
        lenient().when(users.findById(2L)).thenReturn(Optional.of(superAdmin));
        lenient().when(users.findByIdForUpdate(2L)).thenReturn(Optional.of(superAdmin));
        lenient().when(users.findById(3L)).thenReturn(Optional.of(citizen));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void anAdminCannotTouchASuperAdminInAnyWay() {
        assertThrows(AccessDeniedException.class, () -> service.adminOverrideEmail(2L, "attacker@example.com"));
        assertThrows(AccessDeniedException.class, () -> service.resendPasswordReset(2L));
        assertThrows(AccessDeniedException.class, () -> service.adminSetPhoneVerified(admin, 2L, true, null));
        assertThrows(AccessDeniedException.class, () -> service.updateFacility(2L, null));
        assertThrows(AccessDeniedException.class, () -> service.disableUser(2L));
        assertThrows(AccessDeniedException.class, () -> service.enableUser(2L));
        verify(users, never()).save(any());
    }

    @Test
    void disablingAnAccountIsAudited() {
        service.disableUser(3L);

        ArgumentCaptor<AuditLog> entry = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogs).save(entry.capture());
        assertEquals("USER_DISABLED", entry.getValue().getAction());
        assertEquals(1L, entry.getValue().getActorUserId());
        assertEquals(3L, entry.getValue().getTargetUserId());
    }
}
