package com.houseofel.weapons.engine;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

public final class SkillRegistry {
    private final Map<String, SkillDefinition> skills = new LinkedHashMap<>();

    public SkillDefinition register(SkillDefinition skill) {
        if (skills.putIfAbsent(skill.id(), skill) != null) throw new IllegalStateException("duplicate skill " + skill.id());
        return skill;
    }

    public Optional<SkillDefinition> get(String id) {
        return Optional.ofNullable(skills.get(id));
    }

    public Collection<SkillDefinition> all() {
        return skills.values();
    }
}
