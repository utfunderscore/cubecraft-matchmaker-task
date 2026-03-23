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

    public QueueService(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
        this.queues = new HashMap<>();
        this.teamToQueue = new HashMap<>();
        this.queueSizeTrackers = new ConcurrentHashMap<>();
        this.waitTimeMetrics = new ConcurrentHashMap<>();
        this.matchmakingTimers = new ConcurrentHashMap<>();
    }

    public @NonNull Queue createQueue(String name, int numberOfTeams, int teamSize) throws QueueException {
        if (queues.containsKey(name)) {
            throw new QueueException(QueueError.QUEUE_ALREADY_EXISTS, name);
        }
        Queue queue = new Queue(name, teamSize, numberOfTeams);
        queues.put(name, queue);
        registerQueueMetrics(name);
        return queue;
    }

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
    }

    public void addToQueue(String name, UUID entryId, Map<UUID, Integer> players) throws QueueException {
        if (teamToQueue.containsKey(entryId)) {
            throw new QueueException(QueueError.PLAYER_ALREADY_IN_QUEUE, entryId.toString());
        }

        Queue queue = getQueue(name);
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
    }

    public @Nullable Match matchmake(String name) throws QueueException {
        Queue queue = getQueue(name);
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
    }

    public @Nullable QueueEntry removeEntry(UUID entryId) throws QueueException {
        String queueName = teamToQueue.remove(entryId);
        if(queueName == null) {
            throw new QueueException(QueueError.NOT_IN_QUEUE, entryId.toString());
        }

        Queue queue = getQueue(queueName);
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
    }

    public @Nullable Queue getQueue(String queue) {
        return this.queues.get(queue);
    }

    public Collection<Queue> getQueues() {
        return List.copyOf(queues.values());
    }

    public void reset() {
        for (Queue queue : queues.values()) {
            queue.clear();
        }
        queues.clear();
        teamToQueue.clear();
    }

}
