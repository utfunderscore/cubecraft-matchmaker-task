package org.readutf.ccmatchmaker.queue;

import io.micrometer.core.instrument.MeterRegistry;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.readutf.ccmatchmaker.match.Match;
import org.readutf.ccmatchmaker.match.NoopMatchProducer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

@Singleton
public class QueueService {

    private static final Logger log = LoggerFactory.getLogger(QueueService.class);
    @Inject
    NoopMatchProducer matchProducer;

    private final Map<String, Queue> queues;
    private final Map<UUID, String> teamToQueue;
    private final MeterRegistry meterRegistry;

    public QueueService(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
        this.queues = new HashMap<>();
        this.teamToQueue = new HashMap<>();
    }

    public @NonNull Queue createQueue(String name, int numberOfTeams, int teamSize) throws QueueException {
        if (queues.containsKey(name)) {
            throw new QueueException(QueueError.QUEUE_ALREADY_EXISTS, name);
        }
        Queue queue = new Queue(name, teamSize, numberOfTeams);
        queues.put(name, queue);
        return queue;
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
    }

    public @Nullable Match matchmake(String name) throws QueueException {
        Queue queue = getQueue(name);
        if (queue == null) {
            throw new QueueException(QueueError.QUEUE_NOT_FOUND, name);
        }
        List<QueueEntry> teams = queue.matchmake();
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
        return queue.removeTeam(entryId);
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
