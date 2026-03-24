package org.readutf.ccmatchmaker.queue;

import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.readutf.ccmatchmaker.match.Match;
import org.readutf.ccmatchmaker.match.NoopMatchProducer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Service responsible for managing matchmaking queues.
 * <p>
 * Handles queue lifecycle (creation, reset), team enrollment, matchmaking execution,
 * and Micrometer metrics tracking for queue size, wait times, and matchmaking duration.
 * All public operations are thread-safe via a {@link ReentrantReadWriteLock}.
 * </p>
 */
@Singleton
public class QueueService {

    private static final Logger log = LoggerFactory.getLogger(QueueService.class);
    @Inject
    NoopMatchProducer matchProducer;

    private final Map<String, Queue> queues;
    private final Map<UUID, String> teamToQueue;
    private final MeterRegistry meterRegistry;
    private final Map<String, AtomicInteger> queueSizeTrackers;
    private final Map<String, DistributionSummary> waitTimeMetrics;
    private final Map<String, Timer> matchmakingTimers;
    private final ReadWriteLock lock;
    private final Lock readLock;
    private final Lock writeLock;

    public QueueService(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
        this.queues = new ConcurrentHashMap<>();
        this.teamToQueue = new ConcurrentHashMap<>();
        this.queueSizeTrackers = new ConcurrentHashMap<>();
        this.waitTimeMetrics = new ConcurrentHashMap<>();
        this.matchmakingTimers = new ConcurrentHashMap<>();
        this.lock = new ReentrantReadWriteLock();
        this.readLock = lock.readLock();
        this.writeLock = lock.writeLock();
    }

    /**
     * Creates a new matchmaking queue with the given configuration.
     *
     * @param name          the unique name of the queue
     * @param numberOfTeams the number of teams required to form a match
     * @param teamSize      the number of players per team
     * @return the newly created {@link Queue}
     * @throws QueueException if a queue with the given name already exists
     */
    public @NonNull Queue createQueue(String name, int numberOfTeams, int teamSize) throws QueueException {
        writeLock.lock();
        try {
            if (queues.containsKey(name)) {
                throw new QueueException(QueueError.QUEUE_ALREADY_EXISTS, name);
            }
            Queue queue = new Queue(name, teamSize, numberOfTeams);
            queues.put(name, queue);
            registerQueueMetrics(name);
            return queue;
        } finally {
            writeLock.unlock();
        }
    }

    /**
     * Registers Micrometer metrics for a newly created queue.
     * <p>
     * Tracks current queue size (gauge), team wait time distribution, and
     * matchmaking algorithm execution duration.
     * </p>
     *
     * @param queueName the name of the queue to register metrics for
     */
    private void registerQueueMetrics(String queueName) {
        // Queue size gauge
        AtomicInteger sizeTracker = new AtomicInteger(0);
        queueSizeTrackers.put(queueName, sizeTracker);
        Gauge.builder("queue.size", sizeTracker, AtomicInteger::get)
                .tag("queue_name", queueName)
                .description("Current number of teams in queue")
                .register(meterRegistry);

        // Wait time distribution
        DistributionSummary waitTimeMetric = DistributionSummary.builder("queue.wait_time.seconds")
                .tag("queue_name", queueName)
                .description("Time players spend in queue before match or leave")
                .baseUnit("seconds")
                .serviceLevelObjectives(30, 60, 120, 180, 300)
                .register(meterRegistry);
        waitTimeMetrics.put(queueName, waitTimeMetric);

        // Matchmaking duration timer
        Timer matchmakingTimer = Timer.builder("matchmaking.duration")
                .tag("queue_name", queueName)
                .description("Time taken to execute matchmaking algorithm")
                .serviceLevelObjectives(
                        Duration.ofMillis(50),
                        Duration.ofMillis(100),
                        Duration.ofMillis(200),
                        Duration.ofMillis(500)
                )
                .register(meterRegistry);
        matchmakingTimers.put(queueName, matchmakingTimer);

        // Register match spread metrics
        matchProducer.registerRatingSpreadMetric(queueName);
    }

    /**
     * Adds a team to the specified queue.
     *
     * @param name    the name of the queue to join
     * @param entryId the unique ID representing this team's queue entry
     * @param players a map of player UUIDs to their skill ratings
     * @throws QueueException if the team is already in a queue, or the queue does not exist
     */
    public void addToQueue(String name, UUID entryId, Map<UUID, Integer> players) throws QueueException {
        writeLock.lock();
        try {
            if (teamToQueue.containsKey(entryId)) {
                throw new QueueException(QueueError.PLAYER_ALREADY_IN_QUEUE, entryId.toString());
            }

            Queue queue = getQueueInternal(name);
            if (queue == null) {
                throw new QueueException(QueueError.QUEUE_NOT_FOUND, name);
            }
            queue.addTeam(entryId, players);
            teamToQueue.put(entryId, name);

            // Increment queue size metric
            AtomicInteger sizeTracker = queueSizeTrackers.get(name);
            if (sizeTracker != null) {
                sizeTracker.incrementAndGet();
            }
        } finally {
            writeLock.unlock();
        }
    }

    /**
     * Attempts to form a match from the teams currently in the specified queue.
     * <p>
     * Returns {@code null} if there are not enough teams to form a match.
     * </p>
     *
     * @param name the name of the queue to run matchmaking on
     * @return a {@link Match} if enough teams were available, or {@code null} otherwise
     * @throws QueueException if the queue does not exist
     */
    public @Nullable Match matchmake(String name) throws QueueException {
        writeLock.lock();
        try {
            Queue queue = getQueueInternal(name);
            if (queue == null) {
                throw new QueueException(QueueError.QUEUE_NOT_FOUND, name);
            }

            // Time the matchmaking execution
            Timer timer = matchmakingTimers.get(name);
            List<QueueEntry> teams;
            if (timer != null) {
                Timer.Sample sample = Timer.start();
                try {
                    teams = queue.matchmake();
                } finally {
                    sample.stop(timer);
                }
            } else {
                teams = queue.matchmake();
            }

            // Record wait time for all matched teams
            DistributionSummary waitTimeMetric = waitTimeMetrics.get(name);
            if (waitTimeMetric != null) {
                for (QueueEntry team : teams) {
                    long waitTimeSeconds = (System.currentTimeMillis() - team.joinedAt()) / 1000;
                    waitTimeMetric.record(waitTimeSeconds);
                }
            }

            // Decrement queue size for matched teams
            AtomicInteger sizeTracker = queueSizeTrackers.get(name);
            if (sizeTracker != null) {
                sizeTracker.addAndGet(-teams.size());
            }

            // Remove matched teams from tracking
            for (QueueEntry team : teams) {
                teamToQueue.remove(team.partyId());
            }

            return matchProducer.findMatch(name, teams);
        } finally {
            writeLock.unlock();
        }
    }

    /**
     * Removes a team from whichever queue it is currently in.
     * <p>
     * Records the team's wait time before removal.
     * </p>
     *
     * @param entryId the unique ID of the team's queue entry
     * @return the removed {@link QueueEntry}, or {@code null} if the entry was not found in the queue
     * @throws QueueException if the team is not currently in any queue, or the queue no longer exists
     */
    public @Nullable QueueEntry removeEntry(UUID entryId) throws QueueException {
        writeLock.lock();
        try {
            String queueName = teamToQueue.remove(entryId);
            if (queueName == null) {
                throw new QueueException(QueueError.NOT_IN_QUEUE, entryId.toString());
            }

            Queue queue = getQueueInternal(queueName);
            if (queue == null) {
                throw new QueueException(QueueError.QUEUE_NOT_FOUND, queueName);
            }
            QueueEntry entry = queue.removeTeam(entryId);

            // Record wait time for leaving team
            if (entry != null) {
                DistributionSummary waitTimeMetric = waitTimeMetrics.get(queueName);
                if (waitTimeMetric != null) {
                    long waitTimeSeconds = (System.currentTimeMillis() - entry.joinedAt()) / 1000;
                    waitTimeMetric.record(waitTimeSeconds);
                }
            }

            // Decrement queue size metric
            AtomicInteger sizeTracker = queueSizeTrackers.get(queueName);
            if (sizeTracker != null) {
                sizeTracker.decrementAndGet();
            }

            return entry;
        } finally {
            writeLock.unlock();
        }
    }

    /**
     * Retrieves a queue by name.
     *
     * @param queue the name of the queue
     * @return the {@link Queue}, or {@code null} if no queue with that name exists
     */
    public @Nullable Queue getQueue(String queue) {
        readLock.lock();
        try {
            return this.queues.get(queue);
        } finally {
            readLock.unlock();
        }
    }

    /**
     * Internal method for accessing a queue without acquiring a lock.
     * Should only be called when the caller already holds the read or write lock.
     *
     * @param queue the name of the queue
     * @return the {@link Queue}, or {@code null} if not found
     */
    private @Nullable Queue getQueueInternal(String queue) {
        return this.queues.get(queue);
    }

    /**
     * Returns an unmodifiable snapshot of all currently registered queues.
     *
     * @return a read-only collection of all {@link Queue} instances
     */
    public Collection<Queue> getQueues() {
        readLock.lock();
        try {
            return List.copyOf(queues.values());
        } finally {
            readLock.unlock();
        }
    }

    /**
     * Clears all queues and removes all team-to-queue mappings.
     * <p>
     * This is a destructive operation — all queue state is lost. Intended for
     * testing or administrative resets.
     * </p>
     */
    public void reset() {
        writeLock.lock();
        try {
            for (Queue queue : queues.values()) {
                queue.clear();
            }
            queues.clear();
            teamToQueue.clear();
        } finally {
            writeLock.unlock();
        }
    }
}