package org.readutf.ccmatchmaker.queue;

import org.jspecify.annotations.NonNull;

import java.util.*;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Represents a collection of players currently waiting to be assigned a game.
 */
public class Queue {

    private final String name;
    private final int targetTeamSize;
    private final int numberOfTeams;
    private final Map<UUID, QueueEntry> queueEntries;
    private final ReadWriteLock lock;
    private final Lock readLock;
    private final Lock writeLock;

    // Rating TreeMap
    private final TreeMap<Integer, List<QueueEntry>> byRating;

    public Queue(String name, int targetTeamSize, int numberOfTeams) {
        this.name = name;
        this.targetTeamSize = targetTeamSize;
        this.numberOfTeams = numberOfTeams;
        this.queueEntries = new HashMap<>();
        this.byRating = new TreeMap<>();
        this.lock = new ReentrantReadWriteLock();
        this.readLock = lock.readLock();
        this.writeLock = lock.writeLock();
    }

    /**
     * Add players to the queue
     *
     * @param players A map of playerId to their individual rating
     */
    public void addTeam(UUID entryId, @NonNull Map<UUID, Integer> players) throws QueueException {
        writeLock.lock();
        try {
            if (players.size() != targetTeamSize) {
                throw new QueueException(QueueError.INVALID_TEAM_SIZE, "");
            }

            for (UUID uuid : players.keySet()) {
                if (containsPlayer(uuid)) {
                    throw new QueueException(QueueError.PLAYER_ALREADY_IN_QUEUE, uuid.toString());
                }
            }
            QueueEntry entry = QueueEntry.fromIndividualRatings(entryId, players);
            queueEntries.put(entry.partyId(), entry);
            byRating.computeIfAbsent(entry.rating(), ignored -> new ArrayList<>()).add(entry);
        } finally {
            writeLock.unlock();
        }
    }

    public QueueEntry removeTeam(UUID playerId) {
        writeLock.lock();
        try {
            QueueEntry entry = queueEntries.remove(playerId);
            if (entry != null) {
                List<QueueEntry> atRating = byRating.get(entry.rating());
                if (atRating != null) {
                    atRating.removeIf(candidate -> candidate.partyId().equals(entry.partyId()));
                    if (atRating.isEmpty()) {
                        byRating.remove(entry.rating());
                    }
                }
            }
            return entry;
        } finally {
            writeLock.unlock();
        }
    }

    public List<QueueEntry> matchmake() throws QueueException {
        lock.readLock().lock();
        try {
            ArrayList<QueueEntry> sorted = new ArrayList<>(this.queueEntries.values());
            sorted.sort(Comparator.comparingLong(QueueEntry::joinedAt));

            for (QueueEntry pivot : sorted) {
                long waitSeconds = (System.currentTimeMillis() - pivot.joinedAt()) / 1000;
                int tolerance = Math.toIntExact(50 + 10 * Math.floorDiv(waitSeconds, 30));

                NavigableMap<Integer, List<QueueEntry>> range = byRating.subMap(
                        pivot.rating() - tolerance, true,
                        pivot.rating() + tolerance, true
                );

                int extraTeamsNeeded = numberOfTeams - 1;
                List<QueueEntry> list = new ArrayList<>();
                for (List<QueueEntry> entries : range.values()) {
                    for (QueueEntry candidate : entries) {
                        if (!candidate.partyId().equals(pivot.partyId())) {
                            list.add(candidate);
                        }
                    }
                }
                List<QueueEntry> eligible = new ArrayList<>(list);
                eligible.sort(Comparator.comparingLong(c -> Math.abs(c.rating() - pivot.rating())));

                if (eligible.size() < extraTeamsNeeded) {
                    continue;
                }

                List<QueueEntry> teams = new ArrayList<>(numberOfTeams);
                teams.add(pivot);
                for (int i = 0; i < extraTeamsNeeded; i++) {
                    teams.add(eligible.get(i));
                }
                return teams;
            }
        } finally {
            lock.readLock().unlock();
        }
        throw new QueueException(QueueError.NO_VALID_TEAM_FOUND, this.name);
    }

    public boolean containsPlayer(UUID playerId) {
        readLock.lock();
        try {
            return this.queueEntries.values().stream().anyMatch(queueEntry -> queueEntry.members().contains(playerId));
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

    private record BacktrackState(int remaining, List<Integer> currentCombination, int start) {
    }

}
