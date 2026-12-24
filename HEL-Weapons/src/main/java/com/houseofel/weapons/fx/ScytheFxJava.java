package com.houseofel.weapons.fx;

import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.List;

/** The Java half of {@link ScytheFx}: item displays with the same art, one baked model a tick. */
public interface ScytheFxJava {
    Shown draw(String name, Location at, double scale, int variant, int age);

    interface Shown {
        void viewers(List<Player> now);

        void move(Location at);

        void variant(int value);

        void tick(int age);

        void end();

        /** How many entities it uses right now. */
        int entities();
    }
}
