package io.github.combatzones;

import java.io.File;
import java.io.IOException;
import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

public class CombatZones extends JavaPlugin {
    private final Map<String, Zone> zones = new LinkedHashMap<>();
    private final Map<UUID, Location[]> selections = new HashMap<>();
    private final Map<UUID, Set<Location>> walls = new HashMap<>();
    private final Map<UUID, Long> lastWarn = new HashMap<>();
    private CombatTracker combat;
    private NamespacedKey wandKey;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        wandKey = new NamespacedKey(this, "wand");
        combat = new CombatTracker(this);
        loadZones();
        getServer().getPluginManager().registerEvents(new Protection(this), this);
        // Hook one tick later so every combat plugin has finished enabling.
        getServer().getScheduler().runTask(this, combat::hook);
        getServer().getScheduler().runTaskTimer(this, this::updateWalls, 20L, 5L);
    }

    @Override
    public void onDisable() {
        for (Player p : Bukkit.getOnlinePlayers()) show(p, new HashSet<>());
    }

    CombatTracker combat() { return combat; }

    Zone zoneAt(Location l) {
        if (l == null) return null;
        for (Zone z : zones.values()) if (z.contains(l)) return z;
        return null;
    }

    void warn(Player p) {
        long now = System.currentTimeMillis();
        if (now - lastWarn.getOrDefault(p.getUniqueId(), 0L) < 2000) return;
        lastWarn.put(p.getUniqueId(), now);
        say(p, getConfig().getString("message", "&cYou can't enter a safe zone while in combat!"));
    }

    private void say(CommandSender to, String text) {
        to.sendMessage(ChatColor.translateAlternateColorCodes('&', text));
    }

    void forget(Player p) {
        walls.remove(p.getUniqueId());
        lastWarn.remove(p.getUniqueId());
    }

    // ---------- fake wall (client-side only, the world is never changed) ----------

    private void updateWalls() {
        Material material = Material.matchMaterial(getConfig().getString("wall.material", "LIME_STAINED_GLASS"));
        if (material == null || !material.isBlock()) material = Material.LIME_STAINED_GLASS;
        BlockData glass = material.createBlockData();
        int radius = Math.max(2, Math.min(16, getConfig().getInt("wall.radius", 8)));
        for (Player p : Bukkit.getOnlinePlayers()) {
            Set<Location> wanted = new HashSet<>();
            Location at = p.getLocation();
            if (!zones.isEmpty() && zoneAt(at) == null && combat.inCombat(p)) {
                World w = p.getWorld();
                for (Zone z : zones.values()) {
                    if (!z.world().equals(w.getName())) continue;
                    for (int x = Math.max(z.minX(), at.getBlockX() - radius); x <= Math.min(z.maxX(), at.getBlockX() + radius); x++) {
                        for (int k = Math.max(z.minZ(), at.getBlockZ() - radius); k <= Math.min(z.maxZ(), at.getBlockZ() + radius); k++) {
                            if (!z.isEdge(x, k) || !w.isChunkLoaded(x >> 4, k >> 4)) continue;
                            for (int y = Math.max(w.getMinHeight(), at.getBlockY() - 3); y <= Math.min(w.getMaxHeight() - 1, at.getBlockY() + 5); y++) {
                                Block b = w.getBlockAt(x, y, k);
                                if (b.isPassable()) wanted.add(b.getLocation());
                            }
                        }
                    }
                }
            }
            show(p, wanted);
            for (Location l : wanted) p.sendBlockChange(l, glass);
        }
    }

    /** Restores any fake block that is no longer wanted. */
    private void show(Player p, Set<Location> wanted) {
        Set<Location> old = walls.getOrDefault(p.getUniqueId(), Set.of());
        for (Location l : old) {
            if (!wanted.contains(l) && l.getWorld() == p.getWorld()) p.sendBlockChange(l, l.getBlock().getBlockData());
        }
        walls.put(p.getUniqueId(), wanted);
    }

    // ---------- selection, storage, commands ----------

    boolean isWand(ItemStack item) {
        return item != null && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(wandKey, PersistentDataType.BYTE);
    }

    void select(Player p, int index, Location l) {
        selections.computeIfAbsent(p.getUniqueId(), id -> new Location[2])[index] = l;
        say(p, "&aPos" + (index + 1) + " set: X " + l.getBlockX() + ", Z " + l.getBlockZ() + " &7(full height)");
    }

    private void loadZones() {
        zones.clear();
        ConfigurationSection all = YamlConfiguration.loadConfiguration(new File(getDataFolder(), "zones.yml"))
                .getConfigurationSection("zones");
        if (all == null) return;
        for (String name : all.getKeys(false)) {
            ConfigurationSection s = all.getConfigurationSection(name);
            zones.put(name, new Zone(name, s.getString("world"), s.getInt("minX"), s.getInt("minZ"),
                    s.getInt("maxX"), s.getInt("maxZ")));
        }
    }

    private void saveZones() {
        YamlConfiguration yml = new YamlConfiguration();
        for (Zone z : zones.values()) {
            String path = "zones." + z.name() + ".";
            yml.set(path + "world", z.world());
            yml.set(path + "minX", z.minX());
            yml.set(path + "minZ", z.minZ());
            yml.set(path + "maxX", z.maxX());
            yml.set(path + "maxZ", z.maxZ());
        }
        try {
            yml.save(new File(getDataFolder(), "zones.yml"));
        } catch (IOException e) {
            getLogger().severe("Could not save zones.yml: " + e.getMessage());
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        String name = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : null;
        switch (sub) {
            case "wand", "pos1", "pos2", "create" -> {
                if (!(sender instanceof Player p)) { say(sender, "&cRun this in game."); return true; }
                if (sub.equals("wand")) {
                    ItemStack axe = new ItemStack(Material.GOLDEN_AXE);
                    ItemMeta meta = axe.getItemMeta();
                    meta.setDisplayName(ChatColor.GREEN + "CombatZones Wand");
                    meta.getPersistentDataContainer().set(wandKey, PersistentDataType.BYTE, (byte) 1);
                    axe.setItemMeta(meta);
                    p.getInventory().addItem(axe);
                    say(p, "&aLeft-click one corner, right-click the opposite corner.");
                } else if (sub.equals("create")) {
                    Location[] s = selections.get(p.getUniqueId());
                    if (name == null || !name.matches("[a-z0-9_-]+")) say(p, "&cUsage: /cz create <name> (letters, numbers, _ -)");
                    else if (s == null || s[0] == null || s[1] == null) say(p, "&cSelect both corners first.");
                    else if (s[0].getWorld() != s[1].getWorld()) say(p, "&cBoth corners must be in the same world.");
                    else {
                        zones.put(name, new Zone(name, s[0].getWorld().getName(),
                                Math.min(s[0].getBlockX(), s[1].getBlockX()), Math.min(s[0].getBlockZ(), s[1].getBlockZ()),
                                Math.max(s[0].getBlockX(), s[1].getBlockX()), Math.max(s[0].getBlockZ(), s[1].getBlockZ())));
                        saveZones();
                        say(p, "&aZone '" + name + "' saved, bottom of the world to the sky.");
                    }
                } else select(p, sub.equals("pos1") ? 0 : 1, p.getLocation());
            }
            case "delete" -> {
                if (name != null && zones.remove(name) != null) { saveZones(); say(sender, "&aDeleted " + name); }
                else say(sender, "&cNo such zone.");
            }
            case "list" -> {
                if (zones.isEmpty()) say(sender, "&7No zones yet.");
                for (Zone z : zones.values()) say(sender, "&a" + z.name() + " &7" + z.world() + " (" + z.minX() + ", " + z.minZ() + ") to (" + z.maxX() + ", " + z.maxZ() + ")");
            }
            case "reload" -> {
                reloadConfig();
                loadZones();
                combat.hook();
                say(sender, "&aReloaded. Combat sources: " + combat.describe());
            }
            default -> say(sender, "&e/cz wand | pos1 | pos2 | create <name> | delete <name> | list | reload");
        }
        return true;
    }
}
