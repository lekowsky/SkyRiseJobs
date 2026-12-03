package pl.skyrise.jobs.features.volunteer;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.configuration.file.FileConfiguration;
import pl.skyrise.jobs.SkyRiseJobsPlugin;
import pl.skyrise.jobs.core.jobs.JobContext;
import pl.skyrise.jobs.core.jobs.JobFeature;
import pl.skyrise.jobs.core.jobs.JobStopHandler;
import pl.skyrise.jobs.features.volunteer.commands.VolunteerCommand;
import pl.skyrise.jobs.features.volunteer.listeners.VolunteerListener;
import pl.skyrise.jobs.features.volunteer.listeners.VolunteerNPCListener;
import pl.skyrise.jobs.features.volunteer.managers.VolunteerConfig;
import pl.skyrise.jobs.features.volunteer.managers.VolunteerData;
import pl.skyrise.jobs.features.volunteer.managers.VolunteerGuiManager;
import pl.skyrise.jobs.features.volunteer.managers.VolunteerManager;
import pl.skyrise.jobs.features.volunteer.managers.VolunteerNPCManager;

public final class VolunteerFeature implements JobFeature, JobStopHandler {

    public static final String ID = "volunteer";

    private boolean commandsRegistered;

    private SkyRiseJobsPlugin plugin;
    private FileConfiguration config;
    private pl.skyrise.jobs.core.messages.JobMessages texts;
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
        this.texts = new pl.skyrise.jobs.core.messages.JobMessages(plugin, this::config, java.util.Map.of());
        if (plugin.getServer().getPluginManager().getPlugin("FancyNpcs") != null) {
            this.npcManager = new VolunteerNPCManager(this);
        }

        registerCommand();
        plugin.jobs().registerListener(id(), new VolunteerListener(this));
        if (npcManager != null) {
            plugin.jobs().registerListener(id(), new VolunteerNPCListener(this));
            plugin.npcSpawns().schedule(id(), npcManager::createNpc);
        }
        manager.start();
        plugin.messages().consoleSuccess("Włączono pracę: " + displayName());
    }

    /** /zakonczprace - przerwanie spaceru bez wypłaty (to samo co /wolontariusz anuluj). */
    @Override
    public boolean cancelFromCommand(Player player) {
        if (manager == null || manager.session(player).isEmpty()) return false;
        manager.abandon(player, true);
        return true;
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
        // Komendy podpinamy TYLKO raz, podczas startu serwera.
        // Ponowne wywołanie (np. /srjobs enable <praca>) grozi
        // ConcurrentModificationException przy async budowaniu drzewa komend w Paper.
        if (commandsRegistered) return;
        commandsRegistered = true;

        var command = plugin.getCommand("wolontariusz");
        if (command == null) return;
        VolunteerCommand executor = new VolunteerCommand(this);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
        // Przyciski w dialogach tej pracy trafiają tutaj (bez wywoływania komend).
        plugin.dialogActions().register(id(), executor::execute);
        plugin.dialogActions().register("wolontariusz", executor::execute);
    }

    public SkyRiseJobsPlugin plugin() {
        return plugin;
    }

    public pl.skyrise.jobs.core.messages.JobMessages texts() { return texts; }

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
