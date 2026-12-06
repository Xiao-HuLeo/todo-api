# todo-api

基于 Spring Boot 的待办清单 REST API，提供待办事项的增删改查、完成状态切换与条件过滤。

## 环境要求

- Java 17
- Maven 3.9+

## 启动

```bash
mvn spring-boot:run
```

服务默认监听 `http://localhost:8080`。H2 控制台地址：`http://localhost:8080/h2-console`
（JDBC URL 填 `jdbc:h2:mem:tododb`，用户名 `sa`，密码留空）

数据存储在内存中，重启即清空。

## 跑测试

```bash
mvn -B test
```

## 接口一览

| 方法 | 路径 | 说明 | 成功状态码 |
|---|---|---|---|
| GET | `/api/todos` | 查询列表，可选 `?done=true/false`、`?keyword=xxx` | 200 |
| GET | `/api/todos/{id}` | 查询单条 | 200 |
| POST | `/api/todos` | 新建 | 201（带 Location 头） |
| PUT | `/api/todos/{id}` | 全量更新 | 200 |
| PATCH | `/api/todos/{id}/toggle` | 切换完成状态 | 200 |
| DELETE | `/api/todos/{id}` | 删除 | 204 |

### 请求体

```json
{
  "title": "买牛奶",
  "description": "超市买两盒",
  "priority": "HIGH",
  "dueDate": "2026-12-10"
}
```

- `title` 必填，最长 120 字符
- `description` 可选，最长 1000 字符
- `priority` 可选，取值 `LOW` / `MEDIUM` / `HIGH`，不传默认 `MEDIUM`
- `dueDate` 可选，格式 `yyyy-MM-dd`

### 错误响应

所有错误统一经 `GlobalExceptionHandler` 处理，格式一致：

```json
{
  "timestamp": "2026-12-06T23:20:00",
  "status": 400,
  "error": "Bad Request",
  "message": "请求参数校验失败",
  "path": "/api/todos",
  "fieldErrors": { "title": "title 不能为空" }
}
```

## 项目结构

```
src/main/java/com/example/todo/
├── TodoApiApplication.java
├── controller/   TodoController        只做参数绑定与状态码
├── service/      TodoService           业务逻辑与事务
├── repository/   TodoRepository        数据访问
├── entity/       Todo                  数据库实体
├── dto/          TodoRequest/Response  对外契约（不直接暴露 Entity）
└── exception/    统一异常处理
```

## 开发规范

代码约定与改动要求见 [AGENTS.md](AGENTS.md)，技术选型理由见 [docs/DECISIONS.md](docs/DECISIONS.md)，
后续迭代计划见 [docs/ROADMAP.md](docs/ROADMAP.md)。
