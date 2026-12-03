package pl.skyrise.jobs.features.streetview;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.configuration.file.FileConfiguration;
import pl.skyrise.jobs.SkyRiseJobsPlugin;
import pl.skyrise.jobs.core.jobs.JobContext;
import pl.skyrise.jobs.core.jobs.JobFeature;
import pl.skyrise.jobs.core.jobs.JobStopHandler;
import pl.skyrise.jobs.core.messages.JobMessages;
import pl.skyrise.jobs.features.streetview.commands.StreetViewCommand;
import pl.skyrise.jobs.features.streetview.listeners.StreetViewNPCListener;
import pl.skyrise.jobs.features.streetview.listeners.StreetViewVehicleListener;
import pl.skyrise.jobs.features.streetview.managers.StreetViewConfig;
import pl.skyrise.jobs.features.streetview.managers.StreetViewData;
import pl.skyrise.jobs.features.streetview.managers.StreetViewGuiManager;
import pl.skyrise.jobs.features.streetview.managers.StreetViewNPCManager;
import pl.skyrise.jobs.features.streetview.managers.StreetViewRouteService;
import pl.skyrise.jobs.features.streetview.managers.StreetViewWorkManager;

public final class StreetViewFeature implements JobFeature, JobStopHandler {

    public static final String ID = "streetview";

    private boolean commandsRegistered;

    private SkyRiseJobsPlugin plugin;
    private FileConfiguration config;
    private StreetViewConfig configManager;
    private StreetViewData data;
    private StreetViewGuiManager gui;
    private StreetViewNPCManager npcManager;
    private StreetViewWorkManager workManager;
    private StreetViewRouteService routeService;
    private JobMessages texts;

    @Override public String id() { return ID; }
    @Override public String displayName() { return "StreetView"; }

    @Override
    public void onEnable(JobContext context) {
        this.plugin = context.plugin();
        this.config = context.config();
        this.configManager = new StreetViewConfig(this);
        this.data = new StreetViewData(this);
        this.data.load();
        this.gui = new StreetViewGuiManager(this);
        this.workManager = new StreetViewWorkManager(this);
        this.workManager.startTask();
        this.routeService = new StreetViewRouteService(this);
        this.routeService.start();
        this.texts = new JobMessages(plugin, this::config, java.util.Map.of());
        if (plugin.getServer().getPluginManager().getPlugin("FancyNpcs") != null) this.npcManager = new StreetViewNPCManager(this);

        registerCommand();
        plugin.jobs().registerListener(id(), new StreetViewVehicleListener(this));
        if (npcManager != null) {
            plugin.jobs().registerListener(id(), new StreetViewNPCListener(this));
            plugin.npcSpawns().schedule(id(), npcManager::createNpc);
        }
        plugin.messages().consoleSuccess("Włączono pracę: " + displayName());
    }

    /** /zakonczprace - przerwanie zlecenia bez wypłaty (to samo co /streetview anuluj). */
    @Override
    public boolean cancelFromCommand(Player player) {
        if (workManager == null || !workManager.isWorking(player)) return false;
        workManager.cancel(player);
        return true;
    }

    @Override public void onReload(JobContext context) {
        this.config = context.config();
        if (workManager != null) workManager.reloadSettings();
    }

    @Override
    public void onDisable(JobContext context) {
        if (workManager != null) { workManager.stopAll(); workManager.stopTask(); }
        if (routeService != null) routeService.stop();
        if (npcManager != null) npcManager.removeNpc();
        if (data != null) data.save();
    }

    private void registerCommand() {
        // Komendy podpinamy TYLKO raz, podczas startu serwera.
        // Ponowne wywołanie (np. /srjobs enable <praca>) może wywołać
        // ConcurrentModificationException przy async budowaniu drzewa komend w Paper.
        if (commandsRegistered) return;
        commandsRegistered = true;
        StreetViewCommand executor = new StreetViewCommand(this);
        var command = plugin.getCommand("streetview");
        if (command != null) {
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }
        // Przyciski w dialogach tej pracy trafiają tutaj (bez wywoływania komend).
        plugin.dialogActions().register(id(), executor::execute);
        plugin.dialogActions().register("streetview", executor::execute);
        var returnCommand = plugin.getCommand("zwrocpojazd");
        if (returnCommand != null) {
            returnCommand.setExecutor(executor);
            returnCommand.setTabCompleter(executor);
        }
    }

    public SkyRiseJobsPlugin plugin() { return plugin; }
    public FileConfiguration config() { return config; }
    public void saveConfig() { plugin.configs().saveJobConfig(id()); }
    public StreetViewConfig configManager() { return configManager; }
    public StreetViewData data() { return data; }
    public StreetViewGuiManager gui() { return gui; }
    public StreetViewNPCManager npcManager() { return npcManager; }
    public StreetViewWorkManager work() { return workManager; }
    public StreetViewRouteService routes() { return routeService; }
    public JobMessages texts() { return texts; }

    public void send(CommandSender sender, String message) { plugin.messages().send(sender, message); }
    public void sendSuccess(CommandSender sender, String message) { plugin.messages().sendSuccess(sender, message); }
    public void sendWarning(CommandSender sender, String message) { plugin.messages().sendWarning(sender, message); }
}
