package com.selfpilot.server.module.todo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName("task_dependencies")
public class TaskDependencyEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long contextTaskId;

    private Long predecessorTaskId;

    private Long successorTaskId;

    private LocalDateTime createdAt;
}
