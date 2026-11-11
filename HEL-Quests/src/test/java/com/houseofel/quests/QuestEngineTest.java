package com.houseofel.quests;

import com.houseofel.quests.engine.QuestEngine;
import com.houseofel.quests.engine.TalkOutcome;
import com.houseofel.quests.model.QuestDefinition;
import com.houseofel.quests.state.QuestProgress;
import com.houseofel.quests.state.QuestProgress.Status;
import com.houseofel.quests.state.QuestStateStore;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class QuestEngineTest {

    private static final UUID PLAYER = UUID.fromString("00000000-0000-0000-0009-01f2a3b4c5d6");

    private static final String TWO_STEP = """
            id: two_step
            giver: someone
            dialogue: ["Hi"]
            steps:
              - type: deliver
                item: oak_log
                amount: 3
                prompt: "Logs please"
              - type: talk
                prompt: "Come back and tell me"
            completion: ["Thanks"]
            rewards:
              - item: diamond
                amount: 1
            """;

    @Test
    void sampleQuestEndToEnd(@TempDir Path dir) throws Exception {
        QuestDefinition q = QuestLoaderTest.sample();
        QuestStateStore store = new QuestStateStore(dir);
        QuestEngine engine = new QuestEngine(store);
        FakeBag bag = new FakeBag();

        assertInstanceOf(TalkOutcome.Offer.class, engine.talk(PLAYER, q, bag));
        assertTrue(engine.accept(PLAYER, q));
        assertEquals(QuestProgress.active(0), store.get(PLAYER, q.id()));

        bag.with(Material.OAK_LOG, 1);
        TalkOutcome.Pending p = assertInstanceOf(TalkOutcome.Pending.class, engine.talk(PLAYER, q, bag));
        assertEquals(1, p.have());
        assertEquals(1, bag.count(Material.OAK_LOG), "nothing taken while short");

        bag.with(Material.OAK_LOG, 4); // 5 total
        assertInstanceOf(TalkOutcome.Completed.class, engine.talk(PLAYER, q, bag));
        assertEquals(2, bag.count(Material.OAK_LOG), "exactly 3 taken");
        assertEquals(1, bag.count(Material.DIAMOND));
        assertEquals(Status.REWARD_CLAIMED, store.get(PLAYER, q.id()).status());

        assertInstanceOf(TalkOutcome.AlreadyDone.class, engine.talk(PLAYER, q, bag));
    }

    @Test
    void stepsProgressInOrder(@TempDir Path dir) throws Exception {
        QuestDefinition q = QuestLoaderTest.parse("t.yml", TWO_STEP);
        QuestStateStore store = new QuestStateStore(dir);
        QuestEngine engine = new QuestEngine(store);
        FakeBag bag = new FakeBag().with(Material.OAK_LOG, 3);

        engine.accept(PLAYER, q);
        TalkOutcome.Advanced a = assertInstanceOf(TalkOutcome.Advanced.class, engine.talk(PLAYER, q, bag));
        assertEquals("Come back and tell me", a.next().prompt());
        assertEquals(QuestProgress.active(1), store.get(PLAYER, q.id()));
        assertEquals(0, bag.count(Material.OAK_LOG));
        assertEquals(0, bag.giveCalls, "no reward before the last step");

        // Restart between steps: progress is kept.
        QuestEngine afterRestart = new QuestEngine(new QuestStateStore(dir));
        assertInstanceOf(TalkOutcome.Completed.class, afterRestart.talk(PLAYER, q, bag));
        assertEquals(1, bag.giveCalls);
    }

    @Test
    void rewardIsGrantedExactlyOnce(@TempDir Path dir) throws Exception {
        QuestDefinition q = QuestLoaderTest.sample();
        QuestEngine engine = new QuestEngine(new QuestStateStore(dir));
        FakeBag bag = new FakeBag().with(Material.OAK_LOG, 64);

        engine.accept(PLAYER, q);
        engine.talk(PLAYER, q, bag);
        for (int i = 0; i < 5; i++) {
            assertInstanceOf(TalkOutcome.AlreadyDone.class, engine.talk(PLAYER, q, bag));
        }
        // A stale "Accept" button clicked after finishing must not restart the quest.
        assertFalse(engine.accept(PLAYER, q));
        // Nor after a restart.
        QuestEngine afterRestart = new QuestEngine(new QuestStateStore(dir));
        assertInstanceOf(TalkOutcome.AlreadyDone.class, afterRestart.talk(PLAYER, q, bag));
        assertFalse(afterRestart.accept(PLAYER, q));

        assertEquals(1, bag.giveCalls);
        assertEquals(1, bag.count(Material.DIAMOND));
        assertEquals(61, bag.count(Material.OAK_LOG), "logs taken once only");
    }

    @Test
    void completedButUnpaidIsPaidOnceOnNextTalk(@TempDir Path dir) throws Exception {
        QuestDefinition q = QuestLoaderTest.sample();
        QuestStateStore store = new QuestStateStore(dir);
        store.set(PLAYER, q.id(), QuestProgress.completed()); // e.g. server stopped mid-way
        QuestEngine engine = new QuestEngine(new QuestStateStore(dir));
        FakeBag bag = new FakeBag();

        assertInstanceOf(TalkOutcome.Completed.class, engine.talk(PLAYER, q, bag));
        assertInstanceOf(TalkOutcome.AlreadyDone.class, engine.talk(PLAYER, q, bag));
        assertEquals(1, bag.giveCalls);
    }

    @Test
    void doubleAcceptIsIgnored(@TempDir Path dir) throws Exception {
        QuestDefinition q = QuestLoaderTest.parse("t.yml", TWO_STEP);
        QuestStateStore store = new QuestStateStore(dir);
        QuestEngine engine = new QuestEngine(store);
        engine.accept(PLAYER, q);
        engine.talk(PLAYER, q, new FakeBag().with(Material.OAK_LOG, 3)); // now on step 2
        assertFalse(engine.accept(PLAYER, q), "re-accept must not rewind progress");
        assertEquals(QuestProgress.active(1), store.get(PLAYER, q.id()));
    }

    @Test
    void resetLetsTheQuestBeOfferedAgain(@TempDir Path dir) throws Exception {
        QuestDefinition q = QuestLoaderTest.sample();
        QuestStateStore store = new QuestStateStore(dir);
        QuestEngine engine = new QuestEngine(store);
        store.set(PLAYER, q.id(), QuestProgress.claimed());
        store.reset(PLAYER, q.id());
        assertInstanceOf(TalkOutcome.Offer.class, engine.talk(PLAYER, q, new FakeBag()));
    }

    @Test
    void pickPrefersUnfinishedQuests(@TempDir Path dir) throws Exception {
        QuestDefinition first = QuestLoaderTest.sample();
        QuestDefinition second = QuestLoaderTest.parse("t.yml", TWO_STEP);
        QuestStateStore store = new QuestStateStore(dir);
        QuestEngine engine = new QuestEngine(store);
        assertSame(first, engine.pick(PLAYER, List.of(first, second)));
        store.set(PLAYER, first.id(), QuestProgress.claimed());
        assertSame(second, engine.pick(PLAYER, List.of(first, second)));
        store.set(PLAYER, second.id(), QuestProgress.claimed());
        assertSame(second, engine.pick(PLAYER, List.of(first, second)));
    }
}
