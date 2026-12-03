package pl.skyrise.jobs.features.miner.model;

import java.util.UUID;

/**
 * Sesja pracy górnika: wypożyczony kilof, zarobek do odbioru i licznik wykopanych bloków.
 * Urobek nie jest gromadzony - każdy blok od razu dopisuje zarobek, a wypłata jest u szefa.
 */
public final class MinerSession {

    private final UUID playerId;
    private String toolId;
    private double pendingEarnings;
    private int blocksMined;

    public MinerSession(UUID playerId, String toolId) {
        this.playerId = playerId;
        this.toolId = toolId;
    }

    public UUID playerId() { return playerId; }
    public String toolId() { return toolId; }
    public int blocksMined() { return blocksMined; }
    public double pendingEarnings() { return pendingEarnings; }

    /** Ustawia aktualny kilof (np. po wypożyczeniu w trakcie pracy). */
    public void setToolId(String toolId) { this.toolId = toolId; }

    public void addBlock() { blocksMined++; }
    public void addEarnings(double amount) { pendingEarnings += Math.max(0.0D, amount); }
}
