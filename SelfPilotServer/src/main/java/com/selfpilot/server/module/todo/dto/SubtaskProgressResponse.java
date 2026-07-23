package com.selfpilot.server.module.todo.dto;

public record SubtaskProgressResponse(
        Integer total,
        Integer completed
) {
}
