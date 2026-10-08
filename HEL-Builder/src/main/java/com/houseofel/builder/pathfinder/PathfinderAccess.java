package com.houseofel.builder.pathfinder;

import com.houseofel.builder.choice.GroundworkerL16Choice;
import com.houseofel.builder.choice.GroundworkerL8Choice;
import com.houseofel.builder.choice.MilestoneChoiceRecord;
import com.houseofel.builder.choice.MilestoneChoiceStore;
import com.houseofel.builder.npc.Specialization;
import net.citizensnpcs.api.npc.NPC;

/**
 * Who gets the Pathfinding job: a Groundworker at L16+ whose real level-8 pick is
 * Landscaper and level-16 pick is Pathfinder. Every client's menu (HEL-GUI, Java dialog,
 * Bedrock form) asks here, so the three can't disagree; everyone else never sees it.
 */
public final class PathfinderAccess {

    private PathfinderAccess() {}

    public static boolean isUnlocked(MilestoneChoiceStore choices, NPC npc, Specialization specialization, int level) {
        if (specialization != Specialization.GROUNDWORKER || level < 16) return false;
        MilestoneChoiceRecord l8 = choices.find(npc.getUniqueId(), 8);
        MilestoneChoiceRecord l16 = choices.find(npc.getUniqueId(), 16);
        return isUnlocked(specialization, level, l8 == null ? null : l8.choice(), l16 == null ? null : l16.choice());
    }

    public static boolean isUnlocked(Specialization specialization, int level, String l8Choice, String l16Choice) {
        return specialization == Specialization.GROUNDWORKER && level >= 16
                && GroundworkerL8Choice.LANDSCAPER.name().equals(l8Choice)
                && GroundworkerL16Choice.PATHFINDER.name().equals(l16Choice);
    }
}
