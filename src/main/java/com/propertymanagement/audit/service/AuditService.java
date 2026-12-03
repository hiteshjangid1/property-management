package com.propertymanagement.audit.service;

import com.propertymanagement.audit.domain.AuditEvent;
import com.propertymanagement.audit.repository.AuditEventRepository;
import com.propertymanagement.common.util.Hashing;
import com.propertymanagement.common.web.RequestInfo;
import com.propertymanagement.security.UserPrincipal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class AuditService {

	private static final int MAX_STATE_LENGTH = 4000;
	private static final String GENESIS = "GENESIS";

	private final AuditEventRepository repository;
	private final ObjectMapper objectMapper;

	public AuditService(AuditEventRepository repository, ObjectMapper objectMapper) {
		this.repository = repository;
		this.objectMapper = objectMapper;
	}

	@Transactional
	public synchronized void record(String action, String entityType, UUID entityId, Object before, Object after) {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication != null && authentication.getPrincipal() instanceof UserPrincipal principal) {
			write(principal.id(), principal.email(), action, entityType, entityId, before, after);
			return;
		}
		write(null, null, action, entityType, entityId, before, after);
	}

	@Transactional
	public synchronized void recordAs(UUID actorId, String actorEmail, String action, String entityType,
			UUID entityId, Object before, Object after) {
		write(actorId, actorEmail, action, entityType, entityId, before, after);
	}

	private void write(UUID actorId, String actorEmail, String action, String entityType, UUID entityId,
			Object before, Object after) {
		AuditEvent last = repository.findTopByOrderByEventSeqDesc().orElse(null);
		long seq = last == null ? 1L : last.getEventSeq() + 1;
		String prevHash = last == null ? GENESIS : last.getHash();
		Instant occurredAt = Instant.now().truncatedTo(ChronoUnit.MILLIS);
		String beforeJson = json(before);
		String afterJson = json(after);
		String requestId = RequestInfo.requestId();
		String ip = RequestInfo.ip();

		String hash = Hashing.sha256Hex(canonical(prevHash, seq, actorId, actorEmail, action, entityType,
				entityId, beforeJson, afterJson, requestId, ip, occurredAt));

		AuditEvent event = new AuditEvent();
		event.setId(UUID.randomUUID());
		event.setEventSeq(seq);
		event.setActorUserId(actorId);
		event.setActorEmail(actorEmail);
		event.setAction(action);
		event.setEntityType(entityType);
		event.setEntityId(entityId);
		event.setBeforeState(beforeJson);
		event.setAfterState(afterJson);
		event.setRequestId(requestId);
		event.setIp(ip);
		event.setPrevHash(prevHash);
		event.setHash(hash);
		event.setOccurredAt(occurredAt);
		repository.save(event);
	}

	@Transactional(readOnly = true)
	public ChainVerification verifyChain() {
		List<AuditEvent> events = repository.findAllByOrderByEventSeqAsc();
		String prevHash = GENESIS;
		for (AuditEvent event : events) {
			String expected = Hashing.sha256Hex(canonical(prevHash, event.getEventSeq(),
					event.getActorUserId(), event.getActorEmail(), event.getAction(), event.getEntityType(),
					event.getEntityId(), event.getBeforeState(), event.getAfterState(),
					event.getRequestId(), event.getIp(), event.getOccurredAt()));
			if (!expected.equals(event.getHash())) {
				return new ChainVerification(false, events.size(), event.getId());
			}
			prevHash = event.getHash();
		}
		return new ChainVerification(true, events.size(), null);
	}

	@Transactional(readOnly = true)
	public Page<AuditEvent> search(String entityType, UUID entityId, String action, String actorEmail,
			Instant from, Instant to, Pageable pageable) {
		return repository.findAll(specification(entityType, entityId, action, actorEmail, from, to), pageable);
	}

	@Transactional(readOnly = true)
	public List<AuditEvent> searchAll(String entityType, UUID entityId, String action, String actorEmail,
			Instant from, Instant to) {
		return repository.findAll(specification(entityType, entityId, action, actorEmail, from, to));
	}

	private Specification<AuditEvent> specification(String entityType, UUID entityId, String action,
			String actorEmail, Instant from, Instant to) {
		return (root, query, cb) -> {
			List<jakarta.persistence.criteria.Predicate> predicates = new ArrayList<>();
			if (entityType != null && !entityType.isBlank()) {
				predicates.add(cb.equal(root.get("entityType"), entityType));
			}
			if (entityId != null) {
				predicates.add(cb.equal(root.get("entityId"), entityId));
			}
			if (action != null && !action.isBlank()) {
				predicates.add(cb.equal(root.get("action"), action));
			}
			if (actorEmail != null && !actorEmail.isBlank()) {
				predicates.add(cb.equal(cb.lower(root.get("actorEmail")), actorEmail.toLowerCase()));
			}
			if (from != null) {
				predicates.add(cb.greaterThanOrEqualTo(root.get("occurredAt"), from));
			}
			if (to != null) {
				predicates.add(cb.lessThanOrEqualTo(root.get("occurredAt"), to));
			}
			return predicates.isEmpty()
					? cb.conjunction()
					: cb.and(predicates.toArray(new jakarta.persistence.criteria.Predicate[0]));
		};
	}

	@Transactional(readOnly = true)
	public List<AuditEvent> allForExport() {
		return repository.findAllByOrderByEventSeqAsc();
	}

	private String json(Object value) {
		if (value == null) {
			return null;
		}
		try {
			String json = objectMapper.writeValueAsString(value);
			return json.length() <= MAX_STATE_LENGTH ? json : json.substring(0, MAX_STATE_LENGTH);
		} catch (RuntimeException ex) {
			return "{\"serialization\":\"failed\"}";
		}
	}

	private static String canonical(String prevHash, long seq, UUID actorId, String actorEmail, String action,
			String entityType, UUID entityId, String before, String after, String requestId, String ip,
			Instant occurredAt) {
		return String.join("|",
				"v1",
				n(prevHash),
				Long.toString(seq),
				n(actorId),
				n(actorEmail),
				n(action),
				n(entityType),
				n(entityId),
				n(before),
				n(after),
				n(requestId),
				n(ip),
				n(occurredAt));
	}

	private static String n(Object value) {
		return value == null ? "" : value.toString();
	}

	public record ChainVerification(boolean valid, long events, UUID brokenAt) {
	}

	public static Map<String, Object> snapshot(Object... keyValues) {
		Map<String, Object> map = new java.util.LinkedHashMap<>();
		for (int i = 0; i < keyValues.length; i += 2) {
			map.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
		}
		return map;
	}
}
