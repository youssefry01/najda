package com.najda.backend.device.admin;

import com.najda.backend.incident.model.IncidentCategory;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** The input rules of the admin API, as plain functions with no database and no framework, so each can be unit tested. */
public final class DeviceAdminRules {

    /** What a unit can have fitted. Informational: shown to admins, never used to make decisions. */
    public static final Set<String> CAPABILITIES = Set.of("BUTTONS", "HEAT", "SMOKE", "FLAME", "PANEL", "TAMPER");

    private DeviceAdminRules() {}

    /** Normalises a list of capabilities to a sorted, comma-separated, upper-case string. */
    public static String capabilitiesCsv(List<String> capabilities) {
        if (capabilities == null) {
            return "";
        }
        Set<String> clean = new TreeSet<>();
        for (String capability : capabilities) {
            String value = capability == null ? "" : capability.trim().toUpperCase(Locale.ROOT);
            if (!CAPABILITIES.contains(value)) {
                throw new IllegalArgumentException("Unknown capability '" + capability + "'. Use: "
                        + String.join(", ", new TreeSet<>(CAPABILITIES)));
            }
            clean.add(value);
        }
        return String.join(",", clean);
    }

    /** Input number (0-255) to zone label (1-100 characters), trimmed. */
    public static Map<Integer, String> cleanInputLabels(Map<Integer, String> labels) {
        Map<Integer, String> clean = new LinkedHashMap<>();
        if (labels == null) {
            return clean;
        }
        for (Map.Entry<Integer, String> entry : labels.entrySet()) {
            Integer input = entry.getKey();
            String label = entry.getValue() == null ? "" : entry.getValue().trim();
            if (input == null || input < 0 || input > 255) {
                throw new IllegalArgumentException("An input number must be between 0 and 255");
            }
            if (label.isEmpty() || label.length() > 100) {
                throw new IllegalArgumentException("The label of input " + input + " must be 1-100 characters");
            }
            clean.put(input, label);
        }
        return clean;
    }

    /** A silent category the device may not report at all would be meaningless. */
    public static void requireSilentSubset(Collection<IncidentCategory> silent, Collection<IncidentCategory> allowed) {
        if (!allowed.containsAll(silent)) {
            throw new IllegalArgumentException("Silent categories must be among the allowed categories");
        }
    }

    public static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}