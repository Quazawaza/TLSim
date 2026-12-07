package com.tlsim.persistence;

import java.nio.file.Path;
import java.time.Instant;

public record SaveSlotInfo(
        String slotName,
        String displayName,
        Path filePath,
        Instant lastModified,
        int year,
        long budget,
        String difficultyName,
        int formatVersion
) {
}
