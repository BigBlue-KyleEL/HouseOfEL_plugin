package com.houseofel.quests.state;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-player quest state, one YAML file per UUID in {@code players/}. Java and Floodgate (Bedrock)
 * players are both keyed by the UUID the server gives them, so nothing Bedrock-specific is needed.
 *
 * <p>Every change is written to disk straight away (temp file + rename, so a crash mid-write
 * can't leave a half-written file). A file that can't be parsed is never overwritten: that
 * player's quests refuse to run until an admin looks at it, because treating it as "empty"
 * would let them redo a quest and collect its reward a second time.
 */
public final class QuestStateStore {

    private final Path dir;
    private final Map<UUID, Map<String, QuestProgress>> cache = new ConcurrentHashMap<>();

    public QuestStateStore(Path dir) {
        this.dir = dir;
    }

    public QuestProgress get(UUID player, String questId) throws IOException {
        return load(player).getOrDefault(questId, QuestProgress.NOT_STARTED);
    }

    /** All recorded quests for this player (quests never touched are absent = NOT_STARTED). */
    public Map<String, QuestProgress> all(UUID player) throws IOException {
        return Map.copyOf(load(player));
    }

    public void set(UUID player, String questId, QuestProgress progress) throws IOException {
        Map<String, QuestProgress> current = load(player);
        Map<String, QuestProgress> next = new LinkedHashMap<>(current);
        if (progress.status() == QuestProgress.Status.NOT_STARTED) next.remove(questId);
        else next.put(questId, progress);
        write(player, next);
        cache.put(player, next);
    }

    /** Back to NOT_STARTED (admin reset for testing). */
    public void reset(UUID player, String questId) throws IOException {
        set(player, questId, QuestProgress.NOT_STARTED);
    }

    /** Drop the in-memory copy (on quit). The file on disk is already current. */
    public void evict(UUID player) {
        cache.remove(player);
    }

    Path fileOf(UUID player) {
        return dir.resolve(player + ".yml");
    }

    private Map<String, QuestProgress> load(UUID player) throws IOException {
        Map<String, QuestProgress> cached = cache.get(player);
        if (cached != null) return cached;
        Path file = fileOf(player);
        Map<String, QuestProgress> loaded = new LinkedHashMap<>();
        if (Files.exists(file)) {
            YamlConfiguration yaml = new YamlConfiguration();
            try {
                yaml.loadFromString(Files.readString(file, StandardCharsets.UTF_8));
            } catch (InvalidConfigurationException e) {
                throw new IOException("Quest save file " + file.getFileName() + " is damaged: " + e.getMessage(), e);
            }
            ConfigurationSection quests = yaml.getConfigurationSection("quests");
            if (quests != null) {
                for (String id : quests.getKeys(false)) {
                    String statusName = quests.getString(id + ".status");
                    QuestProgress.Status status;
                    try {
                        status = QuestProgress.Status.valueOf(String.valueOf(statusName));
                    } catch (IllegalArgumentException e) {
                        throw new IOException("Quest save file " + file.getFileName() + " has unknown status '"
                                + statusName + "' for quest " + id);
                    }
                    loaded.put(id, new QuestProgress(status, quests.getInt(id + ".step", 0)));
                }
            }
        }
        cache.put(player, loaded);
        return loaded;
    }

    private void write(UUID player, Map<String, QuestProgress> quests) throws IOException {
        Files.createDirectories(dir);
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("uuid", player.toString());
        for (Map.Entry<String, QuestProgress> e : quests.entrySet()) {
            yaml.set("quests." + e.getKey() + ".status", e.getValue().status().name());
            if (e.getValue().status() == QuestProgress.Status.ACTIVE) {
                yaml.set("quests." + e.getKey() + ".step", e.getValue().step());
            }
        }
        Path target = fileOf(player);
        Path tmp = dir.resolve(player + ".yml.tmp");
        Files.writeString(tmp, yaml.saveToString(), StandardCharsets.UTF_8);
        try {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
