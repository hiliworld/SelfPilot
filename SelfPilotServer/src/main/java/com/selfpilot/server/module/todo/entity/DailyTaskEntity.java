package com.selfpilot.server.module.todo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.math.BigDecimal;
import lombok.Data;

@Data
@TableName("daily_tasks")
public class DailyTaskEntity {

    /*
     * Entity 是“数据库行”的 Java 表达。
     * MyBatis-Plus 会根据 @TableName 和字段名映射数据库表；
     * application.yml 开启了下划线转驼峰，所以 parent_task_id 会自动映射到 parentTaskId。
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String title;

    private String status;

    private String priority;

    private LocalDate taskDate;

    private LocalDate dueDate;

    private LocalDateTime dueAt;

    private String description;

    private String documentLink;

    private String taskSize;

    // 任务拆解的父子结构：一个任务最多有一个直接父任务，多个任务可以指向同一个父任务。
    private Long parentTaskId;

    // rootTaskId/rootColorKey 让同一棵拆解树在 UI 上拥有稳定的“文件夹颜色”。
    private Long rootTaskId;

    private String rootColorKey;

    // estimatedMinutes/requiredFlag/progressWeight 用于后续更细的计划与进度计算。
    private Integer estimatedMinutes;

    private Boolean requiredFlag;

    private BigDecimal progressWeight;

    private Boolean splitSuggestionShown;

    private Integer sortOrder;

    private String source;

    // completedAt 记录首次完成发生的时间；重新打开任务时会清空。
    private LocalDateTime completedAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
