package com.najda.backend.incident.dto;

/**
 * How a dispatcher can reach an incident's caller.
 *
 * @param phone         the caller's phone number: a citizen's only when it is verified, a phone caller's as noted by
 *                      the dispatcher; null when there is none.
 * @param phoneVerified whether {@code phone} was verified. Always false for a phone caller.
 */
public record CallerContactResponse(String phone, boolean phoneVerified) {}