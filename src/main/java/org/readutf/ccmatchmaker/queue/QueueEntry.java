package org.readutf.ccmatchmaker.queue;

import org.jspecify.annotations.NonNull;

import java.util.*;

public record QueueEntry(UUID partyId, List<UUID> members, int rating, long joinedAt) {

    public static @NonNull QueueEntry fromIndividualRatings(UUID partyId, @NonNull Map<UUID, Integer> playersAndRatings) {
        int averageRating = (int) playersAndRatings.values().stream().mapToInt(integer -> integer).average().orElse(0);
        return new QueueEntry(partyId, new ArrayList<>(playersAndRatings.keySet()), averageRating, System.currentTimeMillis());
    }

}
