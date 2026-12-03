package pl.skyrise.jobs.features.lumberjack;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.configuration.file.FileConfiguration;
import pl.skyrise.jobs.SkyRiseJobsPlugin;
import pl.skyrise.jobs.core.jobs.JobContext;
import pl.skyrise.jobs.core.jobs.JobFeature;
import pl.skyrise.jobs.core.jobs.JobStopHandler;
import pl.skyrise.jobs.core.messages.JobMessages;
import pl.skyrise.jobs.features.lumberjack.commands.LumberjackCommand;
import pl.skyrise.jobs.features.lumberjack.listeners.LumberjackListener;
import pl.skyrise.jobs.features.lumberjack.managers.LumberjackConfig;
import pl.skyrise.jobs.features.lumberjack.managers.LumberjackData;
import pl.skyrise.jobs.features.lumberjack.managers.LumberjackGuiManager;
import pl.skyrise.jobs.features.lumberjack.managers.LumberjackItemManager;
import pl.skyrise.jobs.features.lumberjack.managers.LumberjackManager;
import pl.skyrise.jobs.features.lumberjack.managers.LumberjackNPCManager;

public final class LumberjackFeature implements JobFeature, JobStopHandler {

    public static final String ID = "lumberjack";

    private SkyRiseJobsPlugin plugin;
    private FileConfiguration config;
    private JobMessages texts;
    private LumberjackConfig configManager;
    private LumberjackData data;
    private LumberjackManager manager;
    private LumberjackItemManager items;
    private LumberjackGuiManager gui;
    private LumberjackNPCManager npcManager;

    @Override public String id() { return ID; }
    @Override public String displayName() { return "Drwal"; }

    @Override
    public void onEnable(JobContext context) {
        this.plugin = context.plugin();
        this.config = context.config();
        // Domyślne teksty (stare configi ich nie mają - wtedy bierzemy te wartości).
        this.texts = new JobMessages(plugin, this::config,
                java.util.Map.of("axe-no-job", "&cWróć do pracodawcy i rozpocznij pracę u niego."));
        this.configManager = new LumberjackConfig(this);
        this.data = new LumberjackData(this);
        this.data.load();
        this.items = new LumberjackItemManager(this);
        this.manager = new LumberjackManager(this);
        this.gui = new LumberjackGuiManager(this);
        if (plugin.getServer().getPluginManager().getPlugin("FancyNpcs") != null) this.npcManager = new LumberjackNPCManager(this);

        registerCommand();
        plugin.jobs().registerListener(id(), new LumberjackListener(this));
        if (npcManager != null) plugin.npcSpawns().schedule(id(), npcManager::createNpc);

        // Stanowiska trzeba wczytać z configu do pamięci - inaczej po restarcie serwera
        // cache był pusty i praca zachowywała się tak, jakby stanowisk nie było.
        // Jeden tick opóźnienia: wszystkie światy (także te ładowane przez MultiVerse)
        // są wtedy już dostępne, więc LocationSerializer znajdzie świat stanowiska.
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (manager != null) manager.refreshStations();
        });

        plugin.messages().consoleSuccess("Włączono pracę: " + displayName());
    }

    /** /zakonczprace - przerwanie pracy bez wypłaty (to samo co /drwal anuluj). */
    @Override
    public boolean cancelFromCommand(Player player) {
        if (manager == null || !manager.isWorking(player)) return false;
        manager.cancel(player);
        return true;
    }

    @Override public void onReload(JobContext context) {
        this.config = context.config();
        if (manager != null) manager.refreshStations();
    }

    @Override
    public void onDisable(JobContext context) {
        if (manager != null) manager.stopAll();
        if (npcManager != null) npcManager.removeNpc();
        if (data != null) data.save();
    }

    private void registerCommand() {
        LumberjackCommand executor = new LumberjackCommand(this);
        var command = plugin.getCommand("drwal");
        if (command != null) {
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }
        // Przyciski w dialogach tej pracy trafiają do tego samego kodu (bez wywoływania komend).
        plugin.dialogActions().register(id(), executor::execute);
        plugin.dialogActions().register("drwal", executor::execute);
    }

    public SkyRiseJobsPlugin plugin() { return plugin; }
    public FileConfiguration config() { return config; }
    public JobMessages texts() { return texts; }
    public void saveConfig() { plugin.configs().saveJobConfig(id()); }
    public LumberjackConfig configManager() { return configManager; }
    public LumberjackData data() { return data; }
    public LumberjackManager manager() { return manager; }
    public LumberjackItemManager items() { return items; }
    public LumberjackGuiManager gui() { return gui; }
    public LumberjackNPCManager npcManager() { return npcManager; }

    public void send(CommandSender sender, String message) { plugin.messages().send(sender, message); }
    public void sendSuccess(CommandSender sender, String message) { plugin.messages().sendSuccess(sender, message); }
    public void sendWarning(CommandSender sender, String message) { plugin.messages().sendWarning(sender, message); }
}
