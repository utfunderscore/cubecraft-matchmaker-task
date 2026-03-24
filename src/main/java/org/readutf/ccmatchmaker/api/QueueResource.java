package org.readutf.ccmatchmaker.api;

import io.micrometer.core.instrument.MeterRegistry;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.readutf.ccmatchmaker.api.requests.CreateQueueRequest;
import org.readutf.ccmatchmaker.api.requests.JoinQueueRequest;
import org.readutf.ccmatchmaker.queue.Queue;
import org.readutf.ccmatchmaker.queue.QueueException;
import org.readutf.ccmatchmaker.queue.QueueService;

import java.util.UUID;

@Path("/")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class QueueResource {

    @Inject
    QueueService queueService;

    @Inject
    MeterRegistry meterRegistry;

    @PUT
    public Response createQueue(@Valid CreateQueueRequest createQueueRequest) throws QueueException {
        Queue queue = queueService.createQueue(createQueueRequest.name(), createQueueRequest.numberOfTeams(), createQueueRequest.targetTeamSize());
        return Response.ok(queue).build();
    }

    /**
     * Adds a player to the matchmaking queue.
     *
     * @param request body containing playerId, mode (duel|squad), and rating
     * @return 201 Created with the queued entry, or 409 Conflict if already queued
     */
    @POST
    @Path("/queue")
    public Response joinQueue(@Valid JoinQueueRequest request) throws QueueException {
        UUID teamId = UUID.randomUUID();
        queueService.addToQueue(request.name(), teamId, request.players());
        return Response.ok(teamId).build();
    }

    /**
     * Removes a player from the matchmaking queue.
     * Idempotent — always returns 204 even if the player was not queued.
     *
     * @return 204 No Content
     */
    @DELETE
    @Path("/queue/{teamId}")
    public Response leaveQueue(@PathParam("teamId") String teamIdString) {
        try {
            UUID teamId = UUID.fromString(teamIdString);
            queueService.removeEntry(teamId);
            return Response.ok().build();
        } catch (QueueException e) {
            // Idempotent - return 200 even if not in queue
            return Response.ok().build();
        } catch (IllegalArgumentException e) {
            return Response.status(400).entity("Invalid UUID").build();
        }
    }

    /**
     * Returns all players currently in the queue.
     *
     * @param queueName optional filter — {@code duel} or {@code squad}; omit for all
     * @return 200 OK with a list of queued players (may be empty)
     */
    @GET
    @Path("/queue")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getQueue(@QueryParam("queue") String queueName) {
        if (queueName == null) {
            return Response.ok(queueService.getQueues()).build();
        } else {
            Queue queue = queueService.getQueue(queueName);
            if (queue == null) {
                return Response.status(Response.Status.NOT_FOUND).build();
            }
            return Response.ok(queue).build();
        }
    }

    /**
     * Attempts to form exactly one match for the given mode.
     * Uses a rating-balanced selection strategy.
     */
    @POST
    @Path("/matchmake/{queue}")
    public Response matchmake(@PathParam("queue") String queueName) throws QueueException {
        Queue queue = queueService.getQueue(queueName);
        if (queue == null) {
            return Response.status(Response.Status.NOT_FOUND).build();
        }
        return Response.ok(queueService.matchmake(queueName)).build();
    }
}
