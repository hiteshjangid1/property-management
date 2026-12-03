package com.propertymanagement.vendor.web;

import com.propertymanagement.security.UserPrincipal;
import com.propertymanagement.vendor.service.WorkOrderAttachmentService;
import com.propertymanagement.vendor.web.dto.VendorDtos;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/properties/{propertyId}/units/{unitId}/history")
public class UnitHistoryController {

	private final WorkOrderAttachmentService attachmentService;

	public UnitHistoryController(WorkOrderAttachmentService attachmentService) {
		this.attachmentService = attachmentService;
	}

	@GetMapping
	@PreAuthorize("hasAuthority('workorder:read')")
	public VendorDtos.UnitHistoryResponse history(@PathVariable UUID propertyId, @PathVariable UUID unitId,
			@AuthenticationPrincipal UserPrincipal principal) {
		return attachmentService.unitHistory(propertyId, unitId, principal);
	}
}
