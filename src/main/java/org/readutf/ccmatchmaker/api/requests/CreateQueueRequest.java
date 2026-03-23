package org.readutf.ccmatchmaker.api.requests;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record CreateQueueRequest(
        @NotBlank
        String name,
        @Min(1)
        int targetTeamSize,
        @Min(2)
        int numberOfTeams
) {
}
