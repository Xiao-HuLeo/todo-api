# 技术决策记录

只记录已经确定的决策。每个决策包含：决定了什么、为什么、什么情况下可以推翻。

## D1 · 技术栈：Java 17 + Spring Boot 3.4.x + Maven

- 决定：后端使用 Java 与 Spring Boot，构建工具使用 Maven。
- 理由：Spring Boot 是企业级后端的主流方案，生态成熟、资料充分；Maven 与 Spring Boot 集成最顺。
- 可推翻条件：出现明确需要更换语言或框架的场景，例如项目转为纯前端工具。

## D2 · 数据库使用 H2 内存库

- 决定：开发期使用 H2 内存数据库，进程重启后数据清空。
- 理由：零安装成本，便于本地开发与测试；通过 Spring Data JPA 访问，后续替换数据库的改动面很小。
- 可推翻条件：需要持久化数据时，迁移至 PostgreSQL，并改用 Flyway 管理建表脚本。

## D3 · 不引入 Lombok

- 决定：实体类手写 getter / setter，不使用 Lombok。
- 理由：保持零编译期魔法注解，减少构建期报错来源，代码所见即所得。
- 可推翻条件：实体数量增长到样板代码明显拖慢开发效率时。

## D4 · 对外契约使用 DTO record

- 决定：请求与响应分别使用 `TodoRequest`、`TodoResponse`（record），不直接暴露 JPA 实体。
- 理由：避免数据库结构泄漏到 API；修改表结构时不会破坏已有接口。
- 可推翻条件：基本不会推翻。

## D5 · 统一错误响应格式

- 决定：所有异常经 `GlobalExceptionHandler` 转换为统一的 `ErrorResponse`
  （timestamp / status / error / message / path / fieldErrors）。
- 理由：调用方只需处理一种错误结构；字段级校验错误单独放在 `fieldErrors` 中，便于定位。
- 可推翻条件：需要兼容既有的外部错误码规范时。

## D6 · 列表查询在数据库侧完成（Specification + Pageable）

- 决定：过滤、排序、分页全部下推到数据库，使用 `JpaSpecificationExecutor` 与 `Pageable`，
  不再在 Service 层用 stream 做内存过滤。
- 理由：内存过滤与分页无法同时成立——先全量加载再过滤会让 `total` 失真，页大小也失去意义。
  改为数据库侧查询后，无论数据量多大，单次查询只取一页数据。
- 可推翻条件：查询条件复杂到 Specification 难以维护时，可改用自定义 `@Query` 或 QueryDSL。

## D7 · 列表响应统一为分页结构

- 决定：`GET /api/todos` 始终返回 `PageResponse`（items / page / size / total / totalPages），
  不再返回裸数组；`size` 上限 20，超限按 20 处理，`page`、`size` 取值非法返回 400。
- 理由：带 `total` 才能支撑前端页码；统一结构避免调用方区分"分页/不分页"两种返回类型。
  上限用于防止单次请求拉取过多数据。
- 可推翻条件：需要兼容只接受数组的既有调用方时，可增加 `?unpaged=true` 之类的开关。

## D8 · 分页排序补 id 作为次级排序键

- 决定：排序固定为 `createdAt DESC, id DESC`。
- 理由：批量写入时 `createdAt` 可能出现相同值，仅按时间排序会导致翻页时出现重复或遗漏。
  `id` 唯一且单调，补作次级键可保证分页结果稳定。
- 可推翻条件：基本不会推翻。

## D9 · 重要程度采用四级枚举，默认 NONE

- 决定：`Todo.Priority` 取值为 `NONE` / `LOW` / `MEDIUM` / `HIGH`，新建待办默认 `NONE`。
- 理由：三级模型缺少"未设置"这一状态，导致"没想好重要程度"与"中等重要"无法区分。
  引入 `NONE` 后默认值与"用户未做任何选择"一致，不再需要靠 `null` 表达缺失。
- 可推翻条件：需要与只支持三级的外部系统对接时，可在接口层做映射，不改动枚举本身。

## D10 · 过滤条件收敛为 TodoQuery，列表支持多维筛选

- 决定：列表接口的过滤参数统一封装为 `TodoQuery`（done / keyword / priorities / dueDate / hasDueDate / sort），
  Service 只接收该对象，不再逐个传参；`priority` 支持重复传参表示多个取值。
- 理由：过滤维度增加到 5 个后，继续用位置参数会让方法签名难以阅读，调用方也容易传错顺序。
  收敛为对象后，新增维度只需加字段，不影响已有调用。
- 可推翻条件：过滤维度继续增长到需要动态组合时，可改为统一的 `filters` 键值对结构。

## D11 · 排序在 Criteria 查询内构造，不用 Pageable 的 Sort

- 决定：排序通过 `criteriaQuery.orderBy(...)` 显式构造，`Pageable` 只负责分页、不携带 sort。
  「未设置截止日期的排到最后」用 `case when dueDate is null then 1 else 0` 表达式实现。
- 理由：Spring Data JPA 的 Criteria 查询不支持 `Sort.Order.nullsLast()`，
  调用时会抛 `UnsupportedOperationException`（实测 3.4.5 版本）。
  由于所有查询都走 Specification，排序放在 Specification 内可以一并处理空值位置。
- 可推翻条件：改用 `@Query` 或 QueryDSL 后，可直接用数据库原生的 `NULLS LAST` 语法，届时可移除 case 表达式。

## D12 · 侧边栏计数走独立统计接口

- 决定：新增 `GET /api/todos/counts`，一次返回全部视图的数量；前端不再为每个视图各发一次列表请求。
- 理由：视图增加到 6 个后，逐个请求会造成 6 次往返；统计接口在数据库侧用 count 完成，不传输列表数据。
- 可推翻条件：视图数量继续增长且彼此统计口径差异很大时，可拆分为按需查询。
