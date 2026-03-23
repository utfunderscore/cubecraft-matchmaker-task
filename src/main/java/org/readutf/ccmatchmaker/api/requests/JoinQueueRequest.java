package org.readutf.ccmatchmaker.api.requests;

import jakarta.validation.constraints.*;
import org.readutf.ccmatchmaker.queue.Gamemode;

import java.util.Map;
import java.util.UUID;

/**
 * Request body for POST /queue.
 * <p>
 * Note: Jackson requires a no-args constructor or @JsonCreator to deserialize
 * into records. The @JsonCreator approach is used here to keep it immutable.
 */
public record JoinQueueRequest(
        @NotBlank(message = "queue name must not be blank")
        String name,
        @NotEmpty
        Map<UUID, Integer> players
) {
}
 