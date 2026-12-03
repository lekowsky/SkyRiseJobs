package pl.skyrise.jobs.core.skills;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

public final class SkillTree {

    private final String jobId;
    private final Map<String, SkillDefinition> skills = new LinkedHashMap<>();

    public SkillTree(String jobId) {
        this.jobId = jobId;
    }

    public SkillTree add(SkillDefinition definition) {
        skills.put(definition.id(), definition);
        return this;
    }

    public String jobId() {
        return jobId;
    }

    public Optional<SkillDefinition> find(String skillId) {
        return Optional.ofNullable(skills.get(skillId));
    }

    public Collection<SkillDefinition> all() {
        return skills.values();
    }
}
