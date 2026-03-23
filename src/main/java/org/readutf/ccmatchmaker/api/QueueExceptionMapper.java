package org.readutf.ccmatchmaker.api;

import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import org.jspecify.annotations.NonNull;
import org.readutf.ccmatchmaker.queue.QueueError;
import org.readutf.ccmatchmaker.queue.QueueException;

@Provider
public class QueueExceptionMapper implements ExceptionMapper<QueueException> {

    @Override
    public Response toResponse(@NonNull QueueException exception) {
        return switch (exception.getError()) {
            case QUEUE_ALREADY_EXISTS, PLAYER_ALREADY_IN_QUEUE -> Response.status(Response.Status.CONFLICT)
                    .entity(exception.getMessage())
                    .build();
            case QUEUE_NOT_FOUND -> Response.status(Response.Status.NOT_FOUND)
                    .entity(exception.getMessage())
                    .build();
            case NO_VALID_TEAM_FOUND -> Response.status(Response.Status.NO_CONTENT)
                    .build();
            case NOT_IN_QUEUE -> Response.status(Response.Status.NOT_FOUND).build();
            case INVALID_TEAM_SIZE -> Response.status(Response.Status.BAD_REQUEST).build();
        };
    }
}
