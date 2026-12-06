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

## D6 · 列表过滤在 Service 层实现

- 决定：`done`、`keyword` 过滤目前在 Service 层用 stream 完成，暂不引入 JPA Specification。
- 理由：数据量小、逻辑简单，先保证可读性。
- 可推翻条件：引入分页后必须调整——分页与内存过滤无法同时成立，需改为数据库侧查询。
