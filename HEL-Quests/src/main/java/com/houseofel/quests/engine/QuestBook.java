package com.houseofel.quests.engine;

import com.houseofel.quests.model.QuestDefinition;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The loaded quests plus which Citizens NPC offers which. Immutable; a reload builds a new one. */
public final class QuestBook {

    private final Map<String, QuestDefinition> quests;
    private final Map<Integer, List<QuestDefinition>> byNpc;
    private final List<String> warnings;

    /**
     * @param givers giver key → Citizens NPC id (from config.yml); a negative id means "not bound yet"
     */
    public QuestBook(Map<String, QuestDefinition> quests, Map<String, Integer> givers) {
        this.quests = Map.copyOf(quests);
        Map<Integer, List<QuestDefinition>> map = new LinkedHashMap<>();
        List<String> warn = new ArrayList<>();
        for (QuestDefinition q : quests.values()) {
            Integer npcId = givers.get(q.giver());
            if (npcId == null) {
                warn.add("Quest '" + q.id() + "' names giver '" + q.giver()
                        + "', which is not listed under givers: in config.yml - no NPC offers it.");
            } else if (npcId < 0) {
                warn.add("Quest '" + q.id() + "': giver '" + q.giver()
                        + "' is not bound to an NPC yet (set its id in config.yml, then /hel quest reload).");
            } else {
                map.computeIfAbsent(npcId, k -> new ArrayList<>()).add(q);
            }
        }
        map.replaceAll((k, v) -> List.copyOf(v));
        this.byNpc = Map.copyOf(map);
        this.warnings = List.copyOf(warn);
    }

    public QuestDefinition quest(String id) {
        return quests.get(id);
    }

    public Map<String, QuestDefinition> quests() {
        return quests;
    }

    public List<QuestDefinition> questsOf(int npcId) {
        return byNpc.getOrDefault(npcId, List.of());
    }

    public List<String> warnings() {
        return warnings;
    }
}
