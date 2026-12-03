package com.propertymanagement.consent.web.dto;

import com.propertymanagement.consent.domain.ConsentChannel;
import com.propertymanagement.consent.domain.ConsentPurpose;
import com.propertymanagement.consent.domain.ConsentRecord;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class ConsentDtos {

	private ConsentDtos() {
	}

	public record ConsentRequest(
			@NotNull ConsentPurpose purpose,
			@NotBlank @Size(max = 50) String noticeVersion,
			@NotNull ConsentChannel channel) {
	}

	public record ConsentResponse(UUID id, ConsentPurpose purpose, String noticeVersion,
			ConsentChannel channel, Instant grantedAt, Instant withdrawnAt, boolean active) {

		public static ConsentResponse from(ConsentRecord record) {
			return new ConsentResponse(record.getId(), record.getPurpose(), record.getNoticeVersion(),
					record.getChannel(), record.getGrantedAt(), record.getWithdrawnAt(), record.isActive());
		}
	}
}
