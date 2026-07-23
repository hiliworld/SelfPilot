-- 这个脚本是后端启动时执行的数据库结构初始化脚本。
-- Spring Boot 会根据 application.yml 中的 spring.sql.init.schema-locations 找到它。
-- 当前 continue-on-error=true，因此重复执行 ALTER TABLE 时即使字段已存在也不会阻止服务启动。

CREATE TABLE IF NOT EXISTS users (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    username VARCHAR(30) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    display_name VARCHAR(30) NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_users_username (username)
);

-- daily_tasks 是每日任务模块的主表。
-- 注意：任务拆解没有新建一张“父子关系表”，而是把直接父任务存在 parent_task_id。
-- 这样读取一个任务的直接子任务时，只需要查 parent_task_id = 当前任务 id。
CREATE TABLE IF NOT EXISTS daily_tasks (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    title VARCHAR(120) NOT NULL,
    status VARCHAR(20) NOT NULL,
    task_date DATE NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_daily_tasks_user_date (user_id, task_date)
);

-- 以下 ALTER 是项目迭代过程中追加的字段。
-- 学习时可以把它理解为“简易迁移脚本”：老库先建基础表，再逐步补充新字段。
ALTER TABLE daily_tasks ADD COLUMN priority VARCHAR(20) NOT NULL DEFAULT 'MEDIUM';
ALTER TABLE daily_tasks ADD COLUMN due_date DATE;
ALTER TABLE daily_tasks ADD COLUMN due_at DATETIME;
ALTER TABLE daily_tasks ADD COLUMN description VARCHAR(500);
ALTER TABLE daily_tasks ADD COLUMN document_link VARCHAR(500);
ALTER TABLE daily_tasks ADD COLUMN task_size VARCHAR(20) NOT NULL DEFAULT 'MEDIUM';
ALTER TABLE daily_tasks ADD COLUMN parent_task_id BIGINT;
ALTER TABLE daily_tasks ADD COLUMN root_task_id BIGINT;
ALTER TABLE daily_tasks ADD COLUMN root_color_key VARCHAR(32);
ALTER TABLE daily_tasks ADD COLUMN estimated_minutes INT;
ALTER TABLE daily_tasks ADD COLUMN required_flag BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE daily_tasks ADD COLUMN progress_weight DECIMAL(6,2);
ALTER TABLE daily_tasks ADD COLUMN split_suggestion_shown BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE daily_tasks ADD COLUMN sort_order INT NOT NULL DEFAULT 0;
ALTER TABLE daily_tasks ADD COLUMN source VARCHAR(32) NOT NULL DEFAULT 'MANUAL';
ALTER TABLE daily_tasks ADD COLUMN completed_at DATETIME;
ALTER TABLE daily_tasks ADD KEY idx_daily_tasks_parent (parent_task_id);
ALTER TABLE daily_tasks ADD KEY idx_daily_tasks_root (root_task_id);

-- task_dependencies 保存“执行顺序依赖”，例如 A 必须先于 B 完成。
-- context_task_id 表示这条边属于哪个任务的拆解画布；同一批子任务在不同上下文中可以有不同依赖。
CREATE TABLE IF NOT EXISTS task_dependencies (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    context_task_id BIGINT NOT NULL,
    predecessor_task_id BIGINT NOT NULL,
    successor_task_id BIGINT NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_task_dependencies_context_edge (context_task_id, predecessor_task_id, successor_task_id),
    KEY idx_task_dependencies_user_context (user_id, context_task_id),
    KEY idx_task_dependencies_successor (successor_task_id),
    CHECK (predecessor_task_id <> successor_task_id)
);

-- task_canvas_layouts 只保存画布坐标，不表达任务依赖。
-- 这让“拖拽排版”和“修改执行顺序”彻底分离：移动卡片不会改变业务关系。
CREATE TABLE IF NOT EXISTS task_canvas_layouts (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    context_task_id BIGINT NOT NULL,
    task_id BIGINT NOT NULL,
    position_x INT NOT NULL DEFAULT 0,
    position_y INT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_task_canvas_layout_context_task (context_task_id, task_id),
    KEY idx_task_canvas_layout_user_context (user_id, context_task_id)
);

-- daily_records 和 improvement_records 是更简单的 CRUD 模块。
-- 如果你想先学习一个轻量功能，可以从这两张表对应的 Controller/Service 看起。
CREATE TABLE IF NOT EXISTS daily_records (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    record_type VARCHAR(20) NOT NULL,
    amount DECIMAL(12,2) NOT NULL,
    unit VARCHAR(16) NOT NULL,
    note VARCHAR(200),
    record_date DATE NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_daily_records_user_date (user_id, record_date)
);

CREATE TABLE IF NOT EXISTS improvement_records (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    activity_type VARCHAR(20) NOT NULL,
    title VARCHAR(120) NOT NULL,
    quantity DECIMAL(12,2) NOT NULL,
    unit VARCHAR(16) NOT NULL,
    note VARCHAR(200),
    record_date DATE NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_improvement_records_user_date (user_id, record_date)
);
