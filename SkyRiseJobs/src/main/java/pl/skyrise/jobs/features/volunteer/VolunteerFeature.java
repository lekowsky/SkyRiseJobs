package pl.skyrise.jobs.features.volunteer;

import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import pl.skyrise.jobs.SkyRiseJobsPlugin;
import pl.skyrise.jobs.core.jobs.JobContext;
import pl.skyrise.jobs.core.jobs.JobFeature;
import pl.skyrise.jobs.features.volunteer.commands.VolunteerCommand;
import pl.skyrise.jobs.features.volunteer.listeners.VolunteerListener;
import pl.skyrise.jobs.features.volunteer.listeners.VolunteerNPCListener;
import pl.skyrise.jobs.features.volunteer.managers.VolunteerConfig;
import pl.skyrise.jobs.features.volunteer.managers.VolunteerData;
import pl.skyrise.jobs.features.volunteer.managers.VolunteerGuiManager;
import pl.skyrise.jobs.features.volunteer.managers.VolunteerManager;
import pl.skyrise.jobs.features.volunteer.managers.VolunteerNPCManager;

public final class VolunteerFeature implements JobFeature {

    public static final String ID = "volunteer";

    private SkyRiseJobsPlugin plugin;
    private FileConfiguration config;
    private VolunteerConfig configManager;
    private VolunteerData data;
    private VolunteerManager manager;
    private VolunteerGuiManager gui;
    private VolunteerNPCManager npcManager;

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "Wolontariusz";
    }

    @Override
    public void onEnable(JobContext context) {
        this.plugin = context.plugin();
        this.config = context.config();
        this.configManager = new VolunteerConfig(this);
        this.data = new VolunteerData(this);
        this.data.load();
        this.manager = new VolunteerManager(this);
        this.gui = new VolunteerGuiManager(this);
        if (plugin.getServer().getPluginManager().getPlugin("FancyNpcs") != null) {
            this.npcManager = new VolunteerNPCManager(this);
        }

        registerCommand();
        plugin.jobs().registerListener(id(), new VolunteerListener(this));
        if (npcManager != null) {
            plugin.jobs().registerListener(id(), new VolunteerNPCListener(this));
            plugin.getServer().getScheduler().runTask(plugin, npcManager::createNpc);
        }
        manager.start();
        plugin.messages().consoleSuccess("Włączono pracę: " + displayName());
    }

    @Override
    public void onReload(JobContext context) {
        this.config = context.config();
    }

    @Override
    public void onDisable(JobContext context) {
        if (manager != null) manager.stop();
        if (npcManager != null) npcManager.removeNpc();
        if (data != null) data.save();
    }

    private void registerCommand() {
        var command = plugin.getCommand("volunteer");
        if (command == null) return;
        VolunteerCommand executor = new VolunteerCommand(this);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }

    public SkyRiseJobsPlugin plugin() {
        return plugin;
    }

    public FileConfiguration config() {
        return config;
    }

    public void saveConfig() {
        plugin.configs().saveJobConfig(id());
    }

    public VolunteerConfig configManager() {
        return configManager;
    }

    public VolunteerData data() {
        return data;
    }

    public VolunteerManager manager() {
        return manager;
    }

    public VolunteerGuiManager gui() {
        return gui;
    }

    public VolunteerNPCManager npcManager() {
        return npcManager;
    }

    public void send(CommandSender sender, String message) {
        plugin.messages().send(sender, message);
    }

    public void sendSuccess(CommandSender sender, String message) {
        plugin.messages().sendSuccess(sender, message);
    }

    public void sendWarning(CommandSender sender, String message) {
        plugin.messages().sendWarning(sender, message);
    }
}
