# ADR-0001：采用 Spring Boot 4 主线并隔离 Agent 能力

- 状态：已接受
- 日期：2026-09-07

## 背景

Ne4SpringBoot 需要继续支持已有 Spring Boot 2.x、3.x 客户项目，同时为新的客户 Agent 应用提供 Spring AI 能力。若把 Spring AI 直接加入原有核心包，会让普通业务项目承担模型、向量存储和自动配置依赖，也会放大 Spring Boot 大版本兼容成本。

## 决策

1. 新开发主线采用 Java 21、Spring Boot 4.1.x。
2. Ne4SpringBoot 核心包继续保留 Fastjson2 和现有业务开发能力。
3. Spring AI 通过独立 Agent Starter 按需接入，主线对应 Spring AI 2.0.x。
4. 模型厂商和向量数据库依赖由最终应用选择，Agent Starter 不默认绑定具体实现。
5. Spring Boot 2.x、3.x 存量系统优先通过独立 Agent 服务接入；确需进程内接入时使用单独兼容线。

## 影响

- 普通业务应用升级 Ne4SpringBoot 时不会自动引入 AI 依赖。
- Agent 能力可以独立迭代、扩缩容和回滚。
- 团队需要维护明确的兼容矩阵，并分别验证不同 Spring Boot 大版本。
- Spring Boot 4 升级需处理 Starter 模块调整、Servlet 6.1 和第三方扩展兼容性。
