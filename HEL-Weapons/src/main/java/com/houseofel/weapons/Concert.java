package com.houseofel.weapons;

import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

/**
 * Hidden feature: <b>Concert</b> (kit 2026-10-11): a Note Bullet that hits a note block plays it, exactly like hitting it
 * by hand (its instrument and pitch), so he can play note-block setups from a distance.
 */
public final class Concert implements NoteBullets.Listener {
    private final boolean enabled;
    private long played;

    public Concert(boolean enabled) {
        this.enabled = enabled;
    }

    @Override
    public boolean hitBlock(Player p, Block b) {
        if (!enabled || !(b.getBlockData() instanceof org.bukkit.block.data.type.NoteBlock d)) return false;
        int id = d.getNote().getId();
        org.bukkit.Sound sound = d.getInstrument().getSound();
        if (sound != null) b.getWorld().playSound(b.getLocation().add(0.5, 0.5, 0.5), sound, 3f, (float) Math.pow(2, (id - 12) / 12.0));
        b.getWorld().spawnParticle(Particle.NOTE, b.getLocation().add(0.5, 1.2, 0.5), 0, id / 24.0, 0, 0, 1);
        played++;
        return true;
    }

    long played() {
        return played;
    }
}
