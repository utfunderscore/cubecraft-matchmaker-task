package org.readutf.ccmatchmaker.queue;

public enum Gamemode {

    DUEL("Duels", 2),
    SQUAD("Squads", 4);

    private final String displayName;
    private final int targetPlayers;

    Gamemode(String displayName, int targetPlayers) {
        this.displayName = displayName;
        this.targetPlayers = targetPlayers;
    }

    public int getTargetPlayers() {
        return targetPlayers;
    }
}
