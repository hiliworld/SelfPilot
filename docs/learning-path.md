# SelfPilot 学习浏览路径

这份文档用于按“一个功能从前端到后端再到数据库”的方式阅读项目。建议不要一开始就看所有文件，先沿着每日任务模块走一遍，你会更容易建立整体架构感。

## 0. 先建立项目地图

1. `D:\SelfPilot\README.md`
   - 看项目目标、启动方式、技术栈。
   - 先确认前端端口 `5173`、后端端口 `8080`、Swagger 地址。

2. `D:\SelfPilot\docker-compose.yml`
   - 看 MySQL、Redis 的服务名、端口、用户名密码。
   - 理解本地环境和代码配置之间如何对应。

3. `D:\SelfPilot\SelfPilotServer\src\main\resources\application.yml`
   - 看后端如何连接 MySQL/Redis。
   - 重点理解 `${ENV:default}` 配置占位语法。

4. `D:\SelfPilot\SelfPilotViewer\vite.config.ts`
   - 看前端开发服务器和代理配置。

## 1. 先看最完整的每日任务功能

这条链路适合学习“新增一个功能前后端分别做什么”。

### 数据库层

1. `D:\SelfPilot\SelfPilotServer\src\main\resources\db\schema.sql`
   - 先看 `daily_tasks` 表。
   - 再看与拆解相关的 `parent_task_id`、`task_dependencies`、`task_canvas_layouts`。

### 后端入口层

2. `D:\SelfPilot\SelfPilotServer\src\main\java\com\selfpilot\server\module\todo\controller\DailyTaskController.java`
   - 看 URL 如何映射到 Java 方法。
   - 重点看 `@PostMapping`、`@GetMapping`、`@PutMapping`、`@DeleteMapping`。
   - 注意 Controller 只接收请求和返回响应，不写复杂业务。

### 后端参数和返回值

3. `D:\SelfPilot\SelfPilotServer\src\main\java\com\selfpilot\server\module\todo\dto\CreateDailyTaskRequest.java`
   - 看前端创建任务时要传哪些字段。
   - 注意校验注解，例如 `@NotBlank`、`@Size`。

4. `D:\SelfPilot\SelfPilotServer\src\main\java\com\selfpilot\server\module\todo\dto\DailyTaskResponse.java`
   - 看后端返回给前端的字段。
   - 对比 Entity，理解为什么不直接把数据库对象返回给前端。

### 后端业务层

5. `D:\SelfPilot\SelfPilotServer\src\main\java\com\selfpilot\server\module\todo\service\DailyTaskService.java`
   - 看创建、查询、更新、删除的业务流程。
   - 重点看 `@Transactional`、`requireOwnedTask`、`applyTaskDetails`。

### 后端数据访问层

6. `D:\SelfPilot\SelfPilotServer\src\main\java\com\selfpilot\server\module\todo\entity\DailyTaskEntity.java`
   - 看数据库字段如何映射成 Java 属性。

7. `D:\SelfPilot\SelfPilotServer\src\main\java\com\selfpilot\server\module\todo\mapper\DailyTaskMapper.java`
   - 理解 MyBatis-Plus 的 Mapper：简单 CRUD 不需要手写 SQL。

## 2. 再看前端每日任务页面

1. `D:\SelfPilot\SelfPilotViewer\src\types.ts`
   - 看后端返回的数据如何变成 TypeScript 类型。

2. `D:\SelfPilot\SelfPilotViewer\src\api.ts`
   - 看前端如何封装接口请求、携带 JWT、统一处理错误。

3. `D:\SelfPilot\SelfPilotViewer\src\router\index.ts`
   - 看 `/tasks` 和 `/tasks/:id/decomposition` 如何指向具体页面。

4. `D:\SelfPilot\SelfPilotViewer\src\views\TasksView.vue`
   - 看普通任务页如何加载任务、创建任务、筛选排序、打开拆解页。
   - 重点理解 `ref`、`reactive`、`computed`、`onMounted`。

## 3. 最后看任务拆解功能

任务拆解是当前项目里最适合学习复杂业务建模的部分。

1. `D:\SelfPilot\SelfPilotServer\src\main\java\com\selfpilot\server\module\todo\dto\SaveTaskDecompositionRequest.java`
   - 看前端保存拆解时提交的聚合数据：子任务、依赖边、布局坐标。

2. `D:\SelfPilot\SelfPilotServer\src\main\java\com\selfpilot\server\module\todo\service\TaskDecompositionService.java`
   - 重点看三件事如何分离：
     - 父子结构：`parent_task_id`
     - 执行依赖：`task_dependencies`
     - 画布布局：`task_canvas_layouts`
   - 重点看循环依赖检测：`validateDependencies`、`hasCycle`、`visitCycle`。

3. `D:\SelfPilot\SelfPilotViewer\src\views\TaskDecompositionView.vue`
   - 看拆解页如何把后端聚合数据拆成页面状态。
   - 重点看 `childTaskIds`、`dependencies`、`layouts` 三组草稿状态。
   - 理解拖拽只改 `layouts`，连线才改 `dependencies`。

## 4. 看登录认证链路

1. `D:\SelfPilot\SelfPilotViewer\src\views\LoginView.vue`
   - 看前端如何登录并保存 token。

2. `D:\SelfPilot\SelfPilotViewer\src\composables\useAuth.ts`
   - 看前端如何维护当前用户状态。

3. `D:\SelfPilot\SelfPilotServer\src\main\java\com\selfpilot\server\module\user\controller\AuthController.java`
   - 看登录/注册接口。

4. `D:\SelfPilot\SelfPilotServer\src\main\java\com\selfpilot\server\common\security\AuthInterceptor.java`
   - 看后端如何从 JWT 还原当前用户。

5. `D:\SelfPilot\SelfPilotServer\src\main\java\com\selfpilot\server\common\security\UserContext.java`
   - 看业务层如何拿到当前用户 id。

## 5. 新增一个功能时的检查清单

如果以后新增“番茄钟”或“目标管理”，可以按这个顺序想：

1. 数据库：要不要新表？字段有哪些？索引怎么建？
2. 后端 Entity：数据库行如何映射成 Java 对象？
3. 后端 DTO：前端请求和后端返回分别长什么样？
4. 后端 Mapper：能否用 MyBatis-Plus 基础 CRUD？
5. 后端 Service：业务规则、事务、权限校验放在哪里？
6. 后端 Controller：URL、HTTP 方法、参数校验、Swagger 注解。
7. 前端 types：把 DTO 对应成 TypeScript 类型。
8. 前端 api：封装接口方法。
9. 前端 router：是否需要新页面路由？
10. 前端 view/component：页面状态、表单、列表、交互。
11. 测试：后端 MockMvc 流程测试，前端至少跑 `npm run build`。

## 6. 推荐阅读节奏

第一遍只看文件职责，不纠结每个语法细节。  
第二遍选“创建每日任务”这一条线，从按钮点击一路追到数据库。  
第三遍选“保存任务拆解”这一条线，重点理解事务和数据建模。  
第四遍再看样式和页面细节，这时 UI 代码会清楚很多。
