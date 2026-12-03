package pl.skyrise.jobs.core.jobs;

import org.bukkit.event.Listener;

import java.util.ArrayList;
import java.util.List;

public final class RegisteredJob {

    private final JobFeature feature;
    private JobContext context;
    private final List<Listener> listeners = new ArrayList<>();
    private boolean enabled;

    public RegisteredJob(JobFeature feature, JobContext context) {
        this.feature = feature;
        this.context = context;
    }

    public JobFeature feature() {
        return feature;
    }

    public JobContext context() {
        return context;
    }

    public void setContext(JobContext context) {
        this.context = context;
    }

    public List<Listener> listeners() {
        return listeners;
    }

    public boolean enabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
}
