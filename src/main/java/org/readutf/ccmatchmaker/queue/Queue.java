package org.readutf.ccmatchmaker.queue;

import org.jspecify.annotations.NonNull;

import java.util.*;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Represents a matchmaking queue, holding teams waiting to be assigned a game.
 * <p>
 * Teams are indexed both by ID and by rating to allow efficient skill-based matchmaking.
 * All public operations are thread-safe via a {@link ReentrantReadWriteLock}.
 * </p>
 */
public class Queue {

    private final String name;
    private final int targetTeamSize;
    private final int numberOfTeams;
    private final Map<UUID, QueueEntry> queueEntries;
    private final ReadWriteLock lock;
    private final Lock readLock;
    private final Lock writeLock;

    /**
     * Teams indexed by their average rating for range-based matchmaking lookups.
     */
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
     * Adds a team to the queue.
     * <p>
     * The team's average rating is derived from the individual player ratings provided.
     * </p>
     *
     * @param entryId the unique ID for this queue entry
     * @param players a map of player UUIDs to their individual ratings
     * @throws QueueException if the number of players does not match {@code targetTeamSize},
     *                        or if any player is already present in the queue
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

    /**
     * Removes a team from the queue by its entry ID.
     *
     * @param entryId the unique ID of the queue entry to remove
     * @return the removed {@link QueueEntry}, or {@code null} if no entry with that ID exists
     */
    public QueueEntry removeTeam(UUID entryId) {
        writeLock.lock();
        try {
            QueueEntry entry = queueEntries.remove(entryId);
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

    /**
     * Attempts to find a valid set of teams to form a match.
     * <p>
     * Iterates teams in order of wait time (oldest first). For each team, a rating
     * tolerance window is calculated that widens the longer they have been waiting,
     * then searches for the closest-rated eligible opponents within that window.
     * </p>
     *
     * @return a list of {@link QueueEntry} instances forming a complete match,
     * of size {@code numberOfTeams}
     * @throws QueueException if no valid combination of teams could be found
     */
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

    /**
     * Returns whether a player is currently present in any entry in this queue.
     *
     * @param playerId the UUID of the player to check
     * @return {@code true} if the player is in the queue, {@code false} otherwise
     */
    public boolean containsPlayer(UUID playerId) {
        readLock.lock();
        try {
            return this.queueEntries.values().stream().anyMatch(queueEntry -> queueEntry.members().contains(playerId));
        } finally {
            readLock.unlock();
        }
    }

    /**
     * Returns an immutable snapshot of all current queue entries.
     *
     * @return a read-only collection of {@link QueueEntry} instances
     */
    public Collection<QueueEntry> getEntries() {
        readLock.lock();
        try {
            return List.copyOf(queueEntries.values());
        } finally {
            readLock.unlock();
        }
    }

    /**
     * Removes all teams from the queue and clears the rating index.
     */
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