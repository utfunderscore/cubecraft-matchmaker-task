package org.readutf.ccmatchmaker.api;

import jakarta.ws.rs.core.MediaType;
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
        Response.ResponseBuilder builder =  switch (exception.getError()) {
            case QUEUE_ALREADY_EXISTS, PLAYER_ALREADY_IN_QUEUE -> Response.status(Response.Status.CONFLICT);
            case QUEUE_NOT_FOUND, NOT_IN_QUEUE -> Response.status(Response.Status.NOT_FOUND);
            case NO_VALID_TEAM_FOUND -> Response.status(Response.Status.NO_CONTENT);
            case INVALID_TEAM_SIZE -> Response.status(Response.Status.BAD_REQUEST);
        };
        return builder.entity(exception.getError().name()).type(MediaType.TEXT_PLAIN).build();
    }
}
