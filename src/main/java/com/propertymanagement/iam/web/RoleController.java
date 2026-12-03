package com.propertymanagement.iam.web;

import com.propertymanagement.iam.repository.RoleRepository;
import com.propertymanagement.iam.web.dto.UserDtos;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/roles")
public class RoleController {

	private final RoleRepository roleRepository;

	public RoleController(RoleRepository roleRepository) {
		this.roleRepository = roleRepository;
	}

	@GetMapping
	@PreAuthorize("hasAuthority('role:read')")
	public List<UserDtos.RoleResponse> list() {
		return roleRepository.findAll().stream()
				.map(UserDtos.RoleResponse::from)
				.sorted(java.util.Comparator.comparing(UserDtos.RoleResponse::code))
				.toList();
	}
}
