package com.najda.backend.incident.dto;

/** Outcome of opening an incident for a device: a new one, or the one already open for that device and category. */
public record DeviceSubmitResult(IncidentResponse incident, boolean created) {}