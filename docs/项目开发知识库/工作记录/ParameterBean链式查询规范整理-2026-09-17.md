# ParameterBean 链式查询规范整理工作记录

## 2026-09-17

- 作者：Codex
- 完成内容：核对 `ParameterBean`、`NeParamList`、`NeParamTools`、`IBaseService` 和现有回归测试，编制 ParameterBean 链式查询构造器的功能需求与实现规范。
- 核心方案：链式 API 返回当前构造器；SQL 条件与 `Object` 参数同步追加；动态条件使用显式 `If` 方法；BaseService 直接接收 ParameterBean；旧 API 至少保留一个正式发布周期。
- 安全边界：业务值使用 JDBC 占位符；字段、表和排序表达式只能来自可信常量或白名单；日志、异常和 `toString()` 不输出参数值。
- 涉及文件：`docs/项目开发知识库/ParameterBean链式查询构造器需求与实现规范.md`、`docs/项目开发知识库/知识库导航.md`、本工作记录。
- 范围控制：本次只编写需求与实现规范，未修改 `ParameterBean` 或 BaseService 代码。
- 验证结果：本地 Markdown 链接检查和 `git diff --check` 通过；`mvn clean verify` 构建成功，23 个测试全部通过（0 失败、0 错误、0 跳过）。
