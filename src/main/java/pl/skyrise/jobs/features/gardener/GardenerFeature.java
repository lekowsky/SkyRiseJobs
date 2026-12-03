package pl.skyrise.jobs.features.gardener;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.configuration.file.FileConfiguration;
import pl.skyrise.jobs.SkyRiseJobsPlugin;
import pl.skyrise.jobs.core.jobs.JobContext;
import pl.skyrise.jobs.core.jobs.JobFeature;
import pl.skyrise.jobs.core.jobs.JobStopHandler;
import pl.skyrise.jobs.features.gardener.commands.GardenerCommand;
import pl.skyrise.jobs.features.gardener.listeners.GardenerListener;
import pl.skyrise.jobs.features.gardener.listeners.GardenerMinigameListener;
import pl.skyrise.jobs.features.gardener.listeners.GardenerNPCListener;
import pl.skyrise.jobs.features.gardener.managers.*;

public final class GardenerFeature implements JobFeature, JobStopHandler {
    public static final String ID = "gardener";
    private boolean commandsRegistered;

    private SkyRiseJobsPlugin plugin; private FileConfiguration config;
    private GardenerConfig configManager; private GardenerData data; private GardenerItemManager items; private GardenerManager manager; private GardenerMinigameManager minigame; private GardenerGuiManager gui; private GardenerNPCManager npcManager; private pl.skyrise.jobs.core.messages.JobMessages texts;
    public String id(){return ID;} public String displayName(){return "Ogrodnik";}
    public void onEnable(JobContext context){ plugin=context.plugin(); config=context.config(); configManager=new GardenerConfig(this); data=new GardenerData(this); data.load(); items=new GardenerItemManager(this); manager=new GardenerManager(this); texts=new pl.skyrise.jobs.core.messages.JobMessages(plugin, this::config, java.util.Map.of()); minigame=new GardenerMinigameManager(this); gui=new GardenerGuiManager(this); if (plugin.getServer().getPluginManager().getPlugin("FancyNpcs") != null) npcManager=new GardenerNPCManager(this); registerCommand(); plugin.jobs().registerListener(id(), new GardenerListener(this)); plugin.jobs().registerListener(id(), new GardenerMinigameListener(this)); if(npcManager!=null){ plugin.jobs().registerListener(id(), new GardenerNPCListener(this)); plugin.npcSpawns().schedule(id(), npcManager::createNpc);} manager.start(); plugin.messages().consoleSuccess("Włączono pracę: " + displayName()); }
    /** /zakonczprace - przerwanie pracy bez wypłaty (to samo co /ogrodnik anuluj). */
    @Override public boolean cancelFromCommand(Player player){ if (manager == null || !manager.isWorking(player)) return false; manager.cancel(player); return true; }
    public void onReload(JobContext context){ config=context.config(); if(configManager!=null) configManager.clearCache(); }
    public void onDisable(JobContext context){ if(manager!=null) manager.stop(); if(minigame!=null) minigame.clear(); if(npcManager!=null) npcManager.removeNpc(); if(data!=null) data.save(); }
    private void registerCommand(){
        // Komendy podpinamy TYLKO raz, podczas startu serwera.
        // Ponowne wywołanie (np. /srjobs enable <praca>) grozi
        // ConcurrentModificationException przy async budowaniu drzewa komend w Paper.
        if (commandsRegistered) return;
        commandsRegistered = true;
 var cmd=plugin.getCommand("ogrodnik"); if(cmd==null)return; GardenerCommand ex=new GardenerCommand(this); cmd.setExecutor(ex); cmd.setTabCompleter(ex);
        // Przyciski w dialogach tej pracy trafiają tutaj (bez wywoływania komend).
        plugin.dialogActions().register(id(), ex::execute); plugin.dialogActions().register("ogrodnik", ex::execute); }
    public SkyRiseJobsPlugin plugin(){return plugin;} public FileConfiguration config(){return config;}
    public pl.skyrise.jobs.core.messages.JobMessages texts(){return texts;} public void saveConfig(){plugin.configs().saveJobConfig(id());}
    public GardenerConfig configManager(){return configManager;} public GardenerData data(){return data;} public GardenerItemManager items(){return items;} public GardenerManager manager(){return manager;} public GardenerMinigameManager minigame(){return minigame;} public GardenerGuiManager gui(){return gui;} public GardenerNPCManager npcManager(){return npcManager;}
    public void send(CommandSender s,String m){plugin.messages().send(s,m);} public void sendSuccess(CommandSender s,String m){plugin.messages().sendSuccess(s,m);} public void sendWarning(CommandSender s,String m){plugin.messages().sendWarning(s,m);}
}
