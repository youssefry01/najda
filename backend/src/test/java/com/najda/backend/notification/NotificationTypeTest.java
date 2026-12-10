package com.najda.backend.notification;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.najda.backend.notification.model.NotificationType;
import org.junit.jupiter.api.Test;

class NotificationTypeTest {

    @Test
    void aChatMessageIsDeliveredAtOnceButIsNotAnAlarm() {
        assertTrue(NotificationType.CHAT_MESSAGE.isTimeSensitive());
        assertFalse(NotificationType.CHAT_MESSAGE.isUrgent());
    }

    @Test
    void helpOnItsWayReachesAnIdlePhoneAtOnce() {
        assertTrue(NotificationType.INCIDENT_ACCEPTED.isTimeSensitive());
        assertTrue(NotificationType.INCIDENT_EN_ROUTE.isTimeSensitive());
        assertTrue(NotificationType.INCIDENT_ARRIVED.isTimeSensitive());
    }

    @Test
    void everyUrgentNotificationIsAlsoTimeSensitive() {
        for (NotificationType type : NotificationType.values()) {
            if (type.isUrgent()) {
                assertTrue(type.isTimeSensitive(), type + " is urgent but would wait for a dozing phone");
            }
        }
    }

    @Test
    void routineNoticesCanWait() {
        assertFalse(NotificationType.LEGAL_UPDATED.isTimeSensitive());
        assertFalse(NotificationType.APPLICATION_SUBMITTED.isTimeSensitive());
    }
}