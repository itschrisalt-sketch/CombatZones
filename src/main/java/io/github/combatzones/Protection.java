package io.github.combatzones;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.*;
import org.bukkit.event.vehicle.VehicleMoveEvent;
import org.bukkit.inventory.EquipmentSlot;

public class Protection implements Listener {
    private final CombatZones plugin;

    public Protection(CombatZones plugin) { this.plugin = plugin; }

    /** True when a tagged player would cross from outside into a zone. Leaving is always allowed. */
    private boolean entering(Player p, Location from, Location to) {
        Zone target = plugin.zoneAt(to);
        return target != null && !target.contains(from) && plugin.combat().inCombat(p);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Location from = e.getFrom(), to = e.getTo();
        if (to == null || (from.getBlockX() == to.getBlockX() && from.getBlockZ() == to.getBlockZ())) return;
        if (!entering(e.getPlayer(), from, to)) return;
        Location back = from.clone();
        back.setYaw(to.getYaw());
        back.setPitch(to.getPitch());
        e.setTo(back);
        e.getPlayer().setGliding(false);
        plugin.warn(e.getPlayer());
    }

    /** Covers /spawn, /home, /warp, /tpa, ender pearls and chorus fruit. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        if (e.getTo() != null && entering(e.getPlayer(), e.getFrom(), e.getTo())) {
            e.setCancelled(true);
            plugin.warn(e.getPlayer());
        }
    }

    @EventHandler
    public void onVehicle(VehicleMoveEvent e) {
        for (Entity passenger : e.getVehicle().getPassengers()) {
            if (passenger instanceof Player p && entering(p, e.getFrom(), e.getTo())) {
                e.getVehicle().eject();
                p.teleport(e.getFrom());
                plugin.warn(p);
            }
        }
    }

    /** MONITOR + ignoreCancelled: if WorldGuard cancels the hit, nobody gets tagged. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (!plugin.combat().usesBuiltIn() || !(e.getEntity() instanceof Player victim)) return;
        Entity source = e.getDamager();
        if (source instanceof Projectile shot && shot.getShooter() instanceof Player shooter) source = shooter;
        if (!(source instanceof Player attacker) || attacker.equals(victim)) return;
        if (plugin.zoneAt(victim.getLocation()) != null) return;
        plugin.combat().tag(victim);
        plugin.combat().tag(attacker);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        plugin.combat().untag(e.getEntity());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        plugin.combat().untag(e.getPlayer());
        plugin.forget(e.getPlayer());
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        plugin.forget(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onWand(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || e.getClickedBlock() == null || !plugin.isWand(e.getItem())) return;
        if (!e.getPlayer().hasPermission("combatzones.admin")) return;
        if (e.getAction() == Action.LEFT_CLICK_BLOCK) plugin.select(e.getPlayer(), 0, e.getClickedBlock().getLocation());
        else if (e.getAction() == Action.RIGHT_CLICK_BLOCK) plugin.select(e.getPlayer(), 1, e.getClickedBlock().getLocation());
        else return;
        e.setCancelled(true);
    }
}
