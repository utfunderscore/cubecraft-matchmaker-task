package org.readutf.ccmatchmaker.queue;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;
import org.readutf.ccmatchmaker.match.Match;
import org.readutf.ccmatchmaker.match.NoopMatchProducer;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QueueServiceIntegrationTest {

    @Test
    void createQueueReturnsQueueAndRegistersIt() throws QueueException {
        QueueService service = newService();

        Queue created = service.createQueue("duel", 2, 1);

        assertNotNull(created);
        assertEquals(created, service.getQueue("duel"));
    }

    @Test
    void createQueueThrowsWhenQueueAlreadyExists() {
        QueueService service = newService();
        getQueuesReflection(service).put("duel", new Queue("duel", 1, 2));

        QueueException thrown = assertThrows(QueueException.class, () -> service.createQueue("duel", 2, 1));

        assertEquals(QueueError.QUEUE_ALREADY_EXISTS, thrown.getError());
        assertEquals("duel", thrown.getContext());
    }

    @Test
    void addToQueueThrowsWhenQueueDoesNotExist() {
        QueueService service = newService();

        QueueException thrown = assertThrows(QueueException.class, () ->
                service.addToQueue("missing", UUID.randomUUID(), Map.of(UUID.randomUUID(), 1200))
        );

        assertEquals(QueueError.QUEUE_NOT_FOUND, thrown.getError());
        assertEquals("missing", thrown.getContext());
    }

    @Test
    void addToQueueAddsEntryToExistingQueue() throws QueueException {
        QueueService service = newService();
        Queue queue = new Queue("duel", 1, 1);
        getQueuesReflection(service).put("duel", queue);
        UUID entryId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();

        service.addToQueue("duel", entryId, Map.of(playerId, 1400));

        assertTrue(queue.containsPlayer(playerId));
    }

    @Test
    void matchmakeThrowsWhenQueueMissing() {
        QueueService service = newService();

        QueueException thrown = assertThrows(QueueException.class, () -> service.matchmake("missing"));

        assertEquals(QueueError.QUEUE_NOT_FOUND, thrown.getError());
        assertEquals("missing", thrown.getContext());
    }

    @Test
    void matchmakeReturnsMatchForExistingQueue() throws QueueException {
        QueueService service = newService();
        Queue queue = new Queue("duel", 1, 1);
        UUID entryId = UUID.randomUUID();
        queue.addTeam(entryId, Map.of(UUID.randomUUID(), 1200));
        getQueuesReflection(service).put("duel", queue);

        Match match = service.matchmake("duel");

        assertNotNull(match);
        assertEquals("duel", match.gamemode());
        assertEquals(1, match.teams().size());
        assertEquals(entryId, match.teams().getFirst().partyId());
    }

    @Test
    void removeEntryThrowsWhenQueueMissing() {
        QueueService service = newService();

        QueueException thrown = assertThrows(QueueException.class, () -> service.removeEntry(UUID.randomUUID()));

        assertEquals(QueueError.NOT_IN_QUEUE, thrown.getError());
    }

    @Test
    void removeEntryRemovesFromQueue() throws QueueException {
        QueueService service = newService();
        Queue queue = new Queue("duel", 1, 1);
        UUID entryId = UUID.randomUUID();
        queue.addTeam(entryId, Map.of(UUID.randomUUID(), 1200));
        getQueuesReflection(service).put("duel", queue);
        getTeamToQueueReflection(service).put(entryId, "duel");

        QueueEntry removed = service.removeEntry(entryId);

        assertNotNull(removed);
        assertEquals(entryId, removed.partyId());
        
        QueueException thrown = assertThrows(QueueException.class, () -> service.removeEntry(entryId));
        assertEquals(QueueError.NOT_IN_QUEUE, thrown.getError());
    }

    @Test
    void getQueuesReturnsImmutableCollection() {
        QueueService service = newService();
        getQueuesReflection(service).put("duel", new Queue("duel", 1, 1));

        var allQueues = service.getQueues();

        assertEquals(1, allQueues.size());
        assertThrows(UnsupportedOperationException.class, allQueues::clear);
    }

    @Test
    void resetClearsAllQueues() throws QueueException {
        QueueService service = newService();
        Queue duel = new Queue("duel", 1, 1);
        Queue squad = new Queue("squad", 1, 1);
        UUID duelPlayer = UUID.randomUUID();
        UUID squadPlayer = UUID.randomUUID();
        duel.addTeam(UUID.randomUUID(), Map.of(duelPlayer, 1200));
        squad.addTeam(UUID.randomUUID(), Map.of(squadPlayer, 1300));
        getQueuesReflection(service).put("duel", duel);
        getQueuesReflection(service).put("squad", squad);

        service.reset();

        assertTrue(duel.getEntries().isEmpty());
        assertTrue(squad.getEntries().isEmpty());
    }

    private static @NonNull QueueService newService() {
        QueueService service = new QueueService(new SimpleMeterRegistry());
        service.matchProducer = new NoopMatchProducer();
        return service;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Queue> getQueuesReflection(QueueService service) {
        try {
            Field field = QueueService.class.getDeclaredField("queues");
            field.setAccessible(true);
            return (Map<String, Queue>) field.get(service);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, String> getTeamToQueueReflection(QueueService service) {
        try {
            Field field = QueueService.class.getDeclaredField("teamToQueue");
            field.setAccessible(true);
            return (Map<UUID, String>) field.get(service);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }
}
