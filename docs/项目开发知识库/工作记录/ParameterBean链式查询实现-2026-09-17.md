# ParameterBean 链式查询实现工作记录

## 2026-09-17

- 作者：Codex
- 版本：Ne4SpringBoot 4.1.1.2，Spring Boot 基线保持 4.1.1。
- 完成内容：实现 ParameterBean 链式查询、状态顺序校验、参数绑定、动态条件、排序及 MySQL 分页。
- 服务集成：IBaseService 和 BaseMySQLService 新增一个对象查询与两个列表查询重载。
- 兼容策略：保留 Lombok 生成的旧字段访问器和全部旧拼接方法；旧方法只标记弃用，不改变历史空值及拼接行为。
- 安全处理：业务值只进入参数集合；占位符扫描忽略引号、反引号和 SQL 注释；参数集合不可修改；toString 和相关日志不输出参数值。
- 实施决策：limit 上限为 1000；允许无 WHERE 查询；旧 API 不早于 4.1.1.3 移除；不可变 SqlQuery 延后评估。
- 测试覆盖：正常链式流程、动态条件、显式 null、占位符扫描、非法顺序、分页边界、参数只读、敏感值保护、旧 API 兼容及 Service 重载。
- 验证结果：`mvn clean verify` 成功，30 个测试全部通过（0 失败、0 错误、0 跳过）；发布配置本地校验成功，并生成主 JAR、源码 JAR 和 Javadoc JAR，未执行签名或上传。
