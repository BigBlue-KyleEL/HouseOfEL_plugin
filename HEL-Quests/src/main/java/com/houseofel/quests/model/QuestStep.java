package com.houseofel.quests.model;

import org.bukkit.Material;

/** One ordered step of a quest. */
public sealed interface QuestStep {

    /** What the giver says while this is the current step. */
    String prompt();

    /** Bring {@code amount} of {@code item} back to the giver; taken from the player on turn-in. */
    record Deliver(Material item, int amount, String prompt) implements QuestStep {}

    /** Just come back and talk to the giver. */
    record Talk(String prompt) implements QuestStep {}
}
