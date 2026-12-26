package com.clearledger.service;

import com.clearledger.dto.OperationsDtos.AuditLogResponse;
import com.clearledger.entity.AuditLog;
import com.clearledger.repository.AuditLogRepository;
import com.clearledger.security.SecurityUtils;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {

    private static final Set<String> SENSITIVE_KEYS = Set.of(
            "password", "passwordhash", "token", "jwt", "authorization", "secret"
    );

    private final AuditLogRepository auditLogRepository;
    private final SecurityUtils securityUtils;
    private final ObjectMapper objectMapper;

    public AuditService(AuditLogRepository auditLogRepository, SecurityUtils securityUtils, ObjectMapper objectMapper) {
        this.auditLogRepository = auditLogRepository;
        this.securityUtils = securityUtils;
        this.objectMapper = objectMapper;
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public void log(String action, String entityType, String referenceId, Map<String, Object> metadata) {
        logAs(securityUtils.getCurrentActorEmailOrSystem(), securityUtils.getCurrentActorRoleOrSystem(),
                action, entityType, referenceId, metadata, null);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logNewTx(String actorEmail, String actorRole, String action, String entityType,
                         String referenceId, Map<String, Object> metadata) {
        logAs(actorEmail, actorRole, action, entityType, referenceId, metadata, null);
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public void logAs(String actorEmail, String actorRole, String action, String entityType,
                      String referenceId, Map<String, Object> metadata, String ipAddress) {
        AuditLog entry = new AuditLog();
        entry.setActorEmail(actorEmail == null ? "system@clearledger.internal" : actorEmail);
        entry.setActorRole(actorRole == null ? "SYSTEM" : actorRole);
        entry.setAction(action);
        entry.setEntityType(entityType);
        entry.setReferenceId(referenceId);
        entry.setIpAddress(ipAddress);
        entry.setMetadata(serializeSanitized(metadata));
        auditLogRepository.save(entry);
    }

    @Transactional(readOnly = true)
    public List<AuditLogResponse> findLogs(String action, String actor, String referenceId) {
        return auditLogRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(l -> action == null || action.isBlank() || l.getAction().equalsIgnoreCase(action))
                .filter(l -> actor == null || actor.isBlank() || l.getActorEmail().toLowerCase(Locale.ROOT).contains(actor.toLowerCase(Locale.ROOT)))
                .filter(l -> referenceId == null || referenceId.isBlank() ||
                        (l.getReferenceId() != null && l.getReferenceId().toLowerCase(Locale.ROOT).contains(referenceId.toLowerCase(Locale.ROOT))))
                .map(this::toResponse)
                .toList();
    }

    private String serializeSanitized(Map<String, Object> metadata) {
        if (metadata == null || metadata.isEmpty()) return "{}";
        Map<String, Object> sanitized = new LinkedHashMap<>();
        metadata.forEach((k, v) -> {
            if (k != null && SENSITIVE_KEYS.contains(k.toLowerCase(Locale.ROOT))) {
                sanitized.put(k, "[REDACTED]");
            } else {
                sanitized.put(k, v);
            }
        });
        try {
            return objectMapper.writeValueAsString(sanitized);
        } catch (JsonProcessingException ex) {
            return "{}";
        }
    }

    private AuditLogResponse toResponse(AuditLog log) {
        return new AuditLogResponse(
                log.getId(),
                log.getActorEmail(),
                log.getActorRole(),
                log.getAction(),
                log.getEntityType(),
                log.getReferenceId(),
                log.getMetadata(),
                log.getIpAddress(),
                log.getCreatedAt()
        );
    }
}
