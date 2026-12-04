package com.najda.backend.device.security;

/** The principal of an authenticated device request: read it in a controller with @AuthenticationPrincipal. */
public record AuthenticatedDevice(Long id, String publicId) {}