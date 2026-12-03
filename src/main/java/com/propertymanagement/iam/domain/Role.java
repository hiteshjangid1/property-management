package com.propertymanagement.iam.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "app_role")
@Getter
@Setter
@NoArgsConstructor
public class Role {

	@Id
	private UUID id;

	@Column(nullable = false, unique = true, length = 50)
	private String code;

	@Column(nullable = false, length = 100)
	private String name;

	@Column(name = "is_system", nullable = false)
	private boolean system;

	@ElementCollection(fetch = FetchType.EAGER)
	@CollectionTable(name = "role_permission", joinColumns = @JoinColumn(name = "role_id"))
	@Column(name = "permission", nullable = false, length = 100)
	private Set<String> permissions = new LinkedHashSet<>();

	public Role(UUID id, String code, String name, boolean system, Set<String> permissions) {
		this.id = id;
		this.code = code;
		this.name = name;
		this.system = system;
		this.permissions = new LinkedHashSet<>(permissions);
	}
}
