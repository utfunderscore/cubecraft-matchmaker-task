package org.readutf.ccmatchmaker.queue;

import org.jspecify.annotations.Nullable;

import java.util.*;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Represents a collection of players currently waiting to be assigned a game.
 */
public class Queue {

    private final Gamemode gamemode;
    private final Map<UUID, QueueEntry> queueEntries;
    private final ReadWriteLock lock = new ReentrantReadWriteLock();
    private final Lock readLock = lock.readLock();
    private final Lock writeLock = lock.writeLock();

    // Rating TreeMap
    private final TreeMap<Integer, QueueEntry> byRating;

    public Queue(Gamemode gamemode) {
        this.gamemode = gamemode;
        this.queueEntries = new LinkedHashMap<>();
        this.byRating = new TreeMap<>();
    }

    public boolean addPlayer(UUID playerId, int rating) {
        writeLock.lock();
        try {
            if (queueEntries.containsKey(playerId)) {
                return false;
            }
            QueueEntry queueEntry = new QueueEntry(playerId, rating, System.currentTimeMillis());
            this.queueEntries.put(playerId, queueEntry);
            this.byRating.put(queueEntry.rating(), queueEntry);
            return true;
        } finally {
            writeLock.unlock();
        }
    }

    public QueueEntry removePlayer(UUID playerId) {
        writeLock.lock();
        try {
            QueueEntry entry = queueEntries.remove(playerId);
            if (entry != null) {
                byRating.remove(entry.rating());
            }
            return entry;
        } finally {
            writeLock.unlock();
        }
    }

    public List<UUID> matchmake() {
        lock.readLock().lock();
        try {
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
            return Collections.emptyList();
        } finally {
            lock.readLock().unlock();
        }
    }

    public boolean contains(UUID playerId) {
        readLock.lock();
        try {
            return queueEntries.containsKey(playerId);
        } finally {
            readLock.unlock();
        }
    }

    /**
     * @return Immutable copy of the current queue entries
     */
    public Collection<QueueEntry> getEntries() {
        readLock.lock();
        try {
            return List.copyOf(queueEntries.values());
        } finally {
            readLock.unlock();
        }
    }

    public void clear() {
        writeLock.lock();
        try {
            queueEntries.clear();
            byRating.clear();
        } finally {
            writeLock.unlock();
        }
    }

}
