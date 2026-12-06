# 开发规范（AGENTS.md）

本文件记录项目的开发约定，供开发者和代码辅助工具共同遵守。
`CLAUDE.md` 是内容一致的副本，两份需同步修改。

## 1. 技术栈

- Java 17，Spring Boot 3.4.x，Maven
- Spring Data JPA + H2 内存数据库
- Jakarta Bean Validation 做入参校验
- 测试：JUnit 5 + Mockito + MockMvc

未经讨论不更换技术栈，不新增依赖。

## 2. 分层约定

```
controller  只做参数绑定、校验、状态码，不写业务逻辑
service     业务逻辑与事务边界，@Transactional(readOnly = true) 为默认
repository  只放数据访问，不放业务判断
dto         对外暴露的请求/响应，用 record；不要把 Entity 直接返回给前端
exception   统一异常处理，所有错误响应走 GlobalExceptionHandler
```

## 3. 代码规范

- 命名用英文，注释和错误提示用中文
- 构造器注入，不用 `@Autowired` 字段注入
- 不引入 Lombok，保持零魔法注解
- 改动要小：一个阶段只做一件事，不夹带无关重构

## 4. 改动后的验证要求

1. 跑 `mvn -B test`，必须全部通过
2. 新增或修改的接口，必须有对应的测试用例
3. 改了错误响应格式或状态码，必须同步更新 README 的接口表
4. 说明改动时给出实际执行的命令与实际输出

## 5. 禁止事项

- 禁止在配置文件里写死密钥、账号、密码
- 禁止把 `ddl-auto` 改成 `create` 或 `create-drop`（会清库）
- 禁止跳过测试（`-DskipTests`）交付
- 禁止为了"让它先跑起来"而删掉校验或异常处理
