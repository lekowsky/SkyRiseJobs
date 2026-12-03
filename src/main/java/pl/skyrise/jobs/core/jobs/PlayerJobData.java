package pl.skyrise.jobs.core.jobs;

public final class PlayerJobData {

    private int level;
    private int xp;
    private int completedJobs;

    public PlayerJobData(int level, int xp, int completedJobs) {
        this.level = Math.max(1, level);
        this.xp = Math.max(0, xp);
        this.completedJobs = Math.max(0, completedJobs);
    }

    public int level() {
        return level;
    }

    public void setLevel(int level) {
        this.level = Math.max(1, level);
    }

    public int xp() {
        return xp;
    }

    public void addXp(int xp) {
        this.xp = Math.max(0, this.xp + xp);
    }

    public int completedJobs() {
        return completedJobs;
    }

    public void incrementCompletedJobs() {
        this.completedJobs++;
    }
}
