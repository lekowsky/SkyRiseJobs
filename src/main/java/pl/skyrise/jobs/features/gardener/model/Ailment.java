package pl.skyrise.jobs.features.gardener.model;

import java.util.concurrent.ThreadLocalRandom;

public enum Ailment {
    DRYING("Roślina usycha. Użyj konewki.", "watering-can"),
    VITAMINS("Roślinie brakuje witamin. Użyj odżywki.", "fertilizer"),
    LIGHT("Roślinie brakuje światła. Użyj lampki.", "portable-lamp"),
    INFESTED("Roślina jest zarażona. Użyj psikacza.", "sprayer");

    private final String message;
    private final String toolId;

    Ailment(String message, String toolId) {
        this.message = message;
        this.toolId = toolId;
    }

    public String message() { return message; }
    public String toolId() { return toolId; }

    public static Ailment random() {
        Ailment[] values = values();
        return values[ThreadLocalRandom.current().nextInt(values.length)];
    }
}
