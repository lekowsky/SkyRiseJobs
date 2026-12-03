package pl.skyrise.jobs.features.windowcleaning;

import pl.skyrise.jobs.core.messages.JobMessages;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Server;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import pl.skyrise.jobs.SkyRiseJobsPlugin;
import pl.skyrise.jobs.core.jobs.JobContext;
import pl.skyrise.jobs.core.jobs.JobFeature;
import pl.skyrise.jobs.core.jobs.JobStopHandler;
import org.bukkit.command.PluginCommand;
import pl.skyrise.jobs.features.windowcleaning.commands.WindowCleaningCommand;
import pl.skyrise.jobs.features.windowcleaning.commands.WindowCleaningTabCompleter;
import pl.skyrise.jobs.features.windowcleaning.listeners.*;
import pl.skyrise.jobs.features.windowcleaning.managers.*;

import java.util.logging.Logger;

public final class WindowCleaningFeature implements JobFeature, JobStopHandler {

    public static final String ID = "window_cleaning";
    private boolean commandsRegistered;

    private static WindowCleaningFeature instance;

    private SkyRiseJobsPlugin plugin;
    private JobContext context;
    private FileConfiguration config;
    private JobMessages texts;

    private ConfigManager configManager;
    private DataManager dataManager;
    private LevelManager levelManager;
    private SkillManager skillManager;
    private JobManager jobManager;
    private NPCManager npcManager;
    private GUIManager guiManager;
    private ParticleManager particleManager;

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "Mycie okien";
    }

    @Override
    public void onEnable(JobContext context) {
        instance = this;
        this.context = context;
        this.plugin = context.plugin();
        this.config = context.config();

        this.configManager = new ConfigManager(this);
        this.dataManager = new DataManager(this);
        this.dataManager.init();
        this.levelManager = new LevelManager(this);
        this.skillManager = new SkillManager(this);
        this.jobManager = new JobManager(this);
        this.guiManager = new GUIManager(this);
        this.particleManager = new ParticleManager(this);
        this.texts = new JobMessages(plugin, this::getConfig, java.util.Map.of());

        if (plugin.getServer().getPluginManager().getPlugin("FancyNpcs") != null) {
            this.npcManager = new NPCManager(this);
        }

        registerCommand();
        registerListeners();
        if (npcManager != null) plugin.npcSpawns().schedule(id(), npcManager::createNPCs);

        plugin.messages().consoleSuccess("Włączono pełną pracę: " + displayName());
    }

    /** /zakonczprace - przerwanie pracy bez wypłaty (to samo co /mycie anuluj). */
    @Override
    public boolean cancelFromCommand(Player player) {
        if (jobManager == null || !jobManager.hasActiveSession(player)) return false;
        jobManager.forceEndJob(player);
        return true;
    }

    @Override
    public void onReload(JobContext context) {
        this.context = context;
        this.config = context.config();
        if (configManager != null) configManager.reload();
    }

    @Override
    public void onDisable(JobContext context) {
        if (npcManager != null) npcManager.removeNPCs();
        if (particleManager != null) particleManager.stopAll();
        if (dataManager != null) dataManager.close();
    }

    private void registerCommand() {
        // Komendy podpinamy TYLKO raz, podczas startu serwera.
        // Ponowne wywołanie (np. /srjobs enable <praca>) grozi
        // ConcurrentModificationException przy async budowaniu drzewa komend w Paper.
        if (commandsRegistered) return;
        commandsRegistered = true;

        PluginCommand command = plugin.getCommand("mycie");
        if (command != null) {
            WindowCleaningCommand executor = new WindowCleaningCommand(this);
            command.setExecutor(executor);
            command.setTabCompleter(new WindowCleaningTabCompleter(this));
            // Przyciski w dialogach tej pracy trafiają tutaj (bez wywoływania komend).
            plugin.dialogActions().register(id(), executor::execute);
            plugin.dialogActions().register("mycie", executor::execute);
        }
    }

    private void registerListeners() {
        plugin.jobs().registerListener(id(), new InventoryListener(this));
        plugin.jobs().registerListener(id(), new ItemProtectionListener(this));
        plugin.jobs().registerListener(id(), new WindowCleaningListener(this));
        plugin.jobs().registerListener(id(), new RegionWandListener(this));
        plugin.jobs().registerListener(id(), new PlayerStateListener(this));
        if (npcManager != null) plugin.jobs().registerListener(id(), new NPCClickListener(this));
    }

    public static WindowCleaningFeature getInstance() {
        return instance;
    }

    public SkyRiseJobsPlugin getPlugin() {
        return plugin;
    }

    public Server getServer() {
        return plugin.getServer();
    }

    public Logger getLogger() {
        return plugin.getLogger();
    }

    public JobMessages texts() { return texts; }

    public FileConfiguration getConfig() {
        return config;
    }

    public void saveConfig() {
        plugin.configs().saveJobConfig(id());
    }

    public void reloadConfig() {
        this.config = plugin.configs().loadJobConfig(this);
    }

    public Economy getEconomy() {
        return plugin.economy().getEconomy();
    }

    public void sendMessage(CommandSender receiver, String message) {
        receiver.sendMessage(plugin.messages().format(message));
    }

    /**
     * Odtwarza dźwięk z configu pracy. Pole sounds.<key>.name może być zwykłym dźwiękiem
     * Minecrafta albo customowym sound key z resourcepacka/pluginu typu Nexo, np. nexo:job_success.
     * Jeśli name jest puste, używany jest fallback z API Bukkit.
     */
    public void playSound(Player player, String key, Sound fallback, float fallbackVolume, float fallbackPitch) {
        String path = "sounds." + key;
        if (!config.getBoolean(path + ".enabled", true)) return;

        String configuredName = config.getString(path + ".name", "");
        float volume = (float) config.getDouble(path + ".volume", fallbackVolume);
        float pitch = (float) config.getDouble(path + ".pitch", fallbackPitch);

        if (configuredName == null || configuredName.isBlank()) {
            player.playSound(player.getLocation(), fallback, volume, pitch);
            return;
        }

        player.playSound(player.getLocation(), configuredName, volume, pitch);
    }

    public ConfigManager getConfigManager() { return configManager; }
    public DataManager getDataManager() { return dataManager; }
    public LevelManager getLevelManager() { return levelManager; }
    public SkillManager getSkillManager() { return skillManager; }
    public JobManager getJobManager() { return jobManager; }
    public NPCManager getNPCManager() { return npcManager; }
    public GUIManager getGUIManager() { return guiManager; }
    public ParticleManager getParticleManager() { return particleManager; }
}
