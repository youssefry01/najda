package com.najda.backend.device.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Writes the error body of the device API: {@code {"code":..., "message":..., "serverTime":...}}. Every error carries
 * the server time (epoch seconds), so a unit whose clock is off can resynchronise whatever went wrong.
 */
public final class DeviceErrorWriter {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private DeviceErrorWriter() {}

    /** @param detail the precise reason; null to leave it out (production). */
    public static void write(HttpServletResponse response, int status, String code, String message,
                             long serverTimeEpochSeconds, String detail) throws IOException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", code);
        body.put("message", message);
        body.put("serverTime", serverTimeEpochSeconds);
        if (detail != null) {
            body.put("detail", detail);
        }
        byte[] bytes = MAPPER.writeValueAsBytes(body);
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentLength(bytes.length);
        response.getOutputStream().write(bytes);
    }
}