package com.propertymanagement.billing.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "number_sequence")
@Getter
@Setter
@NoArgsConstructor
public class NumberSequence {

	@Id
	@Column(length = 50)
	private String name;

	@Column(name = "next_value", nullable = false)
	private long nextValue;

	public NumberSequence(String name, long nextValue) {
		this.name = name;
		this.nextValue = nextValue;
	}
}
