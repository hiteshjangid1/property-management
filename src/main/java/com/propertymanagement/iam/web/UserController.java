package com.propertymanagement.iam.web;

import com.propertymanagement.common.api.PageResponse;
import com.propertymanagement.config.AppProperties;
import com.propertymanagement.iam.domain.AppUser;
import com.propertymanagement.iam.service.UserService;
import com.propertymanagement.iam.web.dto.UserDtos;
import com.propertymanagement.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {

	private final UserService userService;
	private final AppProperties properties;

	public UserController(UserService userService, AppProperties properties) {
		this.userService = userService;
		this.properties = properties;
	}

	@GetMapping
	@PreAuthorize("hasAuthority('user:read')")
	public PageResponse<UserDtos.UserResponse> list(
			@PageableDefault(size = 20, sort = "createdAt") Pageable pageable) {
		Page<AppUser> page = userService.list(pageable);
		return PageResponse.from(page, UserDtos.UserResponse::from);
	}

	@GetMapping("/{id}")
	@PreAuthorize("hasAuthority('user:read')")
	public UserDtos.UserResponse get(@PathVariable UUID id) {
		return UserDtos.UserResponse.from(userService.require(id));
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAuthority('user:write')")
	public UserDtos.CreateUserResponse create(@Valid @RequestBody UserDtos.CreateUserRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		UserService.CreatedUser created = userService.create(
				new UserService.CreateUserCommand(request.email(), request.fullName(), request.phone(),
						request.roleCodes(), request.propertyIds()),
				principal);
		String token = properties.invitations().exposeToken() ? created.invitationToken() : null;
		return new UserDtos.CreateUserResponse(UserDtos.UserResponse.from(created.user()), token);
	}

	@PutMapping("/{id}/access")
	@PreAuthorize("hasAuthority('user:write')")
	public UserDtos.UserResponse updateAccess(@PathVariable UUID id,
			@Valid @RequestBody UserDtos.UpdateAccessRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		AppUser user = userService.updateAccess(id,
				new UserService.UpdateAccessCommand(request.roleCodes(), request.propertyIds()), principal);
		return UserDtos.UserResponse.from(user);
	}

	@PostMapping("/{id}/suspend")
	@PreAuthorize("hasAuthority('user:write')")
	public UserDtos.UserResponse suspend(@PathVariable UUID id,
			@RequestBody(required = false) UserDtos.SuspendUserRequest request,
			@AuthenticationPrincipal UserPrincipal principal) {
		UUID handoverTo = request == null ? null : request.handoverToUserId();
		return UserDtos.UserResponse.from(userService.suspend(id, handoverTo, principal));
	}

	@PostMapping("/{id}/activate")
	@PreAuthorize("hasAuthority('user:write')")
	public UserDtos.UserResponse activate(@PathVariable UUID id,
			@AuthenticationPrincipal UserPrincipal principal) {
		return UserDtos.UserResponse.from(userService.activate(id, principal));
	}

	@PostMapping("/{id}/invitations")
	@PreAuthorize("hasAuthority('user:write')")
	public UserDtos.InvitationResponse resendInvitation(@PathVariable UUID id,
			@AuthenticationPrincipal UserPrincipal principal) {
		String token = userService.resendInvitation(id, principal);
		return new UserDtos.InvitationResponse(properties.invitations().exposeToken() ? token : null);
	}

	@PostMapping("/{id}/mfa/reset")
	@PreAuthorize("hasAuthority('user:write')")
	public UserDtos.UserResponse resetMfa(@PathVariable UUID id,
			@AuthenticationPrincipal UserPrincipal principal) {
		return UserDtos.UserResponse.from(userService.resetMfa(id, principal));
	}
}
