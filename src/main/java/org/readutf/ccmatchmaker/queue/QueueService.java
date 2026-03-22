package org.readutf.ccmatchmaker.queue;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;
import org.readutf.ccmatchmaker.match.Match;
import org.readutf.ccmatchmaker.match.NoopMatchProducer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Singleton
public class QueueService {

    private static final Logger log = LoggerFactory.getLogger(QueueService.class);
    @Inject
    NoopMatchProducer matchProducer;

    private final Map<Gamemode, Queue> queues;
    private final Map<Gamemode, Object> matchmakeLocks;
    private final MeterRegistry meterRegistry;

    public QueueService(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
        this.queues = new EnumMap<>(Gamemode.class);
        this.matchmakeLocks = new EnumMap<>(Gamemode.class);
        for (Gamemode mode : Gamemode.values()) {
            Queue queue = new Queue(mode);
            queues.put(mode, queue);
            matchmakeLocks.put(mode, new Object());
            Gauge.builder("queue.size", queue, q -> q.getEntries().size())
                    .description("Current queue depth")
                    .tag("mode", mode.name())
                    .register(meterRegistry);
        }
    }

    public boolean addToQueue(Gamemode gamemode, UUID playerId, int rating) {
        @NotNull Queue queue = getQueue(gamemode);
        boolean added = queue.addPlayer(playerId, rating);
        if (added) {
            meterRegistry.counter("queue.joined", "mode", gamemode.name()).increment();
        }
        return added;
    }

    public @Nullable Match matchmake(Gamemode gamemode) {
        Queue queue = getQueue(gamemode);

        synchronized (matchmakeLocks.get(gamemode)) {
            List<UUID> players = queue.matchmake();
            if (players.size() != gamemode.getTargetPlayers()) {
                return null;
            }
            for (UUID player : players) {
                removePlayer(player);
            }
            return matchProducer.findMatch(gamemode, players);
        }
    }

    public void removePlayer(UUID playerId) {
        boolean removed = false;
        for (Map.Entry<Gamemode, Queue> queueEntry : queues.entrySet()) {
            QueueEntry removedEntry = queueEntry.getValue().removePlayer(playerId);
            if (removedEntry != null) {
                removed = true;
                meterRegistry.counter(
                        "queue.left",
                        "mode", queueEntry.getKey().name(),
                        "reason", "manual"
                ).increment();
            }
        }
        if (!removed) {
            meterRegistry.counter("queue.left", "mode", "UNKNOWN", "reason", "not_found").increment();
        }
    }

    public @NotNull Queue getQueue(Gamemode gamemode) {
        return this.queues.computeIfAbsent(gamemode, Queue::new);
    }

    public Collection<Queue> getQueues() {
        return List.copyOf(queues.values());
    }

    public void reset() {
        for (Queue queue : queues.values()) {
            queue.clear();
        }
    }

}
