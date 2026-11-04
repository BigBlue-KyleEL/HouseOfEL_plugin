package com.houseofel.weapons.engine;

import java.util.Set;

/** A skill's identity. The code that runs it is registered separately (Bukkit side), keyed by {@link #id()}. */
public record SkillDefinition(String id, String displayName, Set<SkillTag> tags) {
    public SkillDefinition {
        tags = Set.copyOf(tags);
        if (id == null || id.isBlank()) throw new IllegalArgumentException("skill id");
    }

    public boolean has(SkillTag tag) {
        return tags.contains(tag);
    }
}
