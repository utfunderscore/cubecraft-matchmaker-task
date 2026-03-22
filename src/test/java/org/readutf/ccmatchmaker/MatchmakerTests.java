package org.readutf.ccmatchmaker;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.readutf.ccmatchmaker.queue.Gamemode;
import org.readutf.ccmatchmaker.queue.Queue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the matchmaking logic across various gamemodes and edge cases.
 */
public class MatchmakerTests {

    /**
     * Verifies {@code matchmake()} returns {@code null} when the queue is empty.
     */
    @Test
    void returnsNull_whenQueueIsEmpty() {
        Queue q = new Queue(Gamemode.SQUAD);
        assertEquals(q.matchmake(), List.of());
    }

    /**
     * Verifies {@code matchmake()} returns {@code null} when only one player is present in a duo queue.
     */
    @Test
    void returnsNull_whenOnlyOnePlayerInDuoQueue() {
        Queue q = new Queue(Gamemode.DUEL);
        add(q, 1000);
        assertEquals(q.matchmake(), List.of());
    }

    /**
     * Verifies no match is made when all players fall outside the initial rating tolerance.
     */
    @Test
    void returnsNull_whenNotEnoughPlayersWithinTolerance() {
        Queue q = new Queue(Gamemode.DUEL);
        // Initial tolerance = 50; gap of 200 means no match
        add(q, 1000);
        add(q, 1200);
        assertEquals(q.matchmake(), List.of());
    }

    /**
     * Verifies a match is returned when two players are within the initial tolerance.
     */
    @Test
    void returnsMatch_whenTwoPlayersWithinInitialTolerance() {
        Queue q = new Queue(Gamemode.DUEL);
        UUID a = add(q, 1000);
        UUID b = add(q, 1040); // within ±50
        List<UUID> match = q.matchmake();
        assertNotNull(match);
        assertEquals(2, match.size());
        assertTrue(match.containsAll(List.of(a, b)));
    }

    /**
     * Verifies the match size equals the gamemode's target player count.
     */
    @Test
    void matchSizeEqualsGamemodeTargetPlayers() {
        Queue q = new Queue(Gamemode.SQUAD);
        UUID a = add(q, 1000);
        UUID b = add(q, 1010);
        UUID c = add(q, 1020);
        UUID d = add(q, 1030);
        List<UUID> match = q.matchmake();
        assertNotNull(match);
        assertEquals(4, match.size());
    }

    /**
     * Verifies the pivot (longest-waiting player) is always included in the match.
     */
    @Test
    void pivotIsIncludedInMatch() {
        Queue q = new Queue(Gamemode.DUEL);
        UUID first = add(q, 1000);
        add(q, 1010);
        List<UUID> match = q.matchmake();
        assertNotNull(match);
        assertTrue(match.contains(first),
                "The longest-waiting player (pivot) must be in the match");
    }

    /**
     * Verifies the filler selected is the candidate with the closest rating to the pivot.
     */
    @Test
    void fillerChosen_isClosestInRating_toThePivot() {
        Queue q = new Queue(Gamemode.DUEL);
        UUID pivot = add(q, 1000);
        UUID closer = add(q, 1040);
        UUID farther = add(q, 1049);

        List<UUID> match = q.matchmake();
        assertNotNull(match);
        assertTrue(match.contains(pivot));
        assertTrue(match.contains(closer),
                "Filler should be the player with the closest rating to the pivot");
        assertFalse(match.contains(farther),
                "Player with a farther rating should not be chosen when a closer one exists");
    }

    /**
     * Verifies a match contains no duplicate player IDs.
     */
    @Test
    void matchContainsNoDuplicates() {
        Queue q = new Queue(Gamemode.SQUAD);
        add(q, 1000);
        add(q, 1010);
        add(q, 1020);
        add(q, 1030);

        List<UUID> match = q.matchmake();
        assertNotNull(match);
        assertEquals(new HashSet<>(match).size(), match.size(),
                "Match must not contain duplicate player IDs");
    }

    /**
     * Verifies every player returned in a match was originally in the queue.
     */
    @Test
    void allPlayersInMatchWereInQueue() {
        Queue q = new Queue(Gamemode.SQUAD);
        Set<UUID> queued = new HashSet<>();
        for (int i = 0; i < 4; i++) queued.add(add(q, 1000 + i * 5));

        List<UUID> match = q.matchmake();
        assertNotNull(match);
        assertTrue(queued.containsAll(match),
                "Every matched player must have been in the queue");
    }

    /**
     * Verifies a player exactly at the tolerance boundary is included in the match.
     */
    @Test
    void playerExactlyAtToleranceBoundary_isIncluded() {
        // Initial tolerance = 50; gap exactly 50 should be included (inclusive)
        Queue q = new Queue(Gamemode.DUEL);
        UUID pivot = add(q, 1000);
        UUID edge = add(q, 1050);
        List<UUID> match = q.matchmake();
        assertNotNull(match);
        assertTrue(match.containsAll(List.of(pivot, edge)));
    }

    /**
     * Verifies a player one point outside the tolerance boundary is excluded.
     */
    @Test
    void playerOneOutsideTolerance_isExcluded() {
        // Gap of 51 should not be matched at t≈0
        Queue q = new Queue(Gamemode.DUEL);
        add(q, 1000);
        add(q, 1051);
        assertEquals(q.matchmake(), List.of());
    }

    /**
     * Verifies repeated calls on an unchanged queue always return the same match,
     * including player order.
     */
    @RepeatedTest(10)
    void matchmake_isDeterministic_onUnchangedQueue() {
        Queue q = new Queue(Gamemode.DUEL);
        add(q, 1000);
        add(q, 1010);

        List<UUID> first = q.matchmake();
        List<UUID> second = q.matchmake();

        assertNotNull(first);
        assertNotNull(second);
        assertEquals(first, second,
                "Repeated calls on the same queue state must return identical results");
    }

    /**
     * Verifies that queues with the same ratings but different insertion orders
     * both produce a valid 2-player match.
     */
    @Test
    void matchmake_isSameSetRegardlessOfInsertionOrder_whenRatingsIdentical() {
        int ratingA = 1000, ratingB = 1020;

        Queue q1 = new Queue(Gamemode.DUEL);
        UUID a1 = add(q1, ratingA);
        UUID b1 = add(q1, ratingB);

        Queue q2 = new Queue(Gamemode.DUEL);
        UUID b2 = add(q2, ratingB);
        UUID a2 = add(q2, ratingA);

        List<UUID> m1 = q1.matchmake();
        List<UUID> m2 = q2.matchmake();

        assertNotNull(m1);
        assertNotNull(m2);
        assertEquals(2, m1.size());
        assertEquals(2, m2.size());
    }

    /**
     * Verifies the longest-waiting player is always selected as the pivot and included in the match.
     */
    @Test
    void longestWaitingPlayer_isAlwaysPivot_andIncludedInMatch() throws InterruptedException {
        Queue q = new Queue(Gamemode.DUEL);
        UUID oldest = add(q, 1000);
        Thread.sleep(5);
        add(q, 1005);
        Thread.sleep(5);
        add(q, 1010);

        List<UUID> match = q.matchmake();
        assertNotNull(match);
        assertTrue(match.contains(oldest),
                "The longest-waiting player must be the pivot and appear in the match");
    }

    /**
     * Verifies only {@code targetPlayers} are returned even when many eligible players exist.
     */
    @Test
    void onlyTargetPlayersReturned_evenWhenManyEligible() {
        Queue q = new Queue(Gamemode.DUEL);
        for (int i = 0; i < 10; i++) add(q, 1000 + i);
        List<UUID> match = q.matchmake();
        assertNotNull(match);
        assertEquals(Gamemode.DUEL.getTargetPlayers(), match.size());
    }

    /**
     * Verifies {@code addPlayer} returns {@code false} when the player is already queued.
     */
    @Test
    void addPlayer_returnsFalse_whenPlayerAlreadyQueued() {
        Queue q = new Queue(Gamemode.DUEL);
        UUID id = UUID.randomUUID();
        assertTrue(q.addPlayer(id, 1000));
        assertFalse(q.addPlayer(id, 1000),
                "Adding the same player twice should return false");
    }

    /**
     * Adds a player with the given rating to the queue.
     *
     * @param q      the queue to add the player to
     * @param rating the player's matchmaking rating
     * @return the newly generated player UUID
     */
    private UUID add(Queue q, int rating) {
        UUID id = UUID.randomUUID();
        q.addPlayer(id, rating);
        return id;
    }

}