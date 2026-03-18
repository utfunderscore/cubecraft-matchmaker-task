package org.readutf.ccmatchmaker.api;

import io.micrometer.core.instrument.MeterRegistry;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.readutf.ccmatchmaker.api.requests.JoinQueueRequest;
import org.readutf.ccmatchmaker.match.Match;
import org.readutf.ccmatchmaker.queue.Gamemode;
import org.readutf.ccmatchmaker.queue.Queue;
import org.readutf.ccmatchmaker.queue.QueueEntry;
import org.readutf.ccmatchmaker.queue.QueueService;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Path("/")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class QueueResource {

    @Inject
    QueueService queueService;

    @Inject
    MeterRegistry meterRegistry;

    /**
     * Adds a player to the matchmaking queue.
     *
     * @param request body containing playerId, mode (duel|squad), and rating
     * @return 201 Created with the queued entry, or 409 Conflict if already queued
     */
    @POST
    @Path("/queue")
    public Response joinQueue(@Valid JoinQueueRequest request) {
        UUID playerId;
        try {
            playerId = UUID.fromString(request.playerId());
        } catch (Exception e) {
            meterRegistry.counter(
                    "request.validation.failed",
                    "endpoint", "/queue",
                    "reason", "invalid_uuid"
            ).increment();
            return Response.status(400).build();
        }
        if (!queueService.addToQueue(request.mode(), playerId, request.rating())) {
            return Response.status(409).build();
        }
        return Response.ok().build();
    }

    /**
     * Removes a player from the matchmaking queue.
     * Idempotent — always returns 204 even if the player was not queued.
     *
     * @param playerIdParam the ID of the player to remove
     * @return 204 No Content
     */
    @DELETE
    @Path("/queue/{playerId}")
    public Response leaveQueue(@PathParam("playerId") String playerIdParam) {
        UUID playerId;
        try {
            playerId = UUID.fromString(playerIdParam);
        } catch (Exception e) {
            meterRegistry.counter(
                    "request.validation.failed",
                    "endpoint", "/queue/{playerId}",
                    "reason", "invalid_uuid"
            ).increment();
            return Response.status(400).build();
        }

        queueService.removePlayer(playerId);

        return Response.noContent().build();
    }

    /**
     * Returns all players currently in the queue.
     *
     * @param mode optional filter — {@code duel} or {@code squad}; omit for all
     * @return 200 OK with a list of queued players (may be empty)
     */
    @GET
    @Path("/queue")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getQueue(@QueryParam("mode") String mode) {
        if (mode == null) {
            List<String> players = new ArrayList<>();
            for (Queue queue : queueService.getQueues()) {
                for (QueueEntry entry : queue.getEntries()) {
                    players.add(entry.playerId().toString());
                }
            }
            return Response.ok(players).build();
        } else {
            Gamemode gamemode;
            try {
                gamemode = Gamemode.valueOf(mode.trim().toUpperCase());
            } catch (Exception e) {
                meterRegistry.counter(
                        "request.validation.failed",
                        "endpoint", "/queue",
                        "reason", "invalid_mode"
                ).increment();
                return Response.status(400).build();
            }
            Queue queue = queueService.getQueue(gamemode);
            List<String> players = new ArrayList<>();
            for (QueueEntry queueEntry : queue.getEntries()) {
                String string = queueEntry.playerId().toString();
                players.add(string);
            }
            return Response.ok(players).build();

        }
    }

    /**
     * Attempts to form exactly one match for the given mode.
     * Uses a rating-balanced selection strategy.
     *
     * @param mode required — {@code duel} (2 players) or {@code squad} (4 players)
     * @return 200 OK with the formed {@link com.matchmaking.model.Match},
     * or 204 No Content if there are not enough queued players
     */
    @POST
    @Path("/matchmake")
    public Response matchmake(@QueryParam("mode") String mode) {
        Gamemode gamemode;
        try {
            gamemode = Gamemode.valueOf(mode);
        } catch (IllegalArgumentException e) {
            return Response.status(400).entity("Invalid mode").build();
        }

        Match match = queueService.matchmake(gamemode);
        return Response.accepted(match).build();
    }
}
