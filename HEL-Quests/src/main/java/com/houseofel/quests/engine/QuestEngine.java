package com.houseofel.quests.engine;

import com.houseofel.quests.model.QuestDefinition;
import com.houseofel.quests.model.QuestStep;
import com.houseofel.quests.state.QuestProgress;
import com.houseofel.quests.state.QuestProgress.Status;
import com.houseofel.quests.state.QuestStateStore;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

/**
 * Quest rules, with no Bukkit server needed: talking to a giver, accepting, step progression
 * and the one-time reward. Must be called on one thread (the server main thread).
 *
 * <p>Reward safety: the REWARD_CLAIMED state is written to disk <em>before</em> the items are
 * handed over. If the save fails, nothing is given. So a crash, a stale dialog button, or
 * talking again can never pay out twice; the worst case is a crash in the instant between
 * saving and giving, which an admin can fix by hand.
 */
public final class QuestEngine {

    private final QuestStateStore store;

    public QuestEngine(QuestStateStore store) {
        this.store = store;
    }

    /**
     * Picks which of a giver's quests this talk is about: the first one the player hasn't
     * finished, or (all finished) the last one, so they hear its "already done" line.
     */
    public QuestDefinition pick(UUID player, List<QuestDefinition> questsOfGiver) throws IOException {
        if (questsOfGiver.isEmpty()) return null;
        for (QuestDefinition q : questsOfGiver) {
            if (store.get(player, q.id()).status() != Status.REWARD_CLAIMED) return q;
        }
        return questsOfGiver.getLast();
    }

    public TalkOutcome talk(UUID player, QuestDefinition quest, ItemBag bag) throws IOException {
        QuestProgress p = store.get(player, quest.id());
        switch (p.status()) {
            case NOT_STARTED:
                return new TalkOutcome.Offer(quest);
            case REWARD_CLAIMED:
                return new TalkOutcome.AlreadyDone(quest);
            case COMPLETED:
                // Finished but the reward never went out (e.g. server stopped in between).
                claimReward(player, quest, bag);
                return new TalkOutcome.Completed(quest);
            case ACTIVE:
            default:
                break;
        }

        int index = Math.clamp(p.step(), 0, quest.steps().size() - 1);
        QuestStep step = quest.steps().get(index);
        QuestStep.Deliver delivery = null;
        if (step instanceof QuestStep.Deliver d) {
            int have = bag.count(d.item());
            if (have < d.amount()) return new TalkOutcome.Pending(quest, step, have);
            delivery = d;
        }

        // Save the step change first, then take the items: a failed save leaves the
        // player's items untouched instead of eating them.
        int next = index + 1;
        boolean last = next >= quest.steps().size();
        store.set(player, quest.id(), last ? QuestProgress.completed() : QuestProgress.active(next));
        if (delivery != null) bag.take(delivery.item(), delivery.amount());
        if (!last) return new TalkOutcome.Advanced(quest, quest.steps().get(next));
        claimReward(player, quest, bag);
        return new TalkOutcome.Completed(quest);
    }

    /** Accept button. Returns false (and changes nothing) unless the quest is still NOT_STARTED. */
    public boolean accept(UUID player, QuestDefinition quest) throws IOException {
        if (store.get(player, quest.id()).status() != Status.NOT_STARTED) return false;
        store.set(player, quest.id(), QuestProgress.active(0));
        return true;
    }

    private void claimReward(UUID player, QuestDefinition quest, ItemBag bag) throws IOException {
        if (store.get(player, quest.id()).status() != Status.COMPLETED) return;
        store.set(player, quest.id(), QuestProgress.claimed());
        if (!quest.rewards().isEmpty()) bag.give(quest.rewards());
    }
}
