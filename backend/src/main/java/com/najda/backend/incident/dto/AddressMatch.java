package com.najda.backend.incident.dto;

/** A place found for the address a caller gave. */
public record AddressMatch(String label, double latitude, double longitude) {}
