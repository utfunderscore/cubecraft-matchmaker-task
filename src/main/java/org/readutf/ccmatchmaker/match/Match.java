package org.readutf.ccmatchmaker.match;

import org.readutf.ccmatchmaker.queue.Gamemode;

import java.util.List;
import java.util.UUID;

public record Match(
        UUID matchId,
        Gamemode gamemode,
        List<UUID> players,
        long cratedAt
) {
}
