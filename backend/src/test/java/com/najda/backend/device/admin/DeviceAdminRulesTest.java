package com.najda.backend.device.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.najda.backend.incident.model.IncidentCategory;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DeviceAdminRulesTest {

    @Test
    void capabilitiesAreSortedUpperCasedAndDeduplicated() {
        assertEquals("BUTTONS,HEAT,SMOKE", DeviceAdminRules.capabilitiesCsv(List.of("smoke", " heat ", "BUTTONS", "Heat")));
    }

    @Test
    void noCapabilitiesIsAnEmptyString() {
        assertEquals("", DeviceAdminRules.capabilitiesCsv(null));
        assertEquals("", DeviceAdminRules.capabilitiesCsv(List.of()));
    }

    @Test
    void anUnknownCapabilityIsRefusedAndTheMessageListsTheValidOnes() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> DeviceAdminRules.capabilitiesCsv(List.of("LASER")));
        assertTrue(e.getMessage().contains("LASER"));
        assertTrue(e.getMessage().contains("BUTTONS, FLAME, HEAT, PANEL, SMOKE, TAMPER"));
        assertThrows(IllegalArgumentException.class, () -> DeviceAdminRules.capabilitiesCsv(java.util.Arrays.asList("HEAT", null)));
    }

    @Test
    void inputLabelsAreTrimmed() {
        Map<Integer, String> labels = new LinkedHashMap<>();
        labels.put(1, "  Kitchen ");
        labels.put(255, "Generator room");
        assertEquals(Map.of(1, "Kitchen", 255, "Generator room"), DeviceAdminRules.cleanInputLabels(labels));
    }

    @Test
    void noInputLabelsIsAnEmptyMap() {
        assertTrue(DeviceAdminRules.cleanInputLabels(null).isEmpty());
    }

    @Test
    void anInputNumberMustBeBetween0And255() {
        assertThrows(IllegalArgumentException.class, () -> DeviceAdminRules.cleanInputLabels(Map.of(256, "x")));
        assertThrows(IllegalArgumentException.class, () -> DeviceAdminRules.cleanInputLabels(Map.of(-1, "x")));
        assertEquals(Map.of(0, "x"), DeviceAdminRules.cleanInputLabels(Map.of(0, "x")));
    }

    @Test
    void aLabelMustBeBetween1And100Characters() {
        assertThrows(IllegalArgumentException.class, () -> DeviceAdminRules.cleanInputLabels(Map.of(1, "   ")));
        assertThrows(IllegalArgumentException.class, () -> DeviceAdminRules.cleanInputLabels(Map.of(1, "x".repeat(101))));
        assertEquals(100, DeviceAdminRules.cleanInputLabels(Map.of(1, "x".repeat(100))).get(1).length());
    }

    @Test
    void silentCategoriesMustBeAllowedOnes() {
        DeviceAdminRules.requireSilentSubset(Set.of(IncidentCategory.POLICE), Set.of(IncidentCategory.POLICE, IncidentCategory.FIRE));
        DeviceAdminRules.requireSilentSubset(Set.of(), Set.of(IncidentCategory.FIRE));
        assertThrows(IllegalArgumentException.class,
                () -> DeviceAdminRules.requireSilentSubset(Set.of(IncidentCategory.POLICE), Set.of(IncidentCategory.FIRE)));
    }

    @Test
    void blankBecomesNullAndTextIsTrimmed() {
        assertNull(DeviceAdminRules.blankToNull(null));
        assertNull(DeviceAdminRules.blankToNull("   "));
        assertEquals("Building B", DeviceAdminRules.blankToNull("  Building B "));
    }
}