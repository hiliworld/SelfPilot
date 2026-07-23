package com.selfpilot.server.module.user.controller;

import com.selfpilot.server.common.api.ApiResponse;
import com.selfpilot.server.common.security.UserContext;
import com.selfpilot.server.module.user.dto.UserResponse;
import com.selfpilot.server.module.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
@Tag(name = "Users", description = "Current user APIs")
@SecurityRequirement(name = "bearerAuth")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/me")
    @Operation(summary = "Get current user", description = "Return the authenticated user's basic profile.")
    public ApiResponse<UserResponse> me() {
        return ApiResponse.ok(userService.current(UserContext.userId()));
    }
}
