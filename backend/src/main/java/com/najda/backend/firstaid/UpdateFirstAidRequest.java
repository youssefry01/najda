package com.najda.backend.firstaid;

import jakarta.validation.constraints.NotNull;

/** @param baseVersion the version the editor loaded; the save is refused if it has moved on */
public record UpdateFirstAidRequest(@NotNull Long baseVersion, @NotNull FirstAidContent content) {
}
