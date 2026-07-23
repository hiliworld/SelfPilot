# SelfPilot

SelfPilot 是一个面向个人日常管理的前后端分离项目。当前 V1.0 只覆盖用户、每日任务、日常记录、自我提升四个模块，目标是先把前端页面到后端接口再到 MySQL 保存和查询展示完整跑通。

## 技术栈

- 后端：Spring Boot 3.5.3、MyBatis-Plus、MySQL、Redis、JWT、SpringDoc Swagger
- 前端：Vue 3、Vite、TypeScript
- 部署：Docker Compose

## 目录

```text
D:\SelfPilot
├─ SelfPilotServer   # Spring Boot 后端
├─ SelfPilotViewer   # Vue 前端
├─ docker            # MySQL 初始化脚本等
└─ docker-compose.yml
```

## 学习路径

如果你想按“一个功能从前端页面到后端接口再到数据库”的方式阅读项目，建议先看：

```text
D:\SelfPilot\docs\learning-path.md
```

## 本地开发

后端带 Maven Wrapper，不需要单独安装 Maven。当前机器需要补 Docker Desktop 才能直接启动 MySQL 和 Redis。

```powershell
cd D:\SelfPilot
docker compose up -d mysql redis
```

启动后端：

```powershell
cd D:\SelfPilot\SelfPilotServer
.\mvnw.cmd spring-boot:run
```

启动前端：

```powershell
cd D:\SelfPilot\SelfPilotViewer
npm install
npm run dev
```

- 前端：http://localhost:5173
- 后端：http://localhost:8080
- Swagger：http://localhost:8080/swagger-ui.html
- 健康检查：http://localhost:8080/actuator/health

## AI 拆解配置

任务「拆成小步骤」由后端调用 AI，避免前端暴露 API Key。开发时请用环境变量配置：

```powershell
$env:SELFPILOT_AI_API_URL="https://api.siliconflow.cn/v1/chat/completions"
$env:SELFPILOT_AI_API_KEY="你的 SiliconFlow API Key"
$env:SELFPILOT_AI_MODEL="deepseek-ai/DeepSeek-V4-Flash"
$env:SELFPILOT_AI_TIMEOUT_SECONDS="35"
$env:SELFPILOT_AI_MAX_ATTEMPTS="2"

# 必须在设置上述变量的同一个 PowerShell 窗口中启动后端
cd D:\SelfPilot\SelfPilotServer
.\mvnw.cmd spring-boot:run
```

SiliconFlow 的 V4 Flash 完整模型 ID 是 `deepseek-ai/DeepSeek-V4-Flash`。旧写法
`deepseek-ai/DeepSeek-V4` 会由 SelfPilot 兼容映射到正确 ID；其他无效模型名会在拆解面板中显示明确的降级原因。

如果没有配置 `SELFPILOT_AI_API_KEY`，后端会提供与任务类别相关的内置模板入口，但不会自动选中或创建模板步骤。

## Docker 部署

只启动基础设施：

```powershell
docker compose up -d mysql redis
```

构建并启动完整应用：

```powershell
docker compose --profile app up --build
```

生产环境请基于 `.env.example` 创建 `.env`，并修改数据库密码和 `SELFPILOT_JWT_SECRET`。
