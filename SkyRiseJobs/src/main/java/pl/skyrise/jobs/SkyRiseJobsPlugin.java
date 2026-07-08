package pl.skyrise.jobs;

import org.bukkit.plugin.java.JavaPlugin;
import pl.skyrise.jobs.commands.SkyRiseJobsCommand;
import pl.skyrise.jobs.core.config.ConfigMigrationService;
import pl.skyrise.jobs.core.config.ConfigService;
import pl.skyrise.jobs.core.economy.EconomyService;
import pl.skyrise.jobs.core.gui.GuiListener;
import pl.skyrise.jobs.core.gui.GuiManager;
import pl.skyrise.jobs.core.jobs.ActiveJobService;
import pl.skyrise.jobs.core.jobs.JobRegistry;
import pl.skyrise.jobs.core.messages.MessageService;
import pl.skyrise.jobs.core.skills.SkillManager;
import pl.skyrise.jobs.core.storage.JobStorage;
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
    private JobRegistry jobRegistry;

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
        this.jobRegistry = new JobRegistry(this);

        registerCoreListeners();
        registerFeatures();
        registerCommands();

        jobRegistry.enableAll();
        messages.consoleSuccess("SkyRiseJobs uruchomiony. Załadowano prac: " + jobRegistry.getJobs().size());
    }

    @Override
    public void onDisable() {
        if (jobRegistry != null) jobRegistry.disableAll();
        if (activeJobService != null) activeJobService.clearAll();
        if (guiManager != null) guiManager.closeAll();
        if (jobStorage != null) jobStorage.saveAll();
        messages.consoleWarning("SkyRiseJobs wyłączony.");
    }

    public void reloadPlugin() {
        reloadConfig();
        messages.reload();
        configService.reload();
        jobRegistry.reloadAll();
    }

    private void registerCoreListeners() {
        getServer().getPluginManager().registerEvents(new GuiListener(guiManager), this);
    }

    private void registerFeatures() {
        // Każda następna praca powinna znajdować się w pakiecie pl.skyrise.jobs.features.<nazwa>
        // i rejestrować się tutaj jedną linią.
        jobRegistry.register(new WindowCleaningFeature());
        jobRegistry.register(new VolunteerFeature());
    }

    private void registerCommands() {
        SkyRiseJobsCommand command = new SkyRiseJobsCommand(this);
        var pluginCommand = getCommand("skyrisejobs");
        if (pluginCommand != null) {
            pluginCommand.setExecutor(command);
            pluginCommand.setTabCompleter(command);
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

    public JobRegistry jobs() {
        return jobRegistry;
    }
}
