package com.najda.backend.device.dto;

import java.time.Instant;

/** Returned once, when a key is rotated. The previous key keeps working until {@code previousKeyValidUntil}. */
public record RotateKeyResponse(String secret, int keyVersion, Instant previousKeyValidUntil, String note) {}