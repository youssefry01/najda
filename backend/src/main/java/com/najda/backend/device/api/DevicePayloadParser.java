package com.najda.backend.device.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.najda.backend.device.model.DeviceEventType;
import com.najda.backend.incident.model.IncidentCategory;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Reads and validates the JSON bodies of the device API. Strict on every field it knows (a wrong type or an
 * out-of-range value is a 400), and tolerant of fields it does not know, so a newer firmware never breaks an older
 * server: that is how the v1 contract stays additive.
 *
 * It parses the very bytes the signature covers, so what was signed is exactly what is validated.
 */
public final class DevicePayloadParser {

    public static final int PROTOCOL_VERSION = 1;

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Pattern EVENT_ID = Pattern.compile("^[A-Za-z0-9_-]{8,64}$");
    private static final Pattern FAULT_CODE = Pattern.compile("^[A-Z0-9_]{1,24}$");
    private static final int MAX_READINGS = 24;
    private static final int MAX_READING_KEY = 32;
    private static final int MAX_READING_STRING = 64;
    private static final int MAX_FAULTS = 8;

    private DevicePayloadParser() {}

    public static DeviceEventRequest parseEvent(byte[] body) {
        ObjectNode root = readObject(body);
        requireVersion(root);

        String eventId = requireString(root, "eventId", 64);
        if (!EVENT_ID.matcher(eventId).matches()) {
            throw DeviceApiException.invalidPayload("eventId must be 8-64 letters, digits, '-' or '_'");
        }

        DeviceEventType type = parseEnum(root, "type", DeviceEventType.class, true);
        IncidentCategory category = parseEnum(root, "category", IncidentCategory.class, false);

        switch (type) {
            case BUTTON -> {
                if (category == null) {
                    throw DeviceApiException.invalidPayload("category is required for a BUTTON event");
                }
            }
            case AUTO_FIRE, PANEL_ALARM -> {
                if (category != null && category != IncidentCategory.FIRE) {
                    throw DeviceApiException.invalidPayload(type + " is always FIRE");
                }
                category = IncidentCategory.FIRE;
            }
            default -> category = null;
        }

        String cancelsEventId = optionalString(root, "cancelsEventId", 64);
        if (type == DeviceEventType.CANCEL) {
            if (cancelsEventId == null || !EVENT_ID.matcher(cancelsEventId).matches()) {
                throw DeviceApiException.invalidPayload("cancelsEventId is required for a CANCEL event");
            }
        } else {
            cancelsEventId = null;
        }

        return new DeviceEventRequest(
                eventId,
                type,
                category,
                optionalInt(root, "inputId", 0, 255),
                cancelsEventId,
                optionalLong(root, "triggeredAt", 0, 99_999_999_999L),
                optionalLong(root, "seq", 0, Long.MAX_VALUE),
                readings(root),
                optionalInt(root, "battery", 0, 100),
                optionalInt(root, "rssi", -150, 0),
                optionalString(root, "fw", 40));
    }

    public static HeartbeatRequest parseHeartbeat(byte[] body) {
        ObjectNode root = readObject(body);
        requireVersion(root);

        List<String> faults = new ArrayList<>();
        JsonNode faultNode = root.get("faults");
        if (faultNode != null && !faultNode.isNull()) {
            if (!faultNode.isArray() || faultNode.size() > MAX_FAULTS) {
                throw DeviceApiException.invalidPayload("faults must be a list of at most " + MAX_FAULTS + " codes");
            }
            for (JsonNode code : faultNode) {
                if (!code.isTextual() || !FAULT_CODE.matcher(code.asText()).matches()) {
                    throw DeviceApiException.invalidPayload("a fault code must be 1-24 characters: A-Z, 0-9, '_'");
                }
                faults.add(code.asText());
            }
        }

        return new HeartbeatRequest(
                optionalInt(root, "battery", 0, 100),
                optionalInt(root, "rssi", -150, 0),
                optionalLong(root, "uptime", 0, Long.MAX_VALUE),
                optionalString(root, "fw", 40),
                readings(root),
                optionalBoolean(root, "tamper"),
                faults,
                optionalInt(root, "queueDepth", 0, 100_000),
                optionalInt(root, "configVersion", 0, 1_000_000));
    }

    /** The readings as compact JSON, for storing; "{}" when there are none. */
    public static String readingsJson(Map<String, Object> readings) {
        try {
            return MAPPER.writeValueAsString(readings == null ? Map.of() : readings);
        } catch (JsonProcessingException e) {
            return "{}";
        }
    }

    // ---- helpers ------------------------------------------------------------------------------------------------

    private static ObjectNode readObject(byte[] body) {
        if (body == null || body.length == 0) {
            throw DeviceApiException.invalidPayload("The request body is empty");
        }
        try {
            JsonNode node = MAPPER.readTree(body);
            if (node == null || !node.isObject()) {
                throw DeviceApiException.invalidPayload("The request body must be a JSON object");
            }
            return (ObjectNode) node;
        } catch (IOException e) {
            throw DeviceApiException.invalidPayload("The request body is not valid JSON");
        }
    }

    private static void requireVersion(ObjectNode root) {
        JsonNode v = root.get("v");
        if (v == null || !v.isInt() || v.asInt() != PROTOCOL_VERSION) {
            throw DeviceApiException.invalidPayload("\"v\" must be " + PROTOCOL_VERSION);
        }
    }

    private static String requireString(ObjectNode root, String field, int maxLength) {
        String value = optionalString(root, field, maxLength);
        if (value == null) {
            throw DeviceApiException.invalidPayload(field + " is required");
        }
        return value;
    }

    private static String optionalString(ObjectNode root, String field, int maxLength) {
        JsonNode node = root.get(field);
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isTextual()) {
            throw DeviceApiException.invalidPayload(field + " must be a string");
        }
        String value = node.asText().trim();
        if (value.isEmpty()) {
            return null;
        }
        if (value.length() > maxLength) {
            throw DeviceApiException.invalidPayload(field + " is longer than " + maxLength + " characters");
        }
        return value;
    }

    private static Integer optionalInt(ObjectNode root, String field, int min, int max) {
        JsonNode node = root.get(field);
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isIntegralNumber() || !node.canConvertToInt()) {
            throw DeviceApiException.invalidPayload(field + " must be an integer");
        }
        int value = node.asInt();
        if (value < min || value > max) {
            throw DeviceApiException.invalidPayload(field + " must be between " + min + " and " + max);
        }
        return value;
    }

    private static Long optionalLong(ObjectNode root, String field, long min, long max) {
        JsonNode node = root.get(field);
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isIntegralNumber() || !node.canConvertToLong()) {
            throw DeviceApiException.invalidPayload(field + " must be an integer");
        }
        long value = node.asLong();
        if (value < min || value > max) {
            throw DeviceApiException.invalidPayload(field + " is out of range");
        }
        return value;
    }

    private static boolean optionalBoolean(ObjectNode root, String field) {
        JsonNode node = root.get(field);
        if (node == null || node.isNull()) {
            return false;
        }
        if (!node.isBoolean()) {
            throw DeviceApiException.invalidPayload(field + " must be true or false");
        }
        return node.asBoolean();
    }

    private static <E extends Enum<E>> E parseEnum(ObjectNode root, String field, Class<E> type, boolean required) {
        String text = optionalString(root, field, 32);
        if (text == null) {
            if (required) {
                throw DeviceApiException.invalidPayload(field + " is required");
            }
            return null;
        }
        try {
            return Enum.valueOf(type, text);
        } catch (IllegalArgumentException e) {
            throw DeviceApiException.invalidPayload(field + " has an unknown value");
        }
    }

    /** Flat readings only: numbers, booleans and short strings. Anything nested or oversized is refused. */
    private static Map<String, Object> readings(ObjectNode root) {
        JsonNode node = root.get("readings");
        Map<String, Object> result = new LinkedHashMap<>();
        if (node == null || node.isNull()) {
            return result;
        }
        if (!node.isObject() || node.size() > MAX_READINGS) {
            throw DeviceApiException.invalidPayload("readings must be an object with at most " + MAX_READINGS + " entries");
        }
        node.properties().forEach(entry -> {
            String key = entry.getKey();
            JsonNode value = entry.getValue();
            if (key.length() > MAX_READING_KEY) {
                throw DeviceApiException.invalidPayload("a readings key is longer than " + MAX_READING_KEY + " characters");
            }
            if (value.isBoolean()) {
                result.put(key, value.asBoolean());
            } else if (value.isIntegralNumber() && value.canConvertToLong()) {
                result.put(key, value.asLong());
            } else if (value.isNumber()) {
                result.put(key, value.asDouble());
            } else if (value.isTextual() && value.asText().length() <= MAX_READING_STRING) {
                result.put(key, value.asText());
            } else {
                throw DeviceApiException.invalidPayload("readings." + key + " must be a number, a boolean or a short string");
            }
        });
        return result;
    }
}