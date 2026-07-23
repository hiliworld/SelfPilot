package com.selfpilot.server.common.api;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Unified API response")
public record ApiResponse<T>(
        @Schema(description = "Business status code. 0 means success.", example = "0")
        int code,

        @Schema(description = "Human-readable response message", example = "ok")
        String message,

        @Schema(description = "Response payload")
        T data
) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(0, "ok", data);
    }

    public static ApiResponse<Void> ok() {
        return new ApiResponse<>(0, "ok", null);
    }

    public static ApiResponse<Void> fail(int code, String message) {
        return new ApiResponse<>(code, message, null);
    }
}
