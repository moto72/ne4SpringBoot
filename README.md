# Ne4SpringBoot

Ne4SpringBoot 是基于 Spring Boot 的企业应用基础框架，沉淀统一的 Web、数据访问、序列化、异常处理和常用工具能力。4.x 主线面向 Java 21 与 Spring Boot 4，并为后续按需接入 Spring AI Agent Starter 保留清晰边界。

## 当前开发基线

| 项目 | 版本或约定 |
|---|---|
| Ne4SpringBoot | `4.2.1.1` |
| Java | 21 |
| Spring Boot | 4.2.1 |
| Fastjson2 | 2.0.67，继续作为现有 JSON 契约实现 |
| Hutool | 5.8.48 |
| Lombok | 1.18.48 |
| Spring AI | 独立 Starter 按需引入，不进入核心包 |

版本号规则：前三位标识所基于的 Spring Boot 版本，第四位为框架自身的小版本号（例如 Spring Boot 4.2.1 对应框架版本 `4.2.1.1`；同一 Boot 基线下的框架增量依次递增第四位）。

当前基线为 Spring Boot 4.2.1（框架版本 `4.2.1.1`），在 4.1.1.2 的兼容旧 API
`ParameterBean` 链式查询构造能力之上仅做依赖基线升级。Spring Boot 2.x、3.x 项目应继续使用各自兼容版本，
通过分阶段迁移进入 4.x，不建议直接替换依赖后上线。

## 使用方式

框架发布后，业务项目通过 Maven 引入：

```xml
<dependency>
    <groupId>com.tmsps</groupId>
    <artifactId>ne4SpringBoot</artifactId>
    <version>4.2.1.1</version>
</dependency>
```

当前核心包仍提供以下能力：

- `annotation`：数据库映射和框架约定注解。
- `base`：基础 Service 与数据访问入口。
- `orm`：轻量 SQL、分页和结果映射工具。
- `token`：已有 Token 辅助能力。
- `util`：文件、上传、Web、摘要和 JSON 等工具。

Agent 能力将通过独立的 `ne4springboot-agent-spring-boot-starter` 引入。普通业务系统无需承担模型 SDK、向量库和观测组件依赖。

## 本地构建

环境要求：JDK 21、Maven 3.6.3 及以上。

```bash
mvn clean verify
```

发布产物检查：

```bash
mvn -Prelease -Dgpg.skip=true package
```

## 项目文档

- [项目开发知识库导航](docs/项目开发知识库/知识库导航.md)
- [团队开发规范](docs/项目开发知识库/团队开发规范.md)
- [团队宣贯与落地指南](docs/项目开发知识库/团队宣贯与落地指南.md)
- [数据库设计规范](docs/项目开发知识库/数据库设计规范.md)
- [数据模型基础字段规范](docs/项目开发知识库/数据模型基础字段规范.md)
- [框架开发与维护规范](docs/项目开发知识库/框架开发与维护规范.md)
- [架构决策：采用 Spring Boot 4 主线并隔离 Agent 能力](docs/项目开发知识库/架构决策/采用Spring-Boot-4主线并隔离Agent能力.md)
- [代码治理清单](docs/项目开发知识库/代码治理清单.md)
- [贡献指南](CONTRIBUTING.md)
- [变更记录](CHANGELOG.md)
- [版本发布指南](docs/项目开发知识库/版本发布指南.md)

所有依赖升级、兼容性修复和新 Starter 都应遵循框架约定，并通过自动化测试后合入。
