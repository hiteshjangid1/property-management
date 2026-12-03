package com.propertymanagement.iam.service;

import com.propertymanagement.iam.domain.AppUser;
import com.propertymanagement.security.JwtService;

public record AuthResult(AppUser user, JwtService.IssuedToken token) {
}
