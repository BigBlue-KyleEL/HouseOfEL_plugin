package com.houseofel.travel.logic;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Waystone teleports held back while the client plays its GTP swoop, plus the client's "bypass my next teleport"
 * windows. Pure bookkeeping (no Bukkit), mirroring GtaLikeTeleportServer: ids count up from 1, one pending trip per
 * player, an entry times out once its age exceeds the ack timeout, a bypass lasts {@link GtpProtocol#BYPASS_TICKS}.
 * Single-threaded: call it from the server thread only.
 *
 * @param <T> what is delivered later (the target location)
 */
public final class PendingTeleports<T> {

    public record Entry<T>(long id, UUID player, T target) {}

    private static final class Slot<T> {
        final Entry<T> entry;
        int age;

        Slot(Entry<T> entry) { this.entry = entry; }
    }

    private long nextId = 1;
    private final Map<Long, Slot<T>> byId = new HashMap<>();
    private final Map<UUID, Long> byPlayer = new HashMap<>();
    private final Map<UUID, Integer> bypass = new HashMap<>();

    /**
     * Holds a new trip for this player. A trip they already had waiting is dropped (a second waystone use replaces
     * the first: the newest destination wins, and the old id's ack becomes a no-op).
     */
    public Entry<T> start(UUID player, T target) {
        remove(player);
        Entry<T> e = new Entry<>(nextId++, player, target);
        byId.put(e.id(), new Slot<>(e));
        byPlayer.put(player, e.id());
        return e;
    }

    /** The client acknowledged: returns the entry to deliver, or null if the id is unknown or not this player's. */
    public Entry<T> ack(UUID player, long id) {
        Slot<T> s = byId.get(id);
        if (s == null || !s.entry.player().equals(player)) return null;
        byId.remove(id);
        byPlayer.remove(player);
        return s.entry;
    }

    /** Drops this player's waiting trip without delivering it (quit, death, world change). */
    public Entry<T> remove(UUID player) {
        Long id = byPlayer.remove(player);
        if (id == null) return null;
        Slot<T> s = byId.remove(id);
        return s == null ? null : s.entry;
    }

    public Entry<T> pending(UUID player) {
        Long id = byPlayer.get(player);
        Slot<T> s = id == null ? null : byId.get(id);
        return s == null ? null : s.entry;
    }

    public boolean isPending(UUID player) {
        return byPlayer.containsKey(player);
    }

    public int size() {
        return byId.size();
    }

    public List<Entry<T>> all() {
        List<Entry<T>> out = new ArrayList<>();
        for (Slot<T> s : byId.values()) out.add(s.entry);
        return out;
    }

    /** The client asked us not to wrap its next teleport. */
    public void bypass(UUID player) {
        bypass.put(player, GtpProtocol.BYPASS_TICKS);
    }

    /** Uses up a bypass window: true if one was open. */
    public boolean consumeBypass(UUID player) {
        Integer left = bypass.remove(player);
        return left != null && left > 0;
    }

    public void clearBypass(UUID player) {
        bypass.remove(player);
    }

    /**
     * One server tick: ages bypass windows and pending trips.
     *
     * @return the trips whose ack never came in time (already removed); deliver them anyway
     */
    public List<Entry<T>> tick(int ackTimeoutTicks) {
        for (Iterator<Map.Entry<UUID, Integer>> it = bypass.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Integer> b = it.next();
            int left = b.getValue() - 1;
            if (left <= 0) it.remove();
            else b.setValue(left);
        }
        List<Entry<T>> expired = new ArrayList<>();
        for (Iterator<Slot<T>> it = byId.values().iterator(); it.hasNext(); ) {
            Slot<T> s = it.next();
            if (++s.age > ackTimeoutTicks) {
                it.remove();
                byPlayer.remove(s.entry.player());
                expired.add(s.entry);
            }
        }
        return expired;
    }
}
