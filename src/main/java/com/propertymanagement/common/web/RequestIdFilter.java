package com.propertymanagement.common.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdFilter extends OncePerRequestFilter {

	public static final String HEADER = "X-Request-Id";

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String incoming = request.getHeader(HEADER);
		String requestId = (incoming == null || incoming.isBlank())
				? UUID.randomUUID().toString()
				: incoming.substring(0, Math.min(incoming.length(), 64));

		String forwarded = request.getHeader("X-Forwarded-For");
		String ip = (forwarded != null && !forwarded.isBlank())
				? forwarded.split(",")[0].trim()
				: request.getRemoteAddr();

		RequestInfo.set(requestId, ip);
		MDC.put("requestId", requestId);
		response.setHeader(HEADER, requestId);
		try {
			chain.doFilter(request, response);
		} finally {
			MDC.remove("requestId");
			RequestInfo.clear();
		}
	}
}
