package com.houseofel.quests;

import com.houseofel.core.HELCore;
import com.houseofel.quests.engine.QuestBook;
import com.houseofel.quests.engine.QuestEngine;
import com.houseofel.quests.gui.BedrockQuestForm;
import com.houseofel.quests.gui.JavaQuestDialog;
import com.houseofel.quests.model.QuestLoader;
import com.houseofel.quests.state.QuestStateStore;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.java.JavaPlugin;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * HEL-Quests: data-driven quests. Quest files in {@code quests/}, giver → NPC binding in
 * config.yml, per-player state in {@code players/<uuid>.yml}. Owns {@code /hel quest}.
 */
public final class HELQuests extends JavaPlugin {

    record ReloadReport(int loaded, List<String> errors, List<String> warnings) {}

    private volatile QuestBook book = new QuestBook(Map.of(), Map.of());
    private QuestStateStore store;
    private HELCore core;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        Path questDir = getDataFolder().toPath().resolve("quests");
        if (!Files.isDirectory(questDir)) {
            // First run only: ship the sample. Deleting it later is respected.
            saveResource("quests/first_errand.yml", false);
        }
        store = new QuestStateStore(getDataFolder().toPath().resolve("players"));
        reload();

        core = (HELCore) getServer().getPluginManager().getPlugin("HEL-Core");
        QuestEngine engine = new QuestEngine(store);
        getServer().getPluginManager().registerEvents(new QuestNpcListener(this, engine,
                () -> core == null ? null : core.getCapabilityService(),
                new JavaQuestDialog(this), new BedrockQuestForm(this)), this);
        if (core != null) core.registerSubcommand("quest", new QuestCommand(this));
        getLogger().info("HEL-Quests enabled with " + book.quests().size() + " quest(s).");
    }

    @Override
    public void onDisable() {
        if (core != null) core.unregisterSubcommand("quest");
    }

    /** Re-reads config.yml and every quest file. Bad files are rejected and logged; the rest load. */
    ReloadReport reload() {
        reloadConfig();
        QuestLoader.Result result = QuestLoader.loadDirectory(getDataFolder().toPath().resolve("quests"));
        Map<String, Integer> givers = new LinkedHashMap<>();
        ConfigurationSection sec = getConfig().getConfigurationSection("givers");
        if (sec != null) {
            for (String key : sec.getKeys(false)) givers.put(key, sec.getInt(key, -1));
        }
        QuestBook next = new QuestBook(result.quests(), givers);
        book = next;
        for (String e : result.errors()) getLogger().severe("Rejected quest file - " + e);
        for (String w : next.warnings()) getLogger().warning(w);
        return new ReloadReport(next.quests().size(), result.errors(), next.warnings());
    }

    QuestBook book() {
        return book;
    }

    QuestStateStore store() {
        return store;
    }
}
