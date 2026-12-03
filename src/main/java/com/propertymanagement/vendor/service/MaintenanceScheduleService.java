package com.propertymanagement.vendor.service;

import com.propertymanagement.audit.service.AuditService;
import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.maintenance.domain.WorkOrderPriority;
import com.propertymanagement.maintenance.service.WorkOrderService;
import com.propertymanagement.maintenance.web.dto.WorkOrderDtos;
import com.propertymanagement.portfolio.service.PropertyService;
import com.propertymanagement.security.AccessService;
import com.propertymanagement.security.UserPrincipal;
import com.propertymanagement.vendor.domain.MaintenanceSchedule;
import com.propertymanagement.vendor.repository.MaintenanceScheduleRepository;
import com.propertymanagement.vendor.web.dto.VendorDtos;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Preventive-maintenance schedules and idempotent generation of due work orders. */
@Service
public class MaintenanceScheduleService {

	private final MaintenanceScheduleRepository scheduleRepository;
	private final WorkOrderService workOrderService;
	private final PropertyService propertyService;
	private final AccessService accessService;
	private final AuditService auditService;

	public MaintenanceScheduleService(MaintenanceScheduleRepository scheduleRepository,
			WorkOrderService workOrderService, PropertyService propertyService,
			AccessService accessService, AuditService auditService) {
		this.scheduleRepository = scheduleRepository;
		this.workOrderService = workOrderService;
		this.propertyService = propertyService;
		this.accessService = accessService;
		this.auditService = auditService;
	}

	@Transactional(readOnly = true)
	public List<MaintenanceSchedule> list(UUID propertyId, UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		return scheduleRepository.findAllByPropertyIdOrderByNextDueOnAsc(propertyId);
	}

	@Transactional
	public MaintenanceSchedule create(UUID propertyId, VendorDtos.ScheduleRequest request,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		MaintenanceSchedule schedule = new MaintenanceSchedule();
		schedule.setPropertyId(propertyId);
		apply(schedule, request);
		scheduleRepository.save(schedule);
		auditService.record("maintenance_schedule.created", "MaintenanceSchedule", schedule.getId(), null,
				Map.of("title", schedule.getTitle(), "nextDueOn", schedule.getNextDueOn().toString()));
		return schedule;
	}

	@Transactional
	public MaintenanceSchedule update(UUID propertyId, UUID scheduleId, VendorDtos.ScheduleRequest request,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		MaintenanceSchedule schedule = require(propertyId, scheduleId);
		Map<String, Object> before = Map.of("title", schedule.getTitle(),
				"nextDueOn", schedule.getNextDueOn().toString());
		apply(schedule, request);
		scheduleRepository.save(schedule);
		auditService.record("maintenance_schedule.updated", "MaintenanceSchedule", schedule.getId(), before,
				Map.of("title", schedule.getTitle(), "nextDueOn", schedule.getNextDueOn().toString()));
		return schedule;
	}

	@Transactional
	public MaintenanceSchedule setActive(UUID propertyId, UUID scheduleId, boolean active,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		MaintenanceSchedule schedule = require(propertyId, scheduleId);
		schedule.setActive(active);
		scheduleRepository.save(schedule);
		auditService.record("maintenance_schedule." + (active ? "activated" : "deactivated"),
				"MaintenanceSchedule", schedule.getId(), null, Map.of("active", active));
		return schedule;
	}

	@Transactional
	public VendorDtos.GenerateDueResponse generateDue(UUID propertyId, LocalDate asOf,
			UserPrincipal principal) {
		accessService.requireProperty(principal, propertyId);
		propertyService.require(propertyId);
		LocalDate on = asOf == null ? LocalDate.now() : asOf;
		List<UUID> generated = new ArrayList<>();
		for (MaintenanceSchedule schedule : scheduleRepository
				.findAllByPropertyIdAndActiveTrueAndNextDueOnLessThanEqualOrderByNextDueOnAsc(propertyId, on)) {
			if (on.equals(schedule.getLastGeneratedOn())) {
				continue;
			}
			WorkOrderDtos.CreateRequest request = new WorkOrderDtos.CreateRequest(
					schedule.getUnitId(), null, schedule.getCategory(), schedule.getTitle(),
					"Preventive maintenance generated from schedule " + schedule.getId(),
					null, true, WorkOrderPriority.NORMAL, null);
			var workOrder = workOrderService.create(propertyId, request, principal);
			schedule.setLastGeneratedOn(on);
			schedule.setNextDueOn(on.plusDays(Math.max(1, schedule.getCadenceDays())));
			scheduleRepository.save(schedule);
			auditService.record("maintenance_schedule.generated", "MaintenanceSchedule", schedule.getId(),
					null, Map.of("workOrderId", workOrder.getId().toString(), "generatedOn", on.toString()));
			generated.add(workOrder.getId());
		}
		return new VendorDtos.GenerateDueResponse(generated.size(), generated);
	}

	private MaintenanceSchedule require(UUID propertyId, UUID scheduleId) {
		return scheduleRepository.findById(scheduleId)
				.filter(found -> found.getPropertyId().equals(propertyId))
				.orElseThrow(() -> ApiException.notFound("MAINTENANCE_SCHEDULE_NOT_FOUND",
						"Maintenance schedule not found"));
	}

	private void apply(MaintenanceSchedule schedule, VendorDtos.ScheduleRequest request) {
		schedule.setTitle(request.title().trim());
		schedule.setCategory(request.category());
		schedule.setCadenceDays(request.cadenceDays());
		schedule.setNextDueOn(request.nextDueOn());
		schedule.setUnitId(request.unitId());
		schedule.setAssetId(request.assetId());
	}
}
