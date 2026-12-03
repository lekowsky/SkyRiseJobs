package pl.skyrise.jobs.features.volunteer.listeners;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.EntityDropItemEvent;
import org.bukkit.event.entity.EntityUnleashEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.entity.PlayerLeashEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import pl.skyrise.jobs.features.volunteer.VolunteerFeature;

public final class VolunteerListener implements Listener {

    private final VolunteerFeature feature;

    public VolunteerListener(VolunteerFeature feature) {
        this.feature = feature;
    }

    @EventHandler
    public void onDamageByWorkAnimal(EntityDamageByEntityEvent event) {
        boolean damagerWorkAnimal = event.getDamager() instanceof LivingEntity damager && feature.manager().isWorkAnimal(damager);
        boolean victimWorkAnimal = event.getEntity() instanceof LivingEntity victim && feature.manager().isWorkAnimal(victim);
        if (damagerWorkAnimal || (damagerWorkAnimal && victimWorkAnimal)) event.setCancelled(true);
    }

    @EventHandler
    public void onTarget(EntityTargetLivingEntityEvent event) {
        boolean entityWorkAnimal = event.getEntity() instanceof LivingEntity entity && feature.manager().isWorkAnimal(entity);
        boolean targetWorkAnimal = event.getTarget() instanceof LivingEntity target && feature.manager().isWorkAnimal(target);
        if (entityWorkAnimal || targetWorkAnimal) event.setCancelled(true);
    }

    @EventHandler
    public void onDeath(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof LivingEntity entity)) return;
        if (!feature.manager().isWorkAnimal(entity)) return;
        event.getDrops().clear();
        event.setDroppedExp(0);
        feature.manager().handleAnimalDeath(entity);
    }

    @EventHandler
    public void onDrop(EntityDropItemEvent event) {
        if (!(event.getEntity() instanceof LivingEntity entity)) return;
        if (!feature.manager().isWorkAnimal(entity)) return;
        event.setCancelled(true);
    }

    @EventHandler
    public void onInteract(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof LivingEntity entity)) return;
        if (!feature.manager().isWorkAnimal(entity)) return;
        event.setCancelled(true);
    }

    @EventHandler
    public void onLeash(PlayerLeashEntityEvent event) {
        if (!(event.getEntity() instanceof LivingEntity entity)) return;
        if (!feature.manager().isWorkAnimal(entity)) return;
        if (!event.getPlayer().getUniqueId().equals(feature.manager().ownerOf(entity))) event.setCancelled(true);
    }

    @EventHandler
    public void onUnleash(EntityUnleashEvent event) {
        if (!(event.getEntity() instanceof LivingEntity entity)) return;
        if (!feature.manager().isWorkAnimal(entity)) return;
        event.setCancelled(true);
    }

    @EventHandler
    public void onBreed(EntityBreedEvent event) {
        if (event.getMother() instanceof LivingEntity mother && feature.manager().isWorkAnimal(mother)) event.setCancelled(true);
        if (event.getFather() instanceof LivingEntity father && feature.manager().isWorkAnimal(father)) event.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        feature.manager().abandon(player, true);
    }
}
