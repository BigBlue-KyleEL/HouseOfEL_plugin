package com.houseofel.quests.model;

import java.util.List;

/**
 * One quest, exactly as read from its YAML file. Immutable; a reload builds new ones.
 *
 * @param giver key into config.yml's {@code givers:} section (which maps it to a Citizens NPC id)
 */
public record QuestDefinition(
        String id,
        String name,
        String giver,
        List<String> dialogue,
        String acceptLabel,
        String declineLabel,
        String onAccept,
        String onDecline,
        List<QuestStep> steps,
        List<String> completion,
        List<RewardItem> rewards,
        String alreadyDone) {

    public QuestDefinition {
        dialogue = List.copyOf(dialogue);
        steps = List.copyOf(steps);
        completion = List.copyOf(completion);
        rewards = List.copyOf(rewards);
    }
}
