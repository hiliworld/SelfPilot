package com.selfpilot.server.module.user.controller;

import com.selfpilot.server.common.api.ApiResponse;
import com.selfpilot.server.module.user.dto.LoginRequest;
import com.selfpilot.server.module.user.dto.LoginResponse;
import com.selfpilot.server.module.user.dto.RegisterRequest;
import com.selfpilot.server.module.user.dto.UserResponse;
import com.selfpilot.server.module.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Auth", description = "User registration, login, and logout")
public class AuthController {

    private final UserService userService;

    public AuthController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping("/register")
    @Operation(summary = "Register user", description = "Create a new SelfPilot user account.")
    public ApiResponse<UserResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ApiResponse.ok(userService.register(request));
    }

    @PostMapping("/login")
    @Operation(summary = "Login", description = "Login with username and password. Returns a JWT token on success.")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.ok(userService.login(request));
    }

    @PostMapping("/logout")
    @Operation(summary = "Logout", description = "V1 logout endpoint. The client should clear the local JWT token.")
    @SecurityRequirement(name = "bearerAuth")
    public ApiResponse<Void> logout() {
        return ApiResponse.ok();
    }
}
