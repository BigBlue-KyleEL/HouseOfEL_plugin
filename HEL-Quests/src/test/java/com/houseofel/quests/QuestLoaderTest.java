package com.houseofel.quests;

import com.houseofel.quests.model.QuestDefinition;
import com.houseofel.quests.model.QuestLoadException;
import com.houseofel.quests.model.QuestLoader;
import com.houseofel.quests.model.QuestStep;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class QuestLoaderTest {

    /**
     * Material#isItem needs a live server's registries, so tests stand in a small list of
     * well-known non-items; on the server the real Material#isItem is used.
     */
    static final Predicate<Material> IS_ITEM = m -> !Set.of(Material.AIR, Material.WATER, Material.LAVA,
            Material.FIRE, Material.CAVE_AIR).contains(m);

    static QuestDefinition parse(String file, String yaml) throws QuestLoadException {
        return QuestLoader.parse(file, yaml, IS_ITEM);
    }

    static String sampleYaml() throws IOException {
        try (InputStream in = QuestLoaderTest.class.getResourceAsStream("/quests/first_errand.yml")) {
            assertNotNull(in, "sample quest missing from resources");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    static QuestDefinition sample() throws Exception {
        return parse("first_errand.yml", sampleYaml());
    }

    private static final String MINIMAL = """
            id: test_quest
            giver: someone
            dialogue: ["Hi"]
            steps:
              - type: deliver
                item: oak_log
                amount: 3
                prompt: "Logs please"
            completion: ["Thanks"]
            """;

    @Test
    void shippedSampleQuestLoads() throws Exception {
        QuestDefinition q = sample();
        assertEquals("first_errand", q.id());
        assertEquals("errand_giver", q.giver());
        assertEquals(1, q.steps().size());
        QuestStep.Deliver d = assertInstanceOf(QuestStep.Deliver.class, q.steps().getFirst());
        assertEquals(Material.OAK_LOG, d.item());
        assertEquals(3, d.amount());
        assertEquals(1, q.rewards().size());
        assertEquals(Material.DIAMOND, q.rewards().getFirst().item());
        assertEquals(1, q.rewards().getFirst().amount());
        assertFalse(q.alreadyDone().isBlank());
    }

    @Test
    void minimalQuestGetsDefaults() throws Exception {
        QuestDefinition q = parse("t.yml", MINIMAL);
        assertEquals("Accept", q.acceptLabel());
        assertEquals("Decline", q.declineLabel());
        assertTrue(q.rewards().isEmpty());
    }

    private static String reject(String yaml) {
        return assertThrows(QuestLoadException.class, () -> parse("bad.yml", yaml)).getMessage();
    }

    @Test
    void missingIdIsRejectedClearly() {
        String msg = reject(MINIMAL.replace("id: test_quest\n", ""));
        assertEquals("bad.yml: missing required field 'id'", msg);
    }

    @Test
    void unknownItemIsRejectedClearly() {
        String msg = reject(MINIMAL.replace("item: oak_log", "item: oak_lgo"));
        assertEquals("bad.yml: 'steps[0].item' = 'oak_lgo' is not a Minecraft item", msg);
    }

    @Test
    void nonItemBlockIsRejected() {
        assertTrue(reject(MINIMAL.replace("item: oak_log", "item: water")).contains("not a Minecraft item"));
    }

    @Test
    void badAmountIsRejectedClearly() {
        assertEquals("bad.yml: 'steps[0].amount' must be a whole number above 0 (got -2)",
                reject(MINIMAL.replace("amount: 3", "amount: -2")));
        assertTrue(reject(MINIMAL.replace("amount: 3", "amount: lots")).contains("steps[0].amount"));
    }

    @Test
    void unknownStepTypeIsRejectedClearly() {
        assertEquals("bad.yml: steps[0].type 'fetch' is not a known step type (use deliver or talk)",
                reject(MINIMAL.replace("type: deliver", "type: fetch")));
    }

    @Test
    void emptyStepsAndBadIdAreRejected() {
        assertTrue(reject(MINIMAL.substring(0, MINIMAL.indexOf("steps:")) + "steps: []\ncompletion: [x]\n")
                .contains("'steps' needs at least one entry"));
        assertTrue(reject(MINIMAL.replace("id: test_quest", "id: Test Quest")).contains("lowercase"));
    }

    @Test
    void brokenYamlIsRejectedClearly() {
        String msg = reject("id: x\n  steps: [oops\n");
        assertTrue(msg.startsWith("bad.yml: not valid YAML"), msg);
    }

    @Test
    void directoryLoadSkipsBadFilesAndKeepsGoodOnes(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("a_good.yml"), MINIMAL);
        Files.writeString(dir.resolve("b_bad.yml"), MINIMAL.replace("id: test_quest", "id: other")
                .replace("amount: 3", "amount: 0"));
        Files.writeString(dir.resolve("c_dupe.yml"), MINIMAL);
        Files.writeString(dir.resolve("notes.txt"), "ignored");

        QuestLoader.Result r = QuestLoader.loadDirectory(dir, IS_ITEM);
        assertEquals(1, r.quests().size());
        assertTrue(r.quests().containsKey("test_quest"));
        assertEquals(2, r.errors().size(), r.errors().toString());
        assertTrue(r.errors().get(0).startsWith("b_bad.yml:"));
        assertEquals("c_dupe.yml: id 'test_quest' is already used by a_good.yml", r.errors().get(1));
    }
}
