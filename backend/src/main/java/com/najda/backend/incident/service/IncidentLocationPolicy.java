package com.najda.backend.incident.service;

import com.najda.backend.exceptions.InvalidLocationException;
import com.najda.backend.geo.EgyptBoundary;
import com.najda.backend.geo.GeoDistance;
import com.najda.backend.incident.dto.SubmitIncidentRequest;
import com.najda.backend.incident.model.LocationSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Where an incident may be reported from. The one place these rules live. */
@Component
public class IncidentLocationPolicy {

    private final EgyptBoundary egyptBoundary;
    private final boolean allowManualPin;
    private final int manualPinMaxRadiusMeters;

    public IncidentLocationPolicy(
            EgyptBoundary egyptBoundary,
            @Value("${najda.incident-location.allow-manual-pin:false}") boolean allowManualPin,
            @Value("${najda.incident-location.manual-pin-max-radius-meters:300}") int manualPinMaxRadiusMeters) {
        this.egyptBoundary = egyptBoundary;
        this.allowManualPin = allowManualPin;
        this.manualPinMaxRadiusMeters = manualPinMaxRadiusMeters;
    }

    public boolean allowManualPin() {
        return allowManualPin;
    }

    public int manualPinMaxRadiusMeters() {
        return manualPinMaxRadiusMeters;
    }

    public EgyptBoundary egyptBoundary() {
        return egyptBoundary;
    }

    public void validate(SubmitIncidentRequest request) {
        if (request.locationSource() == null) {
            throw new InvalidLocationException("A location source is required");
        }
        if (request.locationSource() != LocationSource.GPS && request.locationSource() != LocationSource.MANUAL_PIN) {
            // The other sources are set by the server; accepting one would skip the distance check below.
            throw new InvalidLocationException("This location source is not allowed");
        }
        requireInEgypt(request.latitude(), request.longitude());

        if (request.locationSource() == LocationSource.MANUAL_PIN) {
            if (!allowManualPin) {
                throw new InvalidLocationException("Placing a pin manually is turned off -- please share your live location");
            }
            requireInEgypt(request.deviceLatitude(), request.deviceLongitude(), "Your device location");

            double distance = GeoDistance.meters(
                    request.latitude(), request.longitude(), request.deviceLatitude(), request.deviceLongitude());
            if (distance > manualPinMaxRadiusMeters) {
                throw new InvalidLocationException(
                        "The pin must be within " + manualPinMaxRadiusMeters + " m of your current location");
            }
        }
    }

    public void requireInEgypt(Double latitude, Double longitude) {
        requireInEgypt(latitude, longitude, "The incident location");
    }

    private void requireInEgypt(Double latitude, Double longitude, String subject) {
        egyptBoundary.requireInside(latitude, longitude, subject);
    }
}
