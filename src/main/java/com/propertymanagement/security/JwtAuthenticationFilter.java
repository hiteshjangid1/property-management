package com.propertymanagement.security;

import com.propertymanagement.iam.domain.AppUser;
import com.propertymanagement.iam.domain.Role;
import com.propertymanagement.iam.domain.UserStatus;
import com.propertymanagement.iam.repository.AppUserRepository;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

	private final JwtService jwtService;
	private final TokenRevocationService revocationService;
	private final AppUserRepository userRepository;

	public JwtAuthenticationFilter(JwtService jwtService, TokenRevocationService revocationService,
			AppUserRepository userRepository) {
		this.jwtService = jwtService;
		this.revocationService = revocationService;
		this.userRepository = userRepository;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String header = request.getHeader("Authorization");
		if (header == null || !header.startsWith("Bearer ")) {
			chain.doFilter(request, response);
			return;
		}

		String token = header.substring(7).trim();
		try {
			JwtService.ParsedToken parsed = jwtService.parse(token);
			if (!JwtService.TYPE_ACCESS.equals(parsed.type())) {
				throw new JwtException("Not an access token");
			}
			if (revocationService.isRevoked(parsed.jti())) {
				throw new JwtException("Token revoked");
			}
			AppUser user = userRepository.findById(parsed.userId())
					.filter(u -> u.getStatus() == UserStatus.ACTIVE)
					.orElseThrow(() -> new JwtException("User is not active"));

			UserPrincipal principal = toPrincipal(user);
			UsernamePasswordAuthenticationToken authentication =
					new UsernamePasswordAuthenticationToken(principal, null, authorities(user));
			authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
			SecurityContextHolder.getContext().setAuthentication(authentication);
		} catch (RuntimeException ex) {
			SecurityContextHolder.clearContext();
			request.setAttribute("auth.error", ex.getMessage());
		}

		chain.doFilter(request, response);
	}

	public static UserPrincipal toPrincipal(AppUser user) {
		Set<String> roles = user.getRoles().stream().map(Role::getCode).collect(Collectors.toCollection(LinkedHashSet::new));
		Set<String> permissions = user.getRoles().stream()
				.flatMap(role -> role.getPermissions().stream())
				.collect(Collectors.toCollection(LinkedHashSet::new));
		return new UserPrincipal(
				user.getId(),
				user.getEmail(),
				user.getFullName(),
				roles,
				permissions,
				Set.copyOf(user.getPropertyIds()),
				user.isMfaEnabled());
	}

	private Set<GrantedAuthority> authorities(AppUser user) {
		Set<GrantedAuthority> authorities = new LinkedHashSet<>();
		for (Role role : user.getRoles()) {
			authorities.add(new SimpleGrantedAuthority("ROLE_" + role.getCode()));
			for (String permission : role.getPermissions()) {
				authorities.add(new SimpleGrantedAuthority(permission));
			}
		}
		return authorities;
	}
}
