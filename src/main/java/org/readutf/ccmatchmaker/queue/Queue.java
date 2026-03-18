package org.readutf.ccmatchmaker.queue;

import java.util.*;

/**
 * Represents a collection of players currently waiting to be assigned a game.
 */
public class Queue {

    private final Gamemode gamemode;
    private final Map<UUID, QueueEntry> queueEntries;

    // Rating TreeMap
    private final TreeMap<Integer, QueueEntry> byRating;

    public Queue(Gamemode gamemode) {
        this.gamemode = gamemode;
        this.queueEntries = new LinkedHashMap<>();
        this.byRating = new TreeMap<>();
    }

    public boolean addPlayer(UUID playerId, int rating) {
        if (queueEntries.containsKey(playerId)) {
            return false;
        }
        QueueEntry queueEntry = new QueueEntry(playerId, rating, System.currentTimeMillis());
        this.queueEntries.put(playerId, queueEntry);
        this.byRating.put(queueEntry.rating(), queueEntry);
        return true;
    }

    public QueueEntry removePlayer(UUID playerId) {
        QueueEntry entry = queueEntries.remove(playerId);
        if (entry != null) {
            byRating.remove(entry.rating());
        }
        return entry;
    }

    public boolean contains(UUID playerId) {
        return queueEntries.containsKey(playerId);
    }

    public List<UUID> matchmake() {
        List<QueueEntry> sorted = new ArrayList<>(this.queueEntries.values());
        sorted.sort(Comparator.comparingLong(QueueEntry::joinedAt));

        for (QueueEntry pivot : sorted) {
            long waitSeconds = (System.currentTimeMillis() - pivot.joinedAt()) / 1000;
            int tolerance = Math.toIntExact(50 + 10 * Math.floorDiv(waitSeconds, 30));

            NavigableMap<Integer, QueueEntry> range = byRating.subMap(
                    pivot.rating() - tolerance, true,
                    pivot.rating() + tolerance, true
            );

            int fillersNeeded = this.gamemode.getTargetPlayers() - 1;
            if (range.size() - 1 < fillersNeeded) continue;

            List<QueueEntry> eligible = new ArrayList<>(range.values());
            eligible.remove(pivot);
            eligible.sort(Comparator.comparingLong(c -> Math.abs(c.rating() - pivot.rating())));

            List<UUID> match = new ArrayList<>(this.gamemode.getTargetPlayers());
            match.add(pivot.playerId());
            for (int i = 0; i < fillersNeeded; i++) {
                match.add(eligible.get(i).playerId());
            }
            return match;
        }

        return null;
    }

    /**
     * @return Immutable copy of the current queue entries
     */
    public Collection<QueueEntry> getEntries() {
        return List.copyOf(queueEntries.values());
    }

    public void clear() {
        queueEntries.clear();
        byRating.clear();
    }

}
