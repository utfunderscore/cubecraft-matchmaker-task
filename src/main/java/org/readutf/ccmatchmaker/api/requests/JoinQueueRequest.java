package org.readutf.ccmatchmaker.api.requests;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.readutf.ccmatchmaker.queue.Gamemode;

/**
 * Request body for POST /queue.
 * <p>
 * Note: Jackson requires a no-args constructor or @JsonCreator to deserialize
 * into records. The @JsonCreator approach is used here to keep it immutable.
 */
public record JoinQueueRequest(

        @NotBlank(message = "playerId must not be blank")
        String playerId,

        @NotNull(message = "mode is required (duel|squad)")
        Gamemode mode,

        @Min(value = 0, message = "rating must be >= 0")
        @Max(value = 10000, message = "rating must be <= 10000")
        int rating
) {
}
 