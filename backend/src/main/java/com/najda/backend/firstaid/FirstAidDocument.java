package com.najda.backend.firstaid;

import java.time.Instant;

public record FirstAidDocument(long version, Instant updatedAt, FirstAidContent content) {
}
