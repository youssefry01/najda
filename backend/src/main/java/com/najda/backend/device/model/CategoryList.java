package com.najda.backend.device.model;

import com.najda.backend.incident.model.IncidentCategory;
import java.util.Collection;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** Reads and writes a set of incident categories stored as a comma-separated column ("FIRE,MEDICAL"). */
public final class CategoryList {

    private CategoryList() {}

    /** @throws IllegalArgumentException if a token is not a known category. */
    public static Set<IncidentCategory> parse(String csv) {
        Set<IncidentCategory> result = EnumSet.noneOf(IncidentCategory.class);
        if (csv == null || csv.isBlank()) {
            return result;
        }
        for (String part : csv.split(",")) {
            String token = part.trim();
            if (!token.isEmpty()) {
                result.add(IncidentCategory.valueOf(token.toUpperCase(Locale.ROOT)));
            }
        }
        return result;
    }

    @SuppressWarnings("null")
    public static String format(Collection<IncidentCategory> categories) {
        if (categories == null) {
            return "";
        }
        return categories.stream().distinct().sorted().map(Enum::name).collect(Collectors.joining(","));
    }
}