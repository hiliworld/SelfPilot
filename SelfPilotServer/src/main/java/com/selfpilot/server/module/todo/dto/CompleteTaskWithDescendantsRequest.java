package com.selfpilot.server.module.todo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.util.List;

@Schema(description = "Complete a parent task together with all currently unfinished descendants")
public record CompleteTaskWithDescendantsRequest(
        @NotNull List<Long> taskIdsToComplete
) {
}
