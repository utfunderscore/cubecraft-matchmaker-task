package org.readutf.ccmatchmaker.queue;

import org.jspecify.annotations.NonNull;

public class QueueException extends Exception {

    private final QueueError error;
    private final String context;

    public QueueException(QueueError error, String context) {
        super(buildMessage(error, context));
        this.error = error;
        this.context = context;
    }

    public QueueError getError() {
        return error;
    }

    public String getContext() {
        return context;
    }

    private static String buildMessage(@NonNull QueueError error, String context) {
        return switch (error) {
            case QUEUE_ALREADY_EXISTS -> "Queue '%s' already exists".formatted(context);
            case QUEUE_NOT_FOUND -> "Queue '%s' not found".formatted(context);
            case PLAYER_ALREADY_IN_QUEUE -> "Player '%s' is already in the queue".formatted(context);
            case NO_VALID_TEAM_FOUND -> "No valid team found for queue '%s'".formatted(context);
            case NOT_IN_QUEUE -> String.format("Player '%s' is not in a queue", context);
            case INVALID_TEAM_SIZE -> "Too many players in the party for this queue";
        };
    }
}
