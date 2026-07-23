package com.selfpilot.server.module.todo.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record BatchCreateSubtasksRequest(
        @NotEmpty List<@Valid CreateSubtaskRequest> subtasks
) {
}
