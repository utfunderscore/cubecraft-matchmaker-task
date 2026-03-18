package org.readutf.ccmatchmaker.match;

import jakarta.enterprise.context.ApplicationScoped;
import org.jspecify.annotations.Nullable;
import org.readutf.ccmatchmaker.queue.Gamemode;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class NoopMatchProducer implements MatchProducer{
    @Override
    public Match findMatch(Gamemode gamemode, List<UUID> players) {
        return new Match(UUID.randomUUID(), gamemode, players, System.currentTimeMillis());
    }
}
