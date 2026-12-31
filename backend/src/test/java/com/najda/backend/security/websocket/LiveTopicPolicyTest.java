package com.najda.backend.security.websocket;

import static com.najda.backend.support.TestUsers.user;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LiveTopicPolicyTest {

    private final LiveTopicPolicy policy = new LiveTopicPolicy();

    @ParameterizedTest
    @ValueSource(strings = {"/topic/incidents", "/topic/missions", "/topic/units", "/topic/facilities", "/topic/vitals",
            "/topic/hospital-transfers", "/topic/hospital-transfers/4/vitals", "/topic/incidents/7/chat",
            "/topic/incidents/7/responders"})
    void anySignedInUserHearsThatSomethingChanged(String topic) {
        assertTrue(policy.maySubscribe(user(1, "CITIZEN"), topic));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/topic/**", "/topic/*", "/topic/incidents/*/chat", "/topic/users/*/notifications",
            "/queue/anything", "/topic/unknown", "/app/anything", ""})
    void wildcardsAndUnknownTopicsAreRefusedEvenToAnAdmin(String topic) {
        assertFalse(policy.maySubscribe(user(1, "SUPER_ADMIN"), topic));
    }

    @Test
    void notificationsAreOnlyForTheirOwner() {
        assertTrue(policy.maySubscribe(user(5, "CITIZEN"), "/topic/users/5/notifications"));
        assertFalse(policy.maySubscribe(user(5, "SUPER_ADMIN"), "/topic/users/55/notifications"));
    }

    @Test
    void onlyDispatchSeesWhoIsViewingAnIncident() {
        assertTrue(policy.maySubscribe(user(1, "DISPATCHER"), "/topic/incidents/7/presence"));
        assertFalse(policy.maySubscribe(user(1, "CITIZEN"), "/topic/incidents/7/presence"));
    }

    @Test
    void onlyAdminsHearAboutAccountChanges() {
        assertTrue(policy.maySubscribe(user(1, "ADMIN"), "/topic/users"));
        assertFalse(policy.maySubscribe(user(1, "DISPATCHER"), "/topic/users"));
    }
}
