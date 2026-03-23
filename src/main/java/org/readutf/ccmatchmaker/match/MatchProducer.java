package org.readutf.ccmatchmaker.match;

import org.jspecify.annotations.Nullable;
import org.readutf.ccmatchmaker.queue.QueueEntry;

import java.util.List;
import java.util.UUID;

public interface MatchProducer {

    @Nullable
    Match findMatch(String queueName, List<QueueEntry> teams);

}
