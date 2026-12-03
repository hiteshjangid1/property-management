package com.propertymanagement.vendor.repository;

import com.propertymanagement.vendor.domain.MaintenanceSchedule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface MaintenanceScheduleRepository extends JpaRepository<MaintenanceSchedule, UUID> {

	List<MaintenanceSchedule> findAllByPropertyIdOrderByNextDueOnAsc(UUID propertyId);

	List<MaintenanceSchedule> findAllByActiveTrueAndNextDueOnLessThanEqualOrderByNextDueOnAsc(LocalDate on);

	List<MaintenanceSchedule> findAllByPropertyIdAndActiveTrueAndNextDueOnLessThanEqualOrderByNextDueOnAsc(
			UUID propertyId, LocalDate on);
}
