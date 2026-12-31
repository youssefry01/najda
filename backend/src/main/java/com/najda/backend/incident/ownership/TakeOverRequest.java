package com.najda.backend.incident.ownership;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Why an incident is being taken from the dispatcher handling it. Kept on its timeline. */
public record TakeOverRequest(@NotBlank @Size(max = 200) String reason) {}
