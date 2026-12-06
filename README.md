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
| GET | `/api/todos` | 分页查询列表，支持多维过滤，详见下表 | 200 |
| GET | `/api/todos/counts` | 各视图的待办数量统计 | 200 |
| GET | `/api/todos/{id}` | 查询单条 | 200 |
| POST | `/api/todos` | 新建 | 201（带 Location 头） |
| PUT | `/api/todos/{id}` | 全量更新 | 200 |
| PATCH | `/api/todos/{id}/toggle` | 切换完成状态 | 200 |
| DELETE | `/api/todos/{id}` | 删除 | 204 |

### 列表查询参数

| 参数 | 默认值 | 说明 |
|---|---|---|
| `done` | 不传 | 按完成状态过滤 |
| `keyword` | 不传 | 标题关键词，忽略大小写；`%` 与 `_` 按普通字符处理 |
| `priority` | 不传 | 按重要程度过滤，可重复传参表示多个取值，如 `?priority=HIGH&priority=LOW` |
| `dueDate` | 不传 | 按截止日期精确过滤，格式 `yyyy-MM-dd` |
| `hasDueDate` | 不传 | 是否设置了截止日期 |
| `sort` | `CREATED_AT` | `CREATED_AT` 按创建时间倒序；`DUE_DATE` 按截止日期升序，未设置日期的排在最后 |
| `page` | `0` | 页码，从 0 开始；小于 0 返回 400 |
| `size` | `20` | 每页条数，上限 20；超过上限按 20 处理，小于 1 返回 400 |

多个过滤条件之间是「与」的关系。排序都会以 `id` 作为次级排序键，保证翻页结果稳定、不重不漏。
所有参数取值非法（枚举值不存在、日期格式错误等）统一返回 400。响应结构：

```json
{
  "items": [
    {
      "id": 26,
      "title": "买牛奶",
      "description": "超市买两盒",
      "done": false,
      "priority": "HIGH",
      "dueDate": "2026-12-10",
      "createdAt": "2026-12-07T00:10:50",
      "updatedAt": "2026-12-07T00:10:50"
    }
  ],
  "page": 0,
  "size": 20,
  "total": 26,
  "totalPages": 2
}
```

- `items`：当前页数据；越界页码返回空数组，不报错
- `total`：满足过滤条件的总条数（不是当前页条数）
- `totalPages`：按 `total` 与生效的 `size` 计算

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
- `priority` 可选，取值 `NONE` / `LOW` / `MEDIUM` / `HIGH`，不传默认 `NONE`
- `dueDate` 可选，格式 `yyyy-MM-dd`

### 数量统计

`GET /api/todos/counts` 返回各视图的待办数量，供前端侧边栏展示：

```json
{ "all": 5, "open": 5, "done": 0, "today": 2, "important": 2, "planned": 3 }
```

| 字段 | 含义 |
|---|---|
| `all` | 全部 |
| `open` | 未完成 |
| `done` | 已完成 |
| `today` | 截止日期为当天 |
| `important` | 重要程度为 `HIGH` |
| `planned` | 已设置截止日期 |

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
│                PageResponse          分页响应结构
└── exception/    统一异常处理
```

## 开发规范

代码约定与改动要求见 [AGENTS.md](AGENTS.md)，技术选型理由见 [docs/DECISIONS.md](docs/DECISIONS.md)，
后续迭代计划见 [docs/ROADMAP.md](docs/ROADMAP.md)。
