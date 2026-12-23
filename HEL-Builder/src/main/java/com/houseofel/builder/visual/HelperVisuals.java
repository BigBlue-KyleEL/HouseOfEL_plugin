package com.houseofel.builder.visual;

import net.citizensnpcs.api.npc.NPC;
import org.bukkit.Location;

/** Visual hooks; the disabled implementation does nothing and never holds anyone. */
public interface HelperVisuals extends AutoCloseable {
    HelperVisuals NONE = new HelperVisuals() {};
    default void levelUp(NPC npc) {}
    default void placed(NPC npc) {}
    /** The job started working on something within reach. */
    default void working(NPC npc) {}
    /** Called right before a job sends the Helper off: he stops once within {@code reach} of {@code point}. */
    default void heading(NPC npc, Location point, double reach) {}
    /** He is celebrating a level: the job does nothing at all until this is false again. */
    default boolean holding(NPC npc) { return false; }
    /** Ends a celebration at once (paused, cancelled, summoned). */
    default void release(NPC npc) {}
    default void close() {}
}
