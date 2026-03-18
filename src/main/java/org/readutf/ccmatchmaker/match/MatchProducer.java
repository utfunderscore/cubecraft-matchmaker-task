package org.readutf.ccmatchmaker.match;

import org.jspecify.annotations.Nullable;
import org.readutf.ccmatchmaker.queue.Gamemode;

import java.util.List;
import java.util.UUID;

public interface MatchProducer {

    @Nullable Match findMatch(Gamemode gamemode, List<UUID> players);

}
