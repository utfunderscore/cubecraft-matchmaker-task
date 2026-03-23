package org.readutf.ccmatchmaker.queue;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QueueIntegrationTest {

    @Test
    void addAndContainsPlayer() throws QueueException {
        Queue queue = new Queue("duel", 1, 1);
        UUID entryId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();

        queue.addTeam(entryId, Map.of(playerId, 1200));

        assertTrue(queue.containsPlayer(playerId));
        assertEquals(1, queue.getEntries().size());
    }

    @Test
    void rejectDuplicateEntries() throws QueueException {
        Queue queue = new Queue("duel", 1, 1);
        UUID playerId = UUID.randomUUID();

        queue.addTeam(UUID.randomUUID(), Map.of(playerId, 1200));

        QueueException thrown = assertThrows(QueueException.class, () ->
                queue.addTeam(UUID.randomUUID(), Map.of(playerId, 1300))
        );

        assertEquals(QueueError.PLAYER_ALREADY_IN_QUEUE, thrown.getError());
        assertEquals(playerId.toString(), thrown.getContext());
    }

    @Test
    void removeTeamReturnsValid() throws QueueException {
        Queue queue = new Queue("duel", 1, 1);
        UUID entryId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        queue.addTeam(entryId, Map.of(playerId, 1200));

        QueueEntry removed = queue.removeTeam(entryId);

        assertNotNull(removed);
        assertEquals(entryId, removed.partyId());
        assertNull(queue.removeTeam(entryId));
    }

    @Test
    void soloQueueSinglePlayer() throws QueueException {
        Queue queue = new Queue("solo", 1, 1);
        UUID entryId = UUID.randomUUID();
        queue.addTeam(entryId, Map.of(UUID.randomUUID(), 1400));

        var teams = queue.matchmake();

        assertEquals(1, teams.size());
        assertEquals(entryId, teams.getFirst().partyId());
    }

    @Test
    void errorOnNoEntries() {
        Queue queue = new Queue("solo", 1, 1);

        QueueException thrown = assertThrows(QueueException.class, queue::matchmake);

        assertEquals(QueueError.NO_VALID_TEAM_FOUND, thrown.getError());
        assertEquals("solo", thrown.getContext());
    }

    @Test
    void notEnoughPlayersAvailable() throws QueueException {
        Queue queue = new Queue("duel", 1, 2);
        queue.addTeam(UUID.randomUUID(), Map.of(UUID.randomUUID(), 1200));

        QueueException thrown = assertThrows(QueueException.class, queue::matchmake);
        assertEquals(QueueError.NO_VALID_TEAM_FOUND, thrown.getError());
        assertEquals("duel", thrown.getContext());
    }

    @Test
    void correctEntryChosen() throws QueueException {
        Queue queue = new Queue("duel", 1, 2);

        UUID pivotEntryId = UUID.randomUUID();
        UUID closeEntryId = UUID.randomUUID();
        UUID farEntryId = UUID.randomUUID();

        queue.addTeam(pivotEntryId, Map.of(UUID.randomUUID(), 1200));
        queue.addTeam(closeEntryId, Map.of(UUID.randomUUID(), 1240));
        queue.addTeam(farEntryId, Map.of(UUID.randomUUID(), 1400));

        var teams = queue.matchmake();

        assertEquals(2, teams.size());
        Set<UUID> selectedIds = teams.stream().map(QueueEntry::partyId).collect(Collectors.toSet());
        assertEquals(Set.of(pivotEntryId, closeEntryId), selectedIds);
    }

    @Test
    void clearRemovesAllEntries() throws QueueException {
        Queue queue = new Queue("duel", 1, 1);
        UUID playerId = UUID.randomUUID();
        queue.addTeam(UUID.randomUUID(), Map.of(playerId, 1200));

        queue.clear();

        assertTrue(queue.getEntries().isEmpty());
        assertFalse(queue.containsPlayer(playerId));
    }
}
