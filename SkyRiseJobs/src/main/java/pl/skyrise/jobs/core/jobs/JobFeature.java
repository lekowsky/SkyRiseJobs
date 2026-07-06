package pl.skyrise.jobs.core.jobs;

public interface JobFeature {

    /**
     * Stabilne ID pracy. Używane jako nazwa folderu:
     * plugins/SkyRiseJobs/config/<id>/
     */
    String id();

    String displayName();

    default boolean enabledByDefault() {
        return true;
    }

    default void onLoad(JobContext context) {
    }

    default void onEnable(JobContext context) {
    }

    default void onReload(JobContext context) {
    }

    default void onDisable(JobContext context) {
    }
}
