package pl.skyrise.jobs;

import org.bukkit.plugin.java.JavaPlugin;
import pl.skyrise.jobs.commands.EndJobCommand;
import pl.skyrise.jobs.commands.SkyRiseJobsCommand;
import pl.skyrise.jobs.core.bossbar.JobBossBarListener;
import pl.skyrise.jobs.core.bossbar.JobBossBarService;
import pl.skyrise.jobs.core.config.ConfigMigrationService;
import pl.skyrise.jobs.core.config.ConfigService;
import pl.skyrise.jobs.core.dialog.DialogActionService;
import pl.skyrise.jobs.core.dialog.DialogUtil;
import pl.skyrise.jobs.core.economy.EconomyService;
import pl.skyrise.jobs.core.gui.GuiListener;
import pl.skyrise.jobs.core.gui.GuiManager;
import pl.skyrise.jobs.core.gps.MiniGpsListener;
import pl.skyrise.jobs.core.gps.MiniGpsService;
import pl.skyrise.jobs.core.jobs.ActiveJobService;
import pl.skyrise.jobs.core.jobs.JobRegistry;
import pl.skyrise.jobs.core.messages.MessageService;
import pl.skyrise.jobs.core.npc.NpcSpawnService;
import pl.skyrise.jobs.core.skills.SkillManager;
import pl.skyrise.jobs.core.storage.JobStorage;
import pl.skyrise.jobs.core.vehicles.VehicleRentalListener;
import pl.skyrise.jobs.core.vehicles.VehicleRentalService;
import pl.skyrise.jobs.features.archeology.ArcheologyFeature;
import pl.skyrise.jobs.features.gardener.GardenerFeature;
import pl.skyrise.jobs.features.lumberjack.LumberjackFeature;
import pl.skyrise.jobs.features.miner.MinerFeature;
import pl.skyrise.jobs.features.streetview.StreetViewFeature;
import pl.skyrise.jobs.features.volunteer.VolunteerFeature;
import pl.skyrise.jobs.features.windowcleaning.WindowCleaningFeature;

public final class SkyRiseJobsPlugin extends JavaPlugin {

    private static SkyRiseJobsPlugin instance;

    private MessageService messages;
    private ConfigService configService;
    private JobStorage jobStorage;
    private EconomyService economyService;
    private GuiManager guiManager;
    private SkillManager skillManager;
    private ActiveJobService activeJobService;
    private VehicleRentalService vehicleRentalService;
    private MiniGpsService gpsService;
    private NpcSpawnService npcSpawnService;
    private JobBossBarService bossBarService;
    private JobRegistry jobRegistry;
    private DialogActionService dialogActions;

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        ConfigMigrationService.migrateGlobal(this);

        this.messages = new MessageService(this);
        this.configService = new ConfigService(this);
        this.jobStorage = new JobStorage(this, configService);
        this.economyService = new EconomyService(this);
        this.guiManager = new GuiManager(this);
        this.skillManager = new SkillManager(this, jobStorage);
        this.activeJobService = new ActiveJobService(this);
        this.vehicleRentalService = new VehicleRentalService(this);
        this.gpsService = new MiniGpsService(this);
        this.gpsService.reload();
        this.npcSpawnService = new NpcSpawnService(this);
        this.bossBarService = new JobBossBarService(this);
        this.bossBarService.start();
        this.jobRegistry = new JobRegistry(this);
        this.dialogActions = new DialogActionService();

        registerCoreListeners();
        registerFeatures();
        registerCommands();

        jobRegistry.enableAll();
        scheduleVehicleCleanup();
        messages.consoleSuccess("SkyRiseJobs uruchomiony. Załadowano prac: " + jobRegistry.getJobs().size());
    }

    @Override
    public void onDisable() {
        if (jobRegistry != null) jobRegistry.disableAll();
        if (bossBarService != null) bossBarService.hideAll();
        if (gpsService != null) gpsService.shutdown();
        if (vehicleRentalService != null) vehicleRentalService.releaseAll();
        if (activeJobService != null) activeJobService.clearAll();
        if (guiManager != null) guiManager.closeAll();
        if (jobStorage != null) jobStorage.saveAll();
        if (npcSpawnService != null) npcSpawnService.clear();
        DialogUtil.clearCooldowns();
        messages.consoleWarning("SkyRiseJobs wyłączony.");
    }

    public void reloadPlugin() {
        reloadConfig();
        messages.reload();
        if (gpsService != null) gpsService.reload();
        configService.reload();
        jobRegistry.reloadAll();
    }

    /**
     * Sprząta pojazdy wypożyczalne, które zostały na świecie po crashu/restartcie serwera.
     * Uruchamiane z opóźnieniem, żeby MTVehicles zdążyło się w pełni załadować.
     */
    private void scheduleVehicleCleanup() {
        if (!getConfig().getBoolean("vehicles.cleanup-on-startup", true)) return;
        long delay = Math.max(0L, getConfig().getLong("vehicles.cleanup-delay-ticks", 60L));
        getServer().getScheduler().runTaskLater(this, () -> {
            try {
                vehicleRentalService.cleanupCrashedRentals();
            } catch (Throwable throwable) {
                getLogger().warning("Nie udało się posprzątać pojazdów: " + throwable.getMessage());
            }
        }, delay);
    }

    private void registerCoreListeners() {
        getServer().getPluginManager().registerEvents(new GuiListener(guiManager), this);
        getServer().getPluginManager().registerEvents(new VehicleRentalListener(this), this);
        getServer().getPluginManager().registerEvents(new MiniGpsListener(this), this);
        getServer().getPluginManager().registerEvents(new JobBossBarListener(this), this);
    }

    private void registerFeatures() {
        // Każda następna praca powinna znajdować się w pakiecie pl.skyrise.jobs.features.<nazwa>
        // i rejestrować się tutaj jedną linią.
        jobRegistry.register(new WindowCleaningFeature());
        jobRegistry.register(new VolunteerFeature());
        jobRegistry.register(new GardenerFeature());
        jobRegistry.register(new StreetViewFeature());
        jobRegistry.register(new ArcheologyFeature());
        jobRegistry.register(new LumberjackFeature());
        jobRegistry.register(new MinerFeature());
    }

    private void registerCommands() {
        SkyRiseJobsCommand command = new SkyRiseJobsCommand(this);
        var pluginCommand = getCommand("skyrisejobs");
        if (pluginCommand != null) {
            pluginCommand.setExecutor(command);
            pluginCommand.setTabCompleter(command);
        }

        // Wspólna komenda gracza: kończy aktualnie wykonywaną pracę (wymaga /zakonczprace tak).
        EndJobCommand endJob = new EndJobCommand(this);
        var endJobCommand = getCommand("zakonczprace");
        if (endJobCommand != null) {
            endJobCommand.setExecutor(endJob);
            endJobCommand.setTabCompleter(endJob);
        }
    }

    public static SkyRiseJobsPlugin getInstance() {
        return instance;
    }

    public MessageService messages() {
        return messages;
    }

    public ConfigService configs() {
        return configService;
    }

    public JobStorage storage() {
        return jobStorage;
    }

    public EconomyService economy() {
        return economyService;
    }

    public GuiManager guis() {
        return guiManager;
    }

    public SkillManager skills() {
        return skillManager;
    }

    public ActiveJobService activeJobs() {
        return activeJobService;
    }

    public VehicleRentalService vehicles() {
        return vehicleRentalService;
    }

    public MiniGpsService gps() {
        return gpsService;
    }

    public NpcSpawnService npcSpawns() {
        return npcSpawnService;
    }

    public JobBossBarService bossBars() {
        return bossBarService;
    }

    public DialogActionService dialogActions() { return dialogActions; }

    public JobRegistry jobs() {
        return jobRegistry;
    }
}
