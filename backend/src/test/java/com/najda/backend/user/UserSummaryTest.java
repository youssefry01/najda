package com.najda.backend.user;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.najda.backend.user.dto.UserSummaryResponse;
import com.najda.backend.user.repository.UserRepository.RoleCount;
import com.najda.backend.user.service.UserServiceImpl;
import java.util.List;
import org.junit.jupiter.api.Test;

class UserSummaryTest {

    private static RoleCount row(String role, long total) {
        return new RoleCount() {
            @Override
            public String getRoleName() {
                return role;
            }

            @Override
            public long getTotal() {
                return total;
            }
        };
    }

    @Test
    void theTotalIsTheSumOfEveryRole() {
        UserSummaryResponse summary = UserServiceImpl.summarize(List.of(row("CITIZEN", 120), row("DISPATCHER", 4), row("ADMIN", 2)));

        assertEquals(126, summary.total());
        assertEquals(120L, summary.byRole().get("CITIZEN"));
        assertEquals(4L, summary.byRole().get("DISPATCHER"));
    }

    @Test
    void aRoleNobodyHoldsIsAbsent() {
        UserSummaryResponse summary = UserServiceImpl.summarize(List.of(row("CITIZEN", 3)));

        assertEquals(List.of("CITIZEN"), List.copyOf(summary.byRole().keySet()));
    }

    @Test
    void noUsersIsAZeroTotal() {
        UserSummaryResponse summary = UserServiceImpl.summarize(List.of());

        assertEquals(0, summary.total());
        assertEquals(0, summary.byRole().size());
    }
}