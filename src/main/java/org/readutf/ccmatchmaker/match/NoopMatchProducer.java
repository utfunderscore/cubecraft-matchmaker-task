package org.readutf.ccmatchmaker.match;

import jakarta.enterprise.context.ApplicationScoped;
import org.jspecify.annotations.Nullable;
import org.readutf.ccmatchmaker.queue.Gamemode;
import org.readutf.ccmatchmaker.queue.QueueEntry;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class NoopMatchProducer implements MatchProducer{
    @Override
    public Match findMatch(String queueName, List<QueueEntry> teams) {
        return new Match(UUID.randomUUID(), queueName, teams, System.currentTimeMillis());
    }
}
