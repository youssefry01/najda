package com.najda.backend.device.security;

/** The parts of an HTTP request that authentication looks at. Headers are null when absent. */
public record SignedRequest(
        String method,
        String path,
        String deviceIdHeader,
        String keyVersionHeader,
        String timestampHeader,
        String nonceHeader,
        String signatureHeader,
        byte[] body
) {}