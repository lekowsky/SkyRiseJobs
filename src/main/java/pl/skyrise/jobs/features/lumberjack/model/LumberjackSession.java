package pl.skyrise.jobs.features.lumberjack.model;

import java.util.UUID;

/**
 * Sesja pracy drwala: własny zarobek i własny postęp (każdy gracz liczy się osobno).
 */
public final class LumberjackSession {

    private final UUID playerId;
    private double pendingEarnings;
    private int stagesDone;

    public LumberjackSession(UUID playerId) {
        this.playerId = playerId;
    }

    public UUID playerId() { return playerId; }

    public double pendingEarnings() { return pendingEarnings; }
    public int stagesDone() { return stagesDone; }

    public void addEarnings(double amount) { pendingEarnings += Math.max(0.0D, amount); }
    public void addStage() { stagesDone++; }
}
