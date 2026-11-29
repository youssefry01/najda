package com.najda.backend.user.dto;

import java.util.Map;

/**
 * Headline numbers for the admin users screen, counted over every user (not the page on screen).
 *
 * @param total  every user.
 * @param byRole the count per role name; a role nobody holds is absent.
 */
public record UserSummaryResponse(long total, Map<String, Long> byRole) {}