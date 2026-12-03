package pl.skyrise.jobs.features.archeology;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.configuration.file.FileConfiguration;
import pl.skyrise.jobs.SkyRiseJobsPlugin;
import pl.skyrise.jobs.core.jobs.JobContext;
import pl.skyrise.jobs.core.jobs.JobFeature;
import pl.skyrise.jobs.core.jobs.JobStopHandler;
import pl.skyrise.jobs.core.messages.JobMessages;
import pl.skyrise.jobs.features.archeology.commands.ArcheologyCommand;
import pl.skyrise.jobs.features.archeology.listeners.ArcheologyListener;
import pl.skyrise.jobs.features.archeology.managers.ArcheologyConfig;
import pl.skyrise.jobs.features.archeology.managers.ArcheologyData;
import pl.skyrise.jobs.features.archeology.managers.ArcheologyGuiManager;
import pl.skyrise.jobs.features.archeology.managers.ArcheologyItemManager;
import pl.skyrise.jobs.features.archeology.managers.ArcheologyManager;
import pl.skyrise.jobs.features.archeology.managers.ArcheologyNPCManager;

public final class ArcheologyFeature implements JobFeature, JobStopHandler {

    public static final String ID = "archeology";

    private boolean commandsRegistered;

    private SkyRiseJobsPlugin plugin;
    private FileConfiguration config;
    private JobMessages texts;
    private ArcheologyConfig configManager;
    private ArcheologyData data;
    private ArcheologyManager manager;
    private ArcheologyItemManager items;
    private ArcheologyGuiManager gui;
    private ArcheologyNPCManager npcManager;

    @Override public String id() { return ID; }
    @Override public String displayName() { return "Archeolog"; }

    @Override
    public void onEnable(JobContext context) {
        this.plugin = context.plugin();
        this.config = context.config();
        this.texts = new JobMessages(plugin, this::config, java.util.Map.of());
        this.configManager = new ArcheologyConfig(this);
        this.data = new ArcheologyData(this);
        this.data.load();
        this.items = new ArcheologyItemManager(this);
        this.manager = new ArcheologyManager(this);
        this.manager.startTask();
        this.gui = new ArcheologyGuiManager(this);
        if (plugin.getServer().getPluginManager().getPlugin("FancyNpcs") != null) this.npcManager = new ArcheologyNPCManager(this);

        registerCommand();
        plugin.jobs().registerListener(id(), new ArcheologyListener(this));
        if (npcManager != null) plugin.npcSpawns().schedule(id(), npcManager::createNpc);

        plugin.messages().consoleSuccess("Włączono pracę: " + displayName());
    }

    /** /zakonczprace - przerwanie pracy bez wypłaty (to samo co /archeolog anuluj). */
    @Override
    public boolean cancelFromCommand(Player player) {
        if (manager == null || !manager.isWorking(player)) return false;
        manager.cancel(player);
        return true;
    }

    @Override public void onReload(JobContext context) {
        this.config = context.config();
        if (manager != null) manager.refreshRegionCache();
    }

    @Override
    public void onDisable(JobContext context) {
        if (manager != null) { manager.stopAll(); manager.stopTask(); }
        if (npcManager != null) npcManager.removeNpc();
        if (data != null) data.save();
    }

    private void registerCommand() {
        // Komendy podpinamy TYLKO raz, podczas startu serwera.
        // Ponowne wywołanie (np. /srjobs enable <praca>) grozi
        // ConcurrentModificationException przy async budowaniu drzewa komend w Paper.
        if (commandsRegistered) return;
        commandsRegistered = true;

        ArcheologyCommand executor = new ArcheologyCommand(this);
        var command = plugin.getCommand("archeolog");
        if (command != null) {
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        // Przyciski w dialogach tej pracy trafiają tutaj (bez wywoływania komend).
        plugin.dialogActions().register(id(), executor::execute);
        plugin.dialogActions().register("archeolog", executor::execute);
        }
    }

    public SkyRiseJobsPlugin plugin() { return plugin; }
    public FileConfiguration config() { return config; }
    public JobMessages texts() { return texts; }
    public void saveConfig() { plugin.configs().saveJobConfig(id()); }
    public ArcheologyConfig configManager() { return configManager; }
    public ArcheologyData data() { return data; }
    public ArcheologyManager manager() { return manager; }
    public ArcheologyItemManager items() { return items; }
    public ArcheologyGuiManager gui() { return gui; }
    public ArcheologyNPCManager npcManager() { return npcManager; }

    public void send(CommandSender sender, String message) { plugin.messages().send(sender, message); }
    public void sendSuccess(CommandSender sender, String message) { plugin.messages().sendSuccess(sender, message); }
    public void sendWarning(CommandSender sender, String message) { plugin.messages().sendWarning(sender, message); }
}
