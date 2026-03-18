package org.readutf.ccmatchmaker.queue;

import java.util.UUID;

public record QueueEntry(UUID playerId, int rating, long joinedAt) {



}
