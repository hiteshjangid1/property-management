package com.propertymanagement.audit.web.dto;

import com.propertymanagement.audit.domain.AuditEvent;

import java.time.Instant;
import java.util.UUID;

public final class AuditDtos {

	private AuditDtos() {
	}

	public record AuditEventResponse(UUID id, long seq, UUID actorUserId, String actorEmail, String action,
			String entityType, UUID entityId, String beforeState, String afterState, String requestId,
			String ip, String hash, Instant occurredAt) {

		public static AuditEventResponse from(AuditEvent event) {
			return new AuditEventResponse(
					event.getId(),
					event.getEventSeq(),
					event.getActorUserId(),
					event.getActorEmail(),
					event.getAction(),
					event.getEntityType(),
					event.getEntityId(),
					event.getBeforeState(),
					event.getAfterState(),
					event.getRequestId(),
					event.getIp(),
					event.getHash(),
					event.getOccurredAt());
		}
	}

	public record ChainVerificationResponse(boolean valid, long events, UUID brokenAt) {
	}
}
