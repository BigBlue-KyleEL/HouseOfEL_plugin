package com.houseofel.weapons.engine;

/** What a weapon's sweep may run into. Only HOSTILE and NEUTRAL (plus PASSIVE when configured) can be hit. */
public enum TargetKind {
    HOSTILE, NEUTRAL, PASSIVE, PLAYER, TAMED, VILLAGER, WANDERING_TRADER, ARMOR_STAND, NPC, OTHER;

    /**
     * Order matters: Citizens NPCs (Helper NPCs included) are often player entities, so NPC comes first; a tamed wolf
     * is "neutral" by type but TAMED wins. {@code protectedTag} = the entity carries the "never hit me" scoreboard tag.
     */
    public static TargetKind classify(boolean npc, boolean player, boolean armorStand, boolean villager,
                                      boolean wanderingTrader, boolean tamed, boolean protectedTag, boolean enemy,
                                      boolean neutralType, boolean mob) {
        if (npc || protectedTag) return NPC;
        if (player) return PLAYER;
        if (armorStand) return ARMOR_STAND;
        if (villager) return VILLAGER;
        if (wanderingTrader) return WANDERING_TRADER;
        if (tamed) return TAMED;
        if (enemy) return HOSTILE;
        if (neutralType) return NEUTRAL;
        if (mob) return PASSIVE;
        return OTHER;
    }

    public boolean hittable(boolean includePassive) {
        return this == HOSTILE || this == NEUTRAL || (includePassive && this == PASSIVE);
    }
}
