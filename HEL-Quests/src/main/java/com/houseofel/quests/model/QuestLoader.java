package com.houseofel.quests.model;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Reads quest YAML files. Every problem becomes a {@link QuestLoadException} whose message
 * names the file and the field, so a typo in a quest file is reported, not silently guessed at.
 * A bad file is skipped; the other quests still load.
 */
public final class QuestLoader {

    private static final Pattern ID = Pattern.compile("[a-z0-9_]+");

    public record Result(Map<String, QuestDefinition> quests, List<String> errors) {}

    private QuestLoader() {}

    /** Loads every *.yml in {@code dir} (sorted by file name). Bad files go into {@code errors}. */
    public static Result loadDirectory(Path dir) {
        return loadDirectory(dir, Material::isItem);
    }

    /** {@code isItem} is injectable because Material#isItem needs a running server's registries. */
    public static Result loadDirectory(Path dir, Predicate<Material> isItem) {
        Map<String, QuestDefinition> quests = new LinkedHashMap<>();
        Map<String, String> fileOf = new LinkedHashMap<>();
        List<String> errors = new ArrayList<>();
        if (!Files.isDirectory(dir)) return new Result(quests, errors);
        List<Path> files;
        try (Stream<Path> s = Files.list(dir)) {
            files = s.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".yml"))
                    .sorted().toList();
        } catch (IOException e) {
            errors.add("Could not list " + dir + ": " + e.getMessage());
            return new Result(quests, errors);
        }
        for (Path file : files) {
            String name = file.getFileName().toString();
            try {
                QuestDefinition q = parse(name, Files.readString(file, StandardCharsets.UTF_8), isItem);
                if (quests.containsKey(q.id())) {
                    throw new QuestLoadException(name + ": id '" + q.id() + "' is already used by "
                            + fileOf.get(q.id()));
                }
                quests.put(q.id(), q);
                fileOf.put(q.id(), name);
            } catch (QuestLoadException e) {
                errors.add(e.getMessage());
            } catch (IOException e) {
                errors.add(name + ": could not read file (" + e.getMessage() + ")");
            }
        }
        return new Result(quests, errors);
    }

    public static QuestDefinition parse(String fileName, String yaml) throws QuestLoadException {
        return parse(fileName, yaml, Material::isItem);
    }

    public static QuestDefinition parse(String fileName, String yaml, Predicate<Material> isItem)
            throws QuestLoadException {
        YamlConfiguration cfg = new YamlConfiguration();
        try {
            cfg.loadFromString(yaml);
        } catch (InvalidConfigurationException e) {
            throw new QuestLoadException(fileName + ": not valid YAML (" + firstLine(e.getMessage()) + ")");
        }
        Ctx c = new Ctx(fileName, isItem);

        String id = c.requireString(cfg, "id");
        if (!ID.matcher(id).matches()) {
            throw c.fail("id '" + id + "' may only use lowercase letters, digits and _");
        }
        String name = c.optString(cfg, "name", id);
        String giver = c.requireString(cfg, "giver");
        List<String> dialogue = c.requireLines(cfg, "dialogue");
        String acceptLabel = c.optString(cfg, "accept-label", "Accept");
        String declineLabel = c.optString(cfg, "decline-label", "Decline");
        String onAccept = c.optString(cfg, "on-accept", "Thank you!");
        String onDecline = c.optString(cfg, "on-decline", "Maybe another time, then.");
        List<QuestStep> steps = parseSteps(c, cfg);
        List<String> completion = c.requireLines(cfg, "completion");
        List<RewardItem> rewards = parseRewards(c, cfg);
        String alreadyDone = c.optString(cfg, "already-done", "You've already helped me. Thank you!");

        return new QuestDefinition(id, name, giver, dialogue, acceptLabel, declineLabel, onAccept, onDecline,
                steps, completion, rewards, alreadyDone);
    }

    private static List<QuestStep> parseSteps(Ctx c, YamlConfiguration cfg) throws QuestLoadException {
        List<Map<?, ?>> raw = c.requireMapList(cfg, "steps");
        List<QuestStep> steps = new ArrayList<>();
        for (int i = 0; i < raw.size(); i++) {
            String where = "steps[" + i + "]";
            ConfigurationSection s = toSection(raw.get(i));
            String type = c.requireString(s, "type", where).toLowerCase(Locale.ROOT);
            String prompt = c.requireString(s, "prompt", where);
            steps.add(switch (type) {
                case "deliver" -> new QuestStep.Deliver(
                        c.requireItem(s, "item", where), c.requirePositiveInt(s, "amount", where), prompt);
                case "talk" -> new QuestStep.Talk(prompt);
                default -> throw c.fail(where + ".type '" + type + "' is not a known step type (use deliver or talk)");
            });
        }
        return steps;
    }

    private static List<RewardItem> parseRewards(Ctx c, YamlConfiguration cfg) throws QuestLoadException {
        if (!cfg.contains("rewards")) return List.of();
        if (!cfg.isList("rewards")) throw c.fail("rewards must be a list");
        List<RewardItem> rewards = new ArrayList<>();
        List<Map<?, ?>> raw = cfg.getMapList("rewards");
        for (int i = 0; i < raw.size(); i++) {
            String where = "rewards[" + i + "]";
            ConfigurationSection s = toSection(raw.get(i));
            rewards.add(new RewardItem(c.requireItem(s, "item", where), c.requirePositiveInt(s, "amount", where)));
        }
        return rewards;
    }

    private static ConfigurationSection toSection(Map<?, ?> map) {
        YamlConfiguration s = new YamlConfiguration();
        map.forEach((k, v) -> s.set(String.valueOf(k), v));
        return s;
    }

    private static String firstLine(String s) {
        if (s == null) return "unknown error";
        int nl = s.indexOf('\n');
        return (nl < 0 ? s : s.substring(0, nl)).trim();
    }

    /** Field readers that all produce "<file>: <field> ..." messages. */
    private record Ctx(String file, Predicate<Material> isItem) {

        QuestLoadException fail(String what) {
            return new QuestLoadException(file + ": " + what);
        }

        String requireString(ConfigurationSection s, String key) throws QuestLoadException {
            return requireString(s, key, null);
        }

        String requireString(ConfigurationSection s, String key, String where) throws QuestLoadException {
            String field = where == null ? key : where + "." + key;
            Object v = s.get(key);
            if (v == null) throw fail("missing required field '" + field + "'");
            if (v instanceof ConfigurationSection || v instanceof List<?> || v instanceof Map<?, ?>) {
                throw fail("'" + field + "' must be a single line of text");
            }
            String str = String.valueOf(v).trim();
            if (str.isEmpty()) throw fail("'" + field + "' is empty");
            return str;
        }

        String optString(ConfigurationSection s, String key, String fallback) throws QuestLoadException {
            return s.contains(key) ? requireString(s, key) : fallback;
        }

        List<String> requireLines(ConfigurationSection s, String key) throws QuestLoadException {
            if (!s.contains(key)) throw fail("missing required field '" + key + "'");
            if (!s.isList(key)) throw fail("'" + key + "' must be a list of lines");
            List<String> lines = s.getStringList(key).stream().map(String::trim).filter(l -> !l.isEmpty()).toList();
            if (lines.isEmpty()) throw fail("'" + key + "' needs at least one line");
            return lines;
        }

        List<Map<?, ?>> requireMapList(ConfigurationSection s, String key) throws QuestLoadException {
            if (!s.contains(key)) throw fail("missing required field '" + key + "'");
            if (!s.isList(key)) throw fail("'" + key + "' must be a list");
            List<?> raw = s.getList(key);
            for (int i = 0; i < raw.size(); i++) {
                if (!(raw.get(i) instanceof Map<?, ?>)) throw fail(key + "[" + i + "] must be a block with fields (type:, prompt:, ...)");
            }
            if (raw.isEmpty()) throw fail("'" + key + "' needs at least one entry");
            return s.getMapList(key);
        }

        int requirePositiveInt(ConfigurationSection s, String key, String where) throws QuestLoadException {
            String field = where + "." + key;
            Object v = s.get(key);
            if (v == null) throw fail("missing required field '" + field + "'");
            if (!(v instanceof Integer n) || n <= 0) {
                throw fail("'" + field + "' must be a whole number above 0 (got " + v + ")");
            }
            return n;
        }

        Material requireItem(ConfigurationSection s, String key, String where) throws QuestLoadException {
            String name = requireString(s, key, where);
            Material m = Material.matchMaterial(name);
            if (m == null || !isItem.test(m)) {
                throw fail("'" + where + "." + key + "' = '" + name + "' is not a Minecraft item");
            }
            return m;
        }
    }
}
