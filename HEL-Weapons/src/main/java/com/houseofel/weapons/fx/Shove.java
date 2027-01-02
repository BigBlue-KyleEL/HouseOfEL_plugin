package com.houseofel.weapons.fx;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Optional;

/**
 * A push that ADDS to the speed a Java player has on his own screen. {@code setVelocity} replaces it, and the server does not know
 * a walking player's speed: that is what stopped ducky in the air (2027-01-02). The game has exactly one message that adds, the
 * explosion's knockback; this sends one without blocks, sound, and with its one particle a thousand blocks below.
 * The API has no way to it, so it is looked up once; on a server version where that fails {@link #add} says no.
 */
public final class Shove {
    private static boolean looked;
    private static Constructor<?> make;
    private static Object particle, sound, nothing;
    private static Class<?> vec;
    private static Method handle, send;
    private static Field connection;

    private Shove() {
    }

    private static Object constant(ClassLoader l, String type, String name) throws ReflectiveOperationException {
        return Class.forName(type, true, l).getField(name).get(null);
    }

    private static boolean ready(Player p) {
        if (looked) return make != null;
        looked = true;
        try {
            handle = p.getClass().getMethod("getHandle");
            Object h = handle.invoke(p);
            ClassLoader l = h.getClass().getClassLoader();
            vec = Class.forName("net.minecraft.world.phys.Vec3", true, l);
            connection = h.getClass().getField("connection");
            send = connection.getType().getMethod("send", Class.forName("net.minecraft.network.protocol.Packet", true, l));
            particle = constant(l, "net.minecraft.core.particles.ParticleTypes", "ASH");
            Object empty = constant(l, "net.minecraft.sounds.SoundEvents", "EMPTY"), sounds = constant(l, "net.minecraft.core.registries.BuiltInRegistries", "SOUND_EVENT");
            sound = Class.forName("net.minecraft.core.Registry", true, l).getMethod("wrapAsHolder", Object.class).invoke(sounds, empty);
            nothing = Class.forName("net.minecraft.util.random.WeightedList", true, l).getMethod("of").invoke(null);
            for (Constructor<?> c : Class.forName("net.minecraft.network.protocol.game.ClientboundExplodePacket", true, l).getConstructors()) {
                if (c.getParameterCount() >= 7) make = c;
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError x) {
            make = null;
        }
        return make != null;
    }

    /**
     * Takes back "tell him his speed" (the game sets it with every hit he takes). Cancelling its event is not enough: it then asks
     * again every tick until somebody lets it. @return false = not possible here
     */
    public static boolean untold(Player p) {
        try {
            Object h = p.getClass().getMethod("getHandle").invoke(p);
            h.getClass().getField("syncVelocity").setBoolean(h, false);
            return true;
        } catch (ReflectiveOperationException | RuntimeException x) {
            return false;
        }
    }

    /** @return false = this server has no such message (any more): use setVelocity */
    public static boolean add(Player p, Vector push) {
        if (!ready(p)) return false;
        try {
            Constructor<?> v3 = vec.getConstructor(double.class, double.class, double.class);
            Location l = p.getLocation();
            Object at = v3.newInstance(l.getX(), l.getY() - 1000, l.getZ()), by = v3.newInstance(push.getX(), push.getY(), push.getZ());
            Object packet = make.getParameterCount() == 7 ? make.newInstance(at, 0f, 0, Optional.of(by), particle, sound, nothing)
                    : make.newInstance(at, 0f, 0, Optional.of(by), particle, sound, nothing, false);
            send.invoke(connection.get(handle.invoke(p)), packet);
            return true;
        } catch (ReflectiveOperationException | RuntimeException x) {
            make = null;
            return false;
        }
    }
}
