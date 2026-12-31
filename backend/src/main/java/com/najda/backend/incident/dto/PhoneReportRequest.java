package com.najda.backend.incident.dto;

import com.najda.backend.incident.model.IncidentCategory;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * An emergency a dispatcher writes down while on the phone. Also used to correct it later.
 *
 * @param callerPhone     the number the call came from: mobile, landline or short number. Null when it was hidden.
 * @param address         what the caller said; when empty it is looked up from the pin
 * @param clientRequestId random id that makes a double click or a retry return the report already created
 */
public record PhoneReportRequest(
        @NotNull IncidentCategory category,
        @NotBlank @Size(max = 5000) String description,
        @Size(max = 120) String callerName,
        @Pattern(regexp = "\\+?[0-9]{3,15}", message = "must be 3 to 15 digits") String callerPhone,
        @NotNull Double latitude,
        @NotNull Double longitude,
        @Size(max = 255) String address,
        @Min(0) @Max(999) int injuredCount,
        @NotNull @Pattern(regexp = "[A-Za-z0-9_-]{8,64}") String clientRequestId
) {}
