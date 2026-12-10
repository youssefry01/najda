package com.najda.backend.device.dto;

import jakarta.validation.constraints.NotNull;

public record TestModeRequest(@NotNull Boolean enabled) {}