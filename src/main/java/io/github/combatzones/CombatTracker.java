package io.github.combatzones;

import java.lang.reflect.Method;
import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/** Asks every installed combat plugin (via reflection, so none is required) plus a built-in timer. */
public class CombatTracker {
    private interface Provider { boolean inCombat(Player p) throws Exception; }

    private final CombatZones plugin;
    private final Map<String, Provider> providers = new LinkedHashMap<>();
    private final Map<UUID, Long> tags = new HashMap<>();
    private final Set<String> warned = new HashSet<>();
    private boolean builtIn;

    public CombatTracker(CombatZones plugin) { this.plugin = plugin; }

    public void hook() {
        providers.clear();
        warned.clear();
        add("CombatLogX", pl -> {
            Class<?> api = load(pl, "com.github.sirblobman.combatlogx.api.ICombatLogX");
            Class<?> mgr = load(pl, "com.github.sirblobman.combatlogx.api.manager.ICombatManager");
            Method getManager = api.getMethod("getCombatManager");
            Method check = mgr.getMethod("isInCombat", Player.class);
            return p -> (boolean) check.invoke(getManager.invoke(pl), p);
        });
        add("PvPManager", pl -> {
            Class<?> cp = load(pl, "me.chancesd.pvpmanager.player.CombatPlayer");
            Method get = cp.getMethod("get", Player.class);
            Method check = cp.getMethod("isInCombat");
            return p -> (boolean) check.invoke(get.invoke(null, p));
        });
        add("DeluxeCombat", pl -> {
            Class<?> api = load(pl, "nl.marido.deluxecombat.api.DeluxeCombatAPI");
            Object instance = api.getConstructor().newInstance();
            Method check = api.getMethod("isInCombat", Player.class);
            return p -> (boolean) check.invoke(instance, p);
        });
        boolean dedicated = !providers.isEmpty();
        add("CMI", pl -> {
            Class<?> user = load(pl, "com.Zrips.CMI.Containers.CMIUser");
            Method get = user.getMethod("getUser", Player.class);
            Method check = user.getMethod("isInCombatWithPlayer");
            return p -> {
                Object u = get.invoke(null, p);
                return u != null && (boolean) check.invoke(u);
            };
        });
        String mode = plugin.getConfig().getString("built-in-tagger", "auto");
        builtIn = mode.equalsIgnoreCase("true") || (mode.equalsIgnoreCase("auto") && !dedicated);
        plugin.getLogger().info("Combat sources: " + describe());
    }

    private interface Factory { Provider create(Plugin pl) throws Exception; }

    private void add(String name, Factory factory) {
        Plugin pl = Bukkit.getPluginManager().getPlugin(name);
        if (pl == null || !pl.isEnabled()) return;
        try {
            providers.put(name, factory.create(pl));
        } catch (Exception | LinkageError e) {
            plugin.getLogger().warning("Could not hook " + name + ": " + e);
        }
    }

    private static Class<?> load(Plugin pl, String name) throws ClassNotFoundException {
        return Class.forName(name, true, pl.getClass().getClassLoader());
    }

    public String describe() {
        List<String> names = new ArrayList<>(providers.keySet());
        if (builtIn) names.add("built-in");
        return names.isEmpty() ? "NONE" : String.join(", ", names);
    }

    public boolean usesBuiltIn() { return builtIn; }

    public void tag(Player p) {
        long seconds = plugin.getConfig().getLong("built-in-seconds", 15);
        tags.put(p.getUniqueId(), System.currentTimeMillis() + seconds * 1000);
    }

    public void untag(Player p) { tags.remove(p.getUniqueId()); }

    public boolean inCombat(Player p) {
        if (p.hasPermission("combatzones.bypass")) return false;
        if (builtIn && tags.getOrDefault(p.getUniqueId(), 0L) > System.currentTimeMillis()) return true;
        for (Map.Entry<String, Provider> e : providers.entrySet()) {
            try {
                if (e.getValue().inCombat(p)) return true;
            } catch (Exception | LinkageError ex) {
                if (warned.add(e.getKey())) plugin.getLogger().warning(e.getKey() + " check failed: " + ex);
            }
        }
        return false;
    }
}
