package com.aiplatform.service.skill;

import com.aiplatform.service.model.AiTaskRequest;
import com.aiplatform.service.security.RequestScope;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Optional;

@Service
public class SkillCatalogService {

    private final SkillRepository repository;

    public SkillCatalogService(SkillRepository repository) {
        this.repository = repository;
    }

    public List<SkillDefinition> listSkills(String tenantId) {
        return repository.listSkills(scopeTenant(tenantId));
    }

    public List<SkillBinding> listBindings(String tenantId, String applicationId) {
        return repository.listBindings(scopeTenant(tenantId), applicationId);
    }

    public Optional<SkillDefinition> findSkill(String tenantId, String skillKey) {
        return repository.findSkill(scopeTenant(tenantId), skillKey);
    }

    public Optional<SkillDefinition> findSkill(String tenantId, String skillKey, String version) {
        return repository.findSkill(scopeTenant(tenantId), skillKey, version);
    }

    public List<SkillDefinition> listSkillVersions(String tenantId, String skillKey) {
        return repository.listSkillVersions(scopeTenant(tenantId), skillKey);
    }

    public void saveSkill(String tenantId, SkillRepository.SkillUpsertCommand command) {
        validateSkillCommand(command);
        repository.saveSkill(scopeTenant(tenantId), command);
    }

    public void publishSkill(String tenantId, String skillKey, String version) {
        if (!StringUtils.hasText(skillKey) || !StringUtils.hasText(version)) {
            throw new IllegalArgumentException("skillKey and version are required");
        }
        repository.publishSkill(scopeTenant(tenantId), skillKey.trim(), version.trim());
    }

    @Transactional
    public void setSkillEnabled(String tenantId, String skillKey, String version, boolean enabled) {
        if (!StringUtils.hasText(skillKey) || !StringUtils.hasText(version)) {
            throw new IllegalArgumentException("skillKey and version are required");
        }
        repository.setSkillEnabled(scopeTenant(tenantId), skillKey.trim(), version.trim(), enabled);
    }

    @Transactional
    public void deleteSkillVersion(String tenantId, String skillKey, String version) {
        if (!StringUtils.hasText(skillKey) || !StringUtils.hasText(version)) {
            throw new IllegalArgumentException("skillKey and version are required");
        }
        repository.deleteSkillVersion(scopeTenant(tenantId), skillKey.trim(), version.trim());
    }

    public void saveBinding(String tenantId, SkillRepository.SkillBindingCommand command) {
        validateBindingCommand(command);
        repository.saveBinding(scopeTenant(tenantId), command);
    }

    public ResolvedSkill resolve(RequestScope scope, AiTaskRequest request) {
        return resolve(scope == null ? null : scope.tenantId(), request);
    }

    public ResolvedSkill resolve(String tenantId, AiTaskRequest request) {
        String resolvedTenant = scopeTenant(tenantId);
        if (request == null) {
            return null;
        }
        String explicitSkillKey = trimToNull(request.getSkillKey());
        if (StringUtils.hasText(explicitSkillKey)) {
            SkillDefinition skill;
            if (StringUtils.hasText(trimToNull(request.getSkillVersion()))) {
                skill = repository.findSkill(resolvedTenant, explicitSkillKey, request.getSkillVersion().trim())
                        .orElseThrow(() -> new IllegalArgumentException("skill not found: " + explicitSkillKey));
            } else {
                skill = repository.findCurrentSkill(resolvedTenant, explicitSkillKey)
                        .orElseThrow(() -> new IllegalArgumentException("skill not found: " + explicitSkillKey));
            }
            validateVersion(request.getSkillVersion(), skill);
            return new ResolvedSkill(skill, null);
        }
        SkillBinding binding = repository.findBinding(resolvedTenant, request.getApplicationId(), request.getIntent()).orElse(null);
        if (binding == null) {
            SkillDefinition defaultSkill = repository.findDefaultSkill(resolvedTenant).orElse(null);
            if (defaultSkill == null) {
                return null;
            }
            validateVersion(request.getSkillVersion(), defaultSkill);
            return new ResolvedSkill(defaultSkill, null);
        }
        SkillDefinition skill;
        if (StringUtils.hasText(trimToNull(request.getSkillVersion()))) {
            skill = repository.findSkill(resolvedTenant, binding.skillKey(), request.getSkillVersion().trim())
                    .orElseThrow(() -> new IllegalArgumentException("bound skill not found: " + binding.skillKey()));
        } else {
            skill = repository.findCurrentSkill(resolvedTenant, binding.skillKey())
                    .orElseThrow(() -> new IllegalArgumentException("bound skill not found: " + binding.skillKey()));
        }
        validateVersion(request.getSkillVersion(), skill);
        return new ResolvedSkill(skill, binding);
    }

    private void validateVersion(String requestedVersion, SkillDefinition skill) {
        String trimmed = trimToNull(requestedVersion);
        if (trimmed != null && skill != null && StringUtils.hasText(skill.version()) && !trimmed.equals(skill.version())) {
            throw new IllegalArgumentException("skill version mismatch: " + skill.skillKey());
        }
    }

    private String scopeTenant(String tenantId) {
        return StringUtils.hasText(tenantId) ? tenantId.trim() : RequestScope.DEFAULT_TENANT;
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private void validateSkillCommand(SkillRepository.SkillUpsertCommand command) {
        if (command == null) {
            throw new IllegalArgumentException("skill command is required");
        }
        if (!StringUtils.hasText(command.skillKey())) {
            throw new IllegalArgumentException("skillKey is required");
        }
        if (!StringUtils.hasText(command.skillName())) {
            throw new IllegalArgumentException("skillName is required");
        }
        if (!StringUtils.hasText(command.skillType())) {
            throw new IllegalArgumentException("skillType is required");
        }
    }

    private void validateBindingCommand(SkillRepository.SkillBindingCommand command) {
        if (command == null) {
            throw new IllegalArgumentException("binding command is required");
        }
        if (!StringUtils.hasText(command.applicationId())) {
            throw new IllegalArgumentException("applicationId is required");
        }
        if (!StringUtils.hasText(command.skillKey())) {
            throw new IllegalArgumentException("skillKey is required");
        }
    }
}
