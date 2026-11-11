package com.houseofel.quests.engine;

import com.houseofel.quests.model.QuestDefinition;
import com.houseofel.quests.model.QuestStep;

/** What happened when a player talked to a quest giver; the UI turns this into a screen. */
public sealed interface TalkOutcome {

    QuestDefinition quest();

    /** Not started: show the dialogue with accept/decline. */
    record Offer(QuestDefinition quest) implements TalkOutcome {}

    /** Active, current step not done yet. {@code have} is how many of a deliver item they carry. */
    record Pending(QuestDefinition quest, QuestStep step, int have) implements TalkOutcome {}

    /** A step was just finished and the quest moved on to {@code next}. */
    record Advanced(QuestDefinition quest, QuestStep next) implements TalkOutcome {}

    /** The last step was just finished and the reward handed over (this happens once). */
    record Completed(QuestDefinition quest) implements TalkOutcome {}

    /** Reward already claimed earlier: show the short "already done" line. */
    record AlreadyDone(QuestDefinition quest) implements TalkOutcome {}
}
