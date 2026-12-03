package pl.skyrise.jobs.features.miner;

import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import pl.skyrise.jobs.SkyRiseJobsPlugin;
import pl.skyrise.jobs.core.jobs.JobContext;
import pl.skyrise.jobs.core.jobs.JobFeature;
import pl.skyrise.jobs.core.jobs.JobStopHandler;
import pl.skyrise.jobs.core.messages.JobMessages;
import pl.skyrise.jobs.features.miner.commands.MinerCommand;
import pl.skyrise.jobs.features.miner.listeners.MinerListener;
import pl.skyrise.jobs.features.miner.managers.MinerConfig;
import pl.skyrise.jobs.features.miner.managers.MinerData;
import pl.skyrise.jobs.features.miner.managers.MinerGuiManager;
import pl.skyrise.jobs.features.miner.managers.MinerItemManager;
import pl.skyrise.jobs.features.miner.managers.MinerManager;
import pl.skyrise.jobs.features.miner.managers.MinerNPCManager;

import java.util.Map;

public final class MinerFeature implements JobFeature, JobStopHandler {

    public static final String ID = "miner";

    private boolean commandsRegistered;

    private SkyRiseJobsPlugin plugin;
    private FileConfiguration config;
    private JobMessages texts;
    private MinerConfig configManager;
    private MinerData data;
    private MinerManager manager;
    private MinerItemManager items;
    private MinerGuiManager gui;
    private MinerNPCManager npcManager;

    @Override public String id() { return ID; }
    @Override public String displayName() { return "Górnik"; }

    @Override
    public void onEnable(JobContext context) {
        this.plugin = context.plugin();
        this.config = context.config();
        // Domyślne teksty (stare configi ich nie mają - wtedy bierzemy te wartości).
        this.texts = new JobMessages(plugin, this::config, Map.of(
                "need-pickaxe-in-hand", "&cWeź wypożyczony kilof do ręki.",
                "tool-no-job", "&cNajpierw rozpocznij pracę u szefa.",
                "rent-need-job", "&cKilof wypożyczysz dopiero po rozpoczęciu pracy u szefa.",
                "generator-off", "&cGenerator rud w tej strefie nie jest skonfigurowany.",
                "no-generator", "&cŻadna strefa nie ma włączonego generatora rud - praca nie działa.",
                "zone-protected", "&cStrefa wydobycia jest chroniona - nie rozkopiesz jej własnym kilofem.",
                "ore-drop", "&aZnalazł{form} dodatkową rudę: &f{ore}&a!"));
        this.configManager = new MinerConfig(this);
        this.configManager.removeObsoleteSkills();          // dawne ulepszenie wagonika już nie istnieje
        this.configManager.migrateOreDropChance();          // domyślna szansa bonusowej rudy: 15% -> 5%
        this.data = new MinerData(this);
        this.data.load();
        this.items = new MinerItemManager(this);
        this.manager = new MinerManager(this);
        this.gui = new MinerGuiManager(this);
        if (plugin.getServer().getPluginManager().getPlugin("FancyNpcs") != null) this.npcManager = new MinerNPCManager(this);

        registerCommand();
        plugin.jobs().registerListener(id(), new MinerListener(this));
        if (npcManager != null) plugin.npcSpawns().schedule(id(), npcManager::createNpcs);

        // Strefy, hologramy i kontrolę kopalni włączamy tick po starcie: wszystkie światy
        // (także ładowane przez MultiVerse) są wtedy już dostępne.
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (manager != null) {
                manager.refreshZones();
                manager.startTask();
                manager.startZoneTask();
            }
        });

        plugin.messages().consoleSuccess("Włączono pracę: " + displayName());
    }

    @Override public void onReload(JobContext context) {
        this.config = context.config();
        if (configManager != null) {
            configManager.removeObsoleteSkills();
            configManager.migrateOreDropChance();
        }
        if (configManager != null && manager != null) manager.refreshZones();
        if (npcManager != null) plugin.npcSpawns().schedule(id(), npcManager::createNpcs);
    }

    @Override
    public void onDisable(JobContext context) {
        if (manager != null) { manager.stopAll(); manager.stopTask(); }
        if (npcManager != null) npcManager.removeAll();
        if (data != null) data.save();
    }

    private void registerCommand() {
        // Komendy podpinamy TYLKO raz, podczas startu serwera.
        if (commandsRegistered) return;
        commandsRegistered = true;

        MinerCommand executor = new MinerCommand(this);
        var command = plugin.getCommand("gornik");
        if (command != null) {
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }
        // Przyciski w dialogach tej pracy trafiają tutaj (bez wywoływania komend).
        plugin.dialogActions().register(id(), executor::execute);
        plugin.dialogActions().register("gornik", executor::execute);
    }

    /** /zakonczprace - przerwanie pracy bez wypłaty (to samo co /gornik anuluj). */
    @Override
    public boolean cancelFromCommand(Player player) {
        if (manager == null || !manager.isWorking(player)) return false;
        manager.cancel(player);
        return true;
    }

    public SkyRiseJobsPlugin plugin() { return plugin; }
    public FileConfiguration config() { return config; }
    public JobMessages texts() { return texts; }
    public void saveConfig() { plugin.configs().saveJobConfig(id()); }
    public MinerConfig configManager() { return configManager; }
    public MinerData data() { return data; }
    public MinerManager manager() { return manager; }
    public MinerItemManager items() { return items; }
    public MinerGuiManager gui() { return gui; }
    public MinerNPCManager npcManager() { return npcManager; }

    /**
     * Odtwarza dźwięk z configu pracy. Pole sounds.<key>.name może być zwykłym dźwiękiem
     * Minecrafta albo customowym (np. z resourcepacka). Gdy name jest puste - używamy fallbacku.
     */
    public void playSound(Player player, String key, Sound fallback, float fallbackVolume, float fallbackPitch) {
        MinerConfig config = configManager();
        if (config == null || !config.soundEnabled(key)) return;

        String name = config.soundName(key);
        float volume = config.soundVolume(key);
        float pitch = config.soundPitch(key);
        if (volume <= 0.0F) volume = fallbackVolume;
        if (pitch <= 0.0F) pitch = fallbackPitch;

        if (name == null || name.isBlank()) {
            player.playSound(player.getLocation(), fallback, volume, pitch);
            return;
        }

        // Nazwa z configu może być stałą Bukkita (np. BLOCK_AMETHYST_CLUSTER_BREAK)
        // albo pełnym kluczem dźwięku (minecraft:block.amethyst_cluster.break).
        Sound configured = soundByName(name);
        if (configured != null) player.playSound(player.getLocation(), configured, volume, pitch);
        else player.playSound(player.getLocation(), name, volume, pitch);
    }

    /** Zamienia nazwę z configu na stałą Sound (bez rzucania wyjątków). */
    private static Sound soundByName(String name) {
        if (name == null || name.isBlank()) return null;
        try {
            return Sound.valueOf(name.trim().toUpperCase(java.util.Locale.ROOT)
                    .replace(' ', '_').replace('-', '_'));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    public void send(CommandSender sender, String message) { plugin.messages().send(sender, message); }
    public void sendSuccess(CommandSender sender, String message) { plugin.messages().sendSuccess(sender, message); }
    public void sendWarning(CommandSender sender, String message) { plugin.messages().sendWarning(sender, message); }
}
