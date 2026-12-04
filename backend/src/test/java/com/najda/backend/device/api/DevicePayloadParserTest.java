package com.najda.backend.device.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.najda.backend.device.model.DeviceEventType;
import com.najda.backend.incident.model.IncidentCategory;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class DevicePayloadParserTest {

    private static final String ID = "6b1e5a52-0f0e-4d2c-9a5e-3a4a8f6d7c10";

    private static byte[] json(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static DeviceApiException refused(String body) {
        DeviceApiException e = assertThrows(DeviceApiException.class, () -> DevicePayloadParser.parseEvent(json(body)));
        assertEquals(400, e.status());
        assertEquals("INVALID_PAYLOAD", e.code());
        return e;
    }

    @Test
    void parsesAFullButtonEvent() {
        DeviceEventRequest event = DevicePayloadParser.parseEvent(json(
                "{\"v\":1,\"eventId\":\"" + ID + "\",\"type\":\"BUTTON\",\"category\":\"FIRE\",\"triggeredAt\":1796000000,"
                        + "\"seq\":42,\"readings\":{\"tempC\":71.25,\"smoke\":612,\"flame\":true},"
                        + "\"battery\":94,\"rssi\":-61,\"fw\":\"0.3.1\"}"));
        assertEquals(ID, event.eventId());
        assertEquals(DeviceEventType.BUTTON, event.type());
        assertEquals(IncidentCategory.FIRE, event.category());
        assertEquals(1796000000L, event.triggeredAt());
        assertEquals(42L, event.seq());
        assertEquals(71.25, event.readings().get("tempC"));
        assertEquals(612L, event.readings().get("smoke"));
        assertEquals(true, event.readings().get("flame"));
        assertEquals(94, event.battery());
        assertEquals(-61, event.rssi());
        assertEquals("0.3.1", event.firmware());
    }

    @Test
    void anAutomaticFireIsAlwaysFire() {
        DeviceEventRequest event = DevicePayloadParser.parseEvent(json(
                "{\"v\":1,\"eventId\":\"" + ID + "\",\"type\":\"AUTO_FIRE\"}"));
        assertEquals(IncidentCategory.FIRE, event.category());
        DeviceEventRequest panel = DevicePayloadParser.parseEvent(json(
                "{\"v\":1,\"eventId\":\"" + ID + "\",\"type\":\"PANEL_ALARM\",\"category\":\"FIRE\",\"inputId\":2}"));
        assertEquals(IncidentCategory.FIRE, panel.category());
        assertEquals(2, panel.inputId());
    }

    @Test
    void anAutomaticFireCannotClaimAnotherCategory() {
        refused("{\"v\":1,\"eventId\":\"" + ID + "\",\"type\":\"AUTO_FIRE\",\"category\":\"POLICE\"}");
    }

    @Test
    void aButtonNeedsACategory() {
        refused("{\"v\":1,\"eventId\":\"" + ID + "\",\"type\":\"BUTTON\"}");
        refused("{\"v\":1,\"eventId\":\"" + ID + "\",\"type\":\"BUTTON\",\"category\":\"NOPE\"}");
    }

    @Test
    void aCancelNeedsTheEventItCancels() {
        refused("{\"v\":1,\"eventId\":\"" + ID + "\",\"type\":\"CANCEL\"}");
        DeviceEventRequest cancel = DevicePayloadParser.parseEvent(json(
                "{\"v\":1,\"eventId\":\"cancel-0001\",\"type\":\"CANCEL\",\"cancelsEventId\":\"" + ID + "\"}"));
        assertEquals(ID, cancel.cancelsEventId());
        assertNull(cancel.category());
    }

    @Test
    void alertsIgnoreACategoryAndACancelTarget() {
        DeviceEventRequest alert = DevicePayloadParser.parseEvent(json(
                "{\"v\":1,\"eventId\":\"" + ID + "\",\"type\":\"TAMPER\",\"category\":\"FIRE\",\"cancelsEventId\":\"x\"}"));
        assertNull(alert.category());
        assertNull(alert.cancelsEventId());
    }

    @Test
    void ignoresFieldsItDoesNotKnow() {
        DeviceEventRequest event = DevicePayloadParser.parseEvent(json(
                "{\"v\":1,\"eventId\":\"" + ID + "\",\"type\":\"TEST\",\"futureField\":{\"a\":1},\"another\":[1,2]}"));
        assertEquals(DeviceEventType.TEST, event.type());
        assertTrue(event.readings().isEmpty());
    }

    @Test
    void requiresTheProtocolVersion() {
        refused("{\"eventId\":\"" + ID + "\",\"type\":\"TEST\"}");
        refused("{\"v\":2,\"eventId\":\"" + ID + "\",\"type\":\"TEST\"}");
        refused("{\"v\":\"1\",\"eventId\":\"" + ID + "\",\"type\":\"TEST\"}");
    }

    @Test
    void refusesABadEventId() {
        refused("{\"v\":1,\"type\":\"TEST\"}");
        refused("{\"v\":1,\"eventId\":\"short\",\"type\":\"TEST\"}");
        refused("{\"v\":1,\"eventId\":\"has spaces in it!\",\"type\":\"TEST\"}");
        refused("{\"v\":1,\"eventId\":\"" + "x".repeat(65) + "\",\"type\":\"TEST\"}");
        refused("{\"v\":1,\"eventId\":12345678,\"type\":\"TEST\"}");
    }

    @Test
    void refusesAnUnknownOrMissingType() {
        refused("{\"v\":1,\"eventId\":\"" + ID + "\"}");
        refused("{\"v\":1,\"eventId\":\"" + ID + "\",\"type\":\"EXPLODE\"}");
    }

    @Test
    void refusesValuesOutOfRange() {
        refused("{\"v\":1,\"eventId\":\"" + ID + "\",\"type\":\"TEST\",\"battery\":101}");
        refused("{\"v\":1,\"eventId\":\"" + ID + "\",\"type\":\"TEST\",\"battery\":-1}");
        refused("{\"v\":1,\"eventId\":\"" + ID + "\",\"type\":\"TEST\",\"rssi\":5}");
        refused("{\"v\":1,\"eventId\":\"" + ID + "\",\"type\":\"TEST\",\"inputId\":256}");
        refused("{\"v\":1,\"eventId\":\"" + ID + "\",\"type\":\"TEST\",\"battery\":\"high\"}");
        refused("{\"v\":1,\"eventId\":\"" + ID + "\",\"type\":\"TEST\",\"battery\":50.5}");
        refused("{\"v\":1,\"eventId\":\"" + ID + "\",\"type\":\"TEST\",\"fw\":\"" + "1".repeat(41) + "\"}");
    }

    @Test
    void refusesBodiesThatAreNotAJsonObject() {
        assertThrows(DeviceApiException.class, () -> DevicePayloadParser.parseEvent(null));
        assertThrows(DeviceApiException.class, () -> DevicePayloadParser.parseEvent(new byte[0]));
        assertThrows(DeviceApiException.class, () -> DevicePayloadParser.parseEvent(json("[1,2,3]")));
        assertThrows(DeviceApiException.class, () -> DevicePayloadParser.parseEvent(json("\"text\"")));
        assertThrows(DeviceApiException.class, () -> DevicePayloadParser.parseEvent(json("{not json")));
    }

    @Test
    void readingsMustBeFlat() {
        refused("{\"v\":1,\"eventId\":\"" + ID + "\",\"type\":\"TEST\",\"readings\":{\"a\":{\"b\":1}}}");
        refused("{\"v\":1,\"eventId\":\"" + ID + "\",\"type\":\"TEST\",\"readings\":{\"a\":[1]}}");
        refused("{\"v\":1,\"eventId\":\"" + ID + "\",\"type\":\"TEST\",\"readings\":\"hot\"}");
        refused("{\"v\":1,\"eventId\":\"" + ID + "\",\"type\":\"TEST\",\"readings\":{\"a\":\"" + "x".repeat(65) + "\"}}");
    }

    @Test
    void readingsAreLimitedInSize() {
        StringBuilder many = new StringBuilder("{\"v\":1,\"eventId\":\"" + ID + "\",\"type\":\"TEST\",\"readings\":{");
        for (int i = 0; i < 25; i++) {
            many.append(i == 0 ? "" : ",").append("\"k").append(i).append("\":1");
        }
        many.append("}}");
        refused(many.toString());
    }

    @Test
    void readingsRoundTripAsJson() {
        DeviceEventRequest event = DevicePayloadParser.parseEvent(json(
                "{\"v\":1,\"eventId\":\"" + ID + "\",\"type\":\"TEST\",\"readings\":{\"tempC\":21.5,\"flame\":false}}"));
        assertEquals("{\"tempC\":21.5,\"flame\":false}", DevicePayloadParser.readingsJson(event.readings()));
        assertEquals("{}", DevicePayloadParser.readingsJson(null));
    }

    @Test
    void parsesAHeartbeat() {
        HeartbeatRequest hb = DevicePayloadParser.parseHeartbeat(json(
                "{\"v\":1,\"battery\":94,\"rssi\":-61,\"uptime\":86400,\"fw\":\"0.3.1\",\"readings\":{\"tempC\":24.5},"
                        + "\"tamper\":true,\"faults\":[\"PROBE\",\"PANEL_1\"],\"queueDepth\":2,\"configVersion\":3}"));
        assertEquals(94, hb.battery());
        assertEquals(86400L, hb.uptimeSeconds());
        assertTrue(hb.tamper());
        assertEquals("PROBE", hb.faults().get(0));
        assertEquals(2, hb.queueDepth());
        assertEquals(3, hb.configVersion());
    }

    @Test
    void aMinimalHeartbeatIsEnough() {
        HeartbeatRequest hb = DevicePayloadParser.parseHeartbeat(json("{\"v\":1}"));
        assertFalse(hb.tamper());
        assertTrue(hb.faults().isEmpty());
        assertNull(hb.battery());
    }

    @Test
    void refusesABadHeartbeat() {
        assertThrows(DeviceApiException.class, () -> DevicePayloadParser.parseHeartbeat(json("{\"v\":1,\"tamper\":\"yes\"}")));
        assertThrows(DeviceApiException.class, () -> DevicePayloadParser.parseHeartbeat(json("{\"v\":1,\"faults\":\"PROBE\"}")));
        assertThrows(DeviceApiException.class, () -> DevicePayloadParser.parseHeartbeat(json("{\"v\":1,\"faults\":[\"lowercase\"]}")));
        assertThrows(DeviceApiException.class, () -> DevicePayloadParser.parseHeartbeat(json(
                "{\"v\":1,\"faults\":[\"A\",\"B\",\"C\",\"D\",\"E\",\"F\",\"G\",\"H\",\"I\"]}")));
        assertThrows(DeviceApiException.class, () -> DevicePayloadParser.parseHeartbeat(json("{}")));
    }
}