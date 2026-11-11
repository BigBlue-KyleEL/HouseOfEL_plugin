package com.houseofel.quests.gui;

import org.bukkit.entity.Player;

import java.util.List;

/**
 * The two screens a quest giver needs. {@link JavaQuestDialog} (native Paper Dialog) and
 * {@link BedrockQuestForm} (Floodgate form) implement the same thing, the same split as
 * HEL-Builder's JavaJobDialog / BedrockJobForm.
 *
 * <p>Callbacks always run on the server main thread and only if the player is still online.
 */
public interface QuestScreens {

    /** Dialogue lines with two choices. Closing the screen counts as neither. */
    void showChoice(Player player, String title, List<String> lines, String acceptLabel, String declineLabel,
                    Runnable onAccept, Runnable onDecline);

    /** Lines with a single "Okay". */
    void showLines(Player player, String title, List<String> lines);
}
