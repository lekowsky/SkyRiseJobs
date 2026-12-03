package pl.skyrise.jobs.features.gardener.listeners;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import pl.skyrise.jobs.features.gardener.GardenerFeature;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class GardenerListener implements Listener {
    private static final Map<UUID, Location[]> SELECTIONS = new HashMap<>();
    public static Location[] selection(UUID id){ return SELECTIONS.computeIfAbsent(id, x -> new Location[2]); }
    private final GardenerFeature feature;
    public GardenerListener(GardenerFeature feature){this.feature=feature;}

    @EventHandler public void onInteract(PlayerInteractEvent e){
        if(e.getHand()!= EquipmentSlot.HAND) return;
        Player p=e.getPlayer(); ItemStack item=e.getItem();
        if(isWand(item) && e.getClickedBlock()!=null){ e.setCancelled(true); Location[] sel=selection(p.getUniqueId()); if(e.getAction()== Action.LEFT_CLICK_BLOCK){sel[0]=e.getClickedBlock().getLocation(); feature.sendSuccess(p,"Ustawiono punkt 1 regionu.");} else if(e.getAction()==Action.RIGHT_CLICK_BLOCK){sel[1]=e.getClickedBlock().getLocation(); feature.sendSuccess(p,"Ustawiono punkt 2 regionu.");} return; }
        if(!feature.manager().isWorking(p) || e.getClickedBlock()==null) return;
        Location loc=e.getClickedBlock().getLocation();
        String tool=feature.items().toolId(item);
        if((e.getAction()==Action.RIGHT_CLICK_BLOCK || e.getAction()==Action.LEFT_CLICK_BLOCK) && tool==null && (item==null || item.getType().isAir())) { e.setCancelled(true); feature.manager().inspect(p,loc); }
        else if(tool!=null) { e.setCancelled(true); feature.manager().useTool(p,loc,tool); }
        else if(feature.manager().refreshPlantAt(p, loc)) { e.setCancelled(true); }
    }
    @EventHandler public void onBreak(BlockBreakEvent e){ if(feature.manager().isWorking(e.getPlayer()) && feature.configManager().inRegion(e.getBlock().getLocation())){ e.setCancelled(true); feature.sendWarning(e.getPlayer(),"Nie możesz niszczyć bloków w szklarni podczas pracy."); } }
    @EventHandler public void onDrop(PlayerDropItemEvent e){ if(feature.items().isTool(e.getItemDrop().getItemStack())){ e.setCancelled(true); feature.sendWarning(e.getPlayer(),"Nie możesz wyrzucać narzędzi pracy."); } }
    @EventHandler public void onInv(InventoryClickEvent e){ if(e.getWhoClicked() instanceof Player p && feature.manager().isWorking(p) && feature.items().isTool(e.getCurrentItem())) e.setCancelled(true); }
    @EventHandler public void onQuit(PlayerQuitEvent e){ feature.manager().cancel(e.getPlayer()); }
    @EventHandler public void onTeleport(PlayerTeleportEvent e){ if(feature.manager().isWorking(e.getPlayer())){ e.setCancelled(true); feature.sendWarning(e.getPlayer(), "Nie możesz się teleportować podczas pracy."); } }
    private boolean isWand(ItemStack i){ return i!=null && i.getType()==Material.STICK && i.hasItemMeta() && i.getItemMeta().hasCustomModelData() && i.getItemMeta().getCustomModelData()==9301; }
}
