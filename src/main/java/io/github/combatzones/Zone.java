package io.github.combatzones;

import org.bukkit.Location;

/** A rectangle on X/Z. It covers the full world height, so Y is never checked. */
public record Zone(String name, String world, int minX, int minZ, int maxX, int maxZ) {
    public boolean contains(String w, int x, int z) {
        return world.equals(w) && x >= minX && x <= maxX && z >= minZ && z <= maxZ;
    }

    public boolean contains(Location l) {
        return l.getWorld() != null && contains(l.getWorld().getName(), l.getBlockX(), l.getBlockZ());
    }

    public boolean isEdge(int x, int z) {
        return x == minX || x == maxX || z == minZ || z == maxZ;
    }
}
