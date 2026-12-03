package com.propertymanagement.common.web;

/**
 * Request-scoped values needed by audit and error handling. Kept in a ThreadLocal so
 * service code does not have to thread {@code HttpServletRequest} through every call.
 */
public final class RequestInfo {

	private static final ThreadLocal<String> REQUEST_ID = new ThreadLocal<>();
	private static final ThreadLocal<String> IP = new ThreadLocal<>();

	private RequestInfo() {
	}

	public static void set(String requestId, String ip) {
		REQUEST_ID.set(requestId);
		IP.set(ip);
	}

	public static String requestId() {
		return REQUEST_ID.get();
	}

	public static String ip() {
		return IP.get();
	}

	public static void clear() {
		REQUEST_ID.remove();
		IP.remove();
	}
}
