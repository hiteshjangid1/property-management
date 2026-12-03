package com.propertymanagement.common.error;

import org.springframework.http.HttpStatus;

/**
 * A validation failure that carries row-level problems back to the caller, used by bulk imports.
 */
public class BulkValidationException extends ApiException {

	private final transient Object rows;

	public BulkValidationException(String code, String message, Object rows) {
		super(HttpStatus.BAD_REQUEST, code, message);
		this.rows = rows;
	}

	public Object getRows() {
		return rows;
	}
}
