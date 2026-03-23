package org.readutf.ccmatchmaker.match;

import org.readutf.ccmatchmaker.queue.Gamemode;
import org.readutf.ccmatchmaker.queue.QueueEntry;

import java.util.List;
import java.util.UUID;

public record Match(
        UUID matchId,
        String gamemode,
        List<QueueEntry> teams,
        long cratedAt
) {
}
