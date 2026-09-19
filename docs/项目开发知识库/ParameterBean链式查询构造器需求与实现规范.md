# ParameterBean 链式查询构造器需求与实现规范

> 文档状态：已实施  
> 文档版本：1.0  
> 编制日期：2026-09-17  
> 适用版本：Ne4SpringBoot 4.1.x 及后续兼容版本  
> 相关类型：`ParameterBean`、`NeParamList`、`IBaseService`、`BaseMySQLService`

## 1. 背景

现有 `ParameterBean` 将 SQL 分为 `select` 和 `from` 两个可变缓冲区，并提供 `selectSQL`、`fromSQL`、`sqlAppend`、`sqlParameterAppend` 等方法。它可以辅助拼接动态 SQL，但存在以下问题：

- 方法返回 `void`，无法形成连续、可读的链式表达；
- SQL 与参数可以分开传递，调用方容易调整 SQL 后遗漏参数或打乱参数顺序；
- 参数方法主要接收 `String`，不能自然支持整数、时间、枚举代码等 JDBC 参数；
- `parametes` 拼写不规范，生成的访问器含义不直观；
- `sqlAppend` 可以追加任意片段，无法校验 `SELECT`、`FROM`、`WHERE`、`LIMIT` 的调用顺序；
- 固定 SQL 使用它时只是增加代码行数，没有获得真正的条件组合和参数绑定能力；
- `ParameterBean` 不能直接交给 `IBaseService` 执行，调用方仍要拆出 SQL 和参数。

本次改造要把 `ParameterBean` 定位为：**用于构造查询 SQL，并按占位符顺序维护绑定参数的轻量链式构造器**。

## 2. 设计原则

1. **SQL 与参数不可分离维护**：每次追加含占位符的条件时，同时追加对应参数。
2. **固定查询保持简单**：短小、无动态条件的 SQL 可以继续使用文本块，不强制使用构造器。
3. **动态查询优先链式构造**：有多个可选条件、排序或分页限制时使用 `ParameterBean`。
4. **值参数必须绑定**：业务值只能通过 `?` 占位符绑定，不得拼接进 SQL。
5. **标识符必须可信**：字段、表、排序表达式无法作为 JDBC 值参数绑定，只能来自代码常量、枚举或服务端白名单。
6. **调用错误快速失败**：空 SQL 片段、错误调用顺序、占位符数量不匹配和非法分页值必须抛出明确异常。
7. **保持公共 API 兼容**：已发布的旧方法先废弃、后移除，不在兼容版本中直接删除。
8. **不隐藏数据库方言**：第一阶段只负责查询构造，不声称自动兼容所有数据库的分页和关键字差异。

## 3. 建设目标

### 3.1 功能目标

- 提供 `select`、`from`、`where`、`and`、`or`、`orderBy`、`limit`、`offset` 链式方法；
- 所有链式方法返回当前 `ParameterBean`；
- `where`、`and`、`or` 同时接收 SQL 条件和 `Object...` 参数；
- 参数严格按照占位符出现顺序保存；
- 支持通过布尔条件决定是否追加查询条件；
- 提供清晰的 SQL、参数列表和参数数组只读访问方式；
- `IBaseService` 提供直接接收 `ParameterBean` 的常用查询重载；
- 旧 API 行为在兼容周期内保持不变。

### 3.2 非目标

本次不建设以下能力：

- 完整 SQL 语法解析器；
- UPDATE、DELETE、INSERT 通用构造器；
- 自动推导表名、关联关系或实体字段；
- 自动转义来自客户端的字段名、表名和排序字段；
- 自动生成租户及权限条件；
- 自动把 MySQL `LIMIT` 转换为其他数据库分页语法；
- 替代复杂查询的 Repository、视图或专用查询对象。

## 4. 使用场景

### 4.1 固定查询

固定、短小、没有可选条件的查询继续推荐使用 Java 文本块：

```java
String sql = """
        SELECT %s
        FROM agent_model m
        WHERE m.default_flag = ?
          AND m.status = ?
        LIMIT 1
        """.formatted(SAFE_MODEL_COLUMNS);

agent_model model = baseService.findObj(
        agent_model.class,
        sql,
        AgentModelConstant.DEFAULT_FLAG_GLOBAL,
        AgentModelConstant.STATUS_ENABLED);
```

### 4.2 链式查询

需要统一表达结构或后续增加动态条件时，可以使用：

```java
ParameterBean query = ParameterBean
        .select(SAFE_MODEL_COLUMNS)
        .from("agent_model m")
        .where("m.default_flag = ?", AgentModelConstant.DEFAULT_FLAG_GLOBAL)
        .and("m.status = ?", AgentModelConstant.STATUS_ENABLED)
        .limit(1);

agent_model model = baseService.findObj(agent_model.class, query);
```

期望生成：

```sql
SELECT <SAFE_MODEL_COLUMNS>
FROM agent_model m
WHERE m.default_flag = ?
  AND m.status = ?
LIMIT 1
```

期望参数顺序：

```text
[DEFAULT_FLAG_GLOBAL, STATUS_ENABLED]
```

### 4.3 动态条件

```java
ParameterBean query = ParameterBean
        .select(SAFE_MODEL_COLUMNS)
        .from("agent_model m")
        .where("m.status = ?", AgentModelConstant.STATUS_ENABLED)
        .andIf(modelType != null, "m.model_type = ?", modelType)
        .andIf(providerCode != null, "m.provider_code = ?", providerCode)
        .orderBy("m.sort DESC, m.created DESC, m.id DESC")
        .limit(pageSize)
        .offset(offset);
```

可选条件必须由 `andIf`、`orIf` 的显式布尔值决定，不再依赖“参数为 `null` 时猜测是否删除条件”的隐式行为。

## 5. 链式 API 规范

### 5.1 创建入口

```java
public static ParameterBean select(String selectExpression)
```

要求：

- `selectExpression` 不能为空；
- 调用方传入字段列表或聚合表达式，不包含 `SELECT` 关键字；
- 字段表达式必须来自可信代码或白名单；
- 创建后进入 `SELECT` 阶段。

为便于迁移，可以额外提供：

```java
public static ParameterBean selectAll()
```

但业务代码不推荐使用 `SELECT *`，该方法仅用于明确需要全部字段的兼容场景。

### 5.2 FROM

```java
public ParameterBean from(String fromExpression)
```

要求：

- 只能在 `select` 之后调用一次；
- 参数不包含 `FROM` 关键字；
- 表名、别名和 JOIN 基础表达式必须来自可信代码；
- 为空或重复调用时抛出 `IllegalStateException` 或 `IllegalArgumentException`。

### 5.3 JOIN

```java
public ParameterBean join(String joinExpression)
public ParameterBean join(String joinExpression, Object... parameters)
```

要求：

- 只能在 `from` 之后、`where` 之前调用；
- JOIN 条件中的业务值使用占位符绑定；
- 表名和列名不得来自未经校验的客户端输入。

### 5.4 WHERE

```java
public ParameterBean where(String condition, Object... parameters)
public ParameterBean whereIf(boolean include, String condition, Object... parameters)
```

要求：

- `where` 只能调用一次；
- `condition` 不包含 `WHERE` 关键字；
- `whereIf(false, ...)` 不修改 SQL 和参数；
- `whereIf(true, ...)` 与 `where(...)` 行为一致；
- 参数允许为任意 JDBC 支持类型，包括 `null`；
- `null` 是一个明确绑定值，不代表自动删除条件。需要忽略条件时使用 `whereIf`。

### 5.5 AND 与 OR

```java
public ParameterBean and(String condition, Object... parameters)
public ParameterBean andIf(boolean include, String condition, Object... parameters)
public ParameterBean or(String condition, Object... parameters)
public ParameterBean orIf(boolean include, String condition, Object... parameters)
```

要求：

- 只能在已经存在 `where` 条件后调用；
- 方法自动添加 `AND` 或 `OR`，调用方参数不包含连接关键字；
- `include=false` 时既不追加 SQL，也不追加参数；
- 第一阶段不自动改变 AND/OR 优先级；复杂组合必须由调用方在条件片段中显式添加括号。

### 5.6 ORDER BY

```java
public ParameterBean orderBy(String orderExpression)
```

要求：

- 参数不包含 `ORDER BY` 关键字；
- 只能调用一次；
- 排序字段和方向必须来自可信常量、枚举或白名单；
- 禁止直接传入客户端提供的排序字符串；
- 分页查询必须使用唯一字段兜底，例如：

```sql
m.sort DESC, m.created DESC, m.id DESC
```

### 5.7 LIMIT 与 OFFSET

```java
public ParameterBean limit(int limit)
public ParameterBean offset(long offset)
```

要求：

- `limit` 必须大于 `0`，并受框架统一最大分页大小限制；
- `offset` 必须大于等于 `0`；
- 数值经类型和范围校验后由构造器生成，不接受字符串；
- `offset` 只能在 `limit` 存在时使用；
- 第一阶段生成 MySQL 风格 `LIMIT n OFFSET n`，其他数据库由方言层扩展，不能宣称自动兼容。

### 5.8 结果访问

```java
public String getSQL()
public List<Object> getParameters()
public Object[] getParameterValues()
```

要求：

- `getSQL()` 返回规范化空格后的完整 SQL；
- `getParameters()` 返回不可修改视图或副本；
- `getParameterValues()` 返回数组副本；
- 调用方不能通过返回值修改构造器内部参数；
- SQL 中不得输出绑定参数值；
- `toString()` 不得输出敏感参数，默认只输出 SQL 结构和参数数量。

## 6. SQL 与参数绑定规则

### 6.1 顺序

每次追加 SQL 片段时，参数按该片段中占位符从左到右的顺序追加。最终参数顺序必须与最终 SQL 的占位符顺序完全一致。

示例：

```java
ParameterBean query = ParameterBean
        .select("m.id")
        .from("agent_model m")
        .where("m.tenant_id = ?", tenantId)
        .and("m.status = ?", status)
        .and("m.model_type IN (?, ?)", firstType, secondType);
```

参数顺序必须为：

```text
[tenantId, status, firstType, secondType]
```

### 6.2 占位符校验

- 每个片段中有效 `?` 占位符数量必须与参数数量一致；
- 校验器必须忽略字符串字面量、被引用标识符和 SQL 注释中的 `?`；
- 数量不一致时，在构造阶段抛出 `IllegalArgumentException`；
- 异常信息包含方法名和占位符、参数数量，不包含参数实际值。

### 6.3 NULL

- `where("m.deleted_at = ?", null)` 表示保留条件并绑定 `null`；但 SQL 空值判断通常应显式写为 `IS NULL`；
- 不再复用 `NeParamList` 中“空值参数可能删除动态条件”的语义；
- 需要跳过条件时必须使用 `whereIf`、`andIf` 或 `orIf`；
- 新链式 API 内部使用能够保留 `null` 的有序参数集合。

### 6.4 安全边界

以下内容不能作为值参数绑定，必须来自可信代码或白名单：

- SELECT 字段及表达式；
- 表名、Schema 名和别名；
- JOIN 表达式中的标识符；
- ORDER BY 字段和排序方向；
- SQL 函数、操作符和关键字。

任何来自 HTTP、消息、Prompt、模型输出或外部配置的标识符，都必须先映射到服务端枚举或白名单，禁止原样进入构造器。

## 7. IBaseService 集成规范

第一阶段至少新增以下重载：

```java
public <T> T findObj(Class<T> clazz, ParameterBean query);

public List<Map<String, Object>> findList(ParameterBean query);

public <T> List<T> findList(Class<T> clazz, ParameterBean query);
```

实现只负责委托现有 JDBC 查询能力：

```java
public <T> T findObj(Class<T> clazz, ParameterBean query) {
    Objects.requireNonNull(query, "query must not be null");
    return findObj(clazz, query.getSQL(), query.getParameterValues());
}
```

要求：

- `query` 为空时快速失败；
- 执行前进行最终结构和占位符校验；
- 不在 BaseService 中拼接额外 SQL；
- 不记录实际参数值；
- 保持现有 `findObj(Class<T>, String, Object...)` 等方法可用。

分页重载不纳入第一阶段。待 `limit/offset` 和数据库方言策略稳定后，再评估统一分页接口。

## 8. 内部实现规范

### 8.1 数据结构

推荐使用：

```java
private final StringBuilder sql;
private final List<Object> parameters;
private QueryPhase phase;
```

其中 `QueryPhase` 至少包含：

```java
SELECT, FROM, JOIN, WHERE, ORDER_BY, LIMIT, OFFSET
```

每个方法校验当前阶段并推进到合法阶段。不得依赖调用者自行记忆正确顺序。

### 8.2 可变性与线程安全

- `ParameterBean` 是方法内使用的可变构造器，不保证线程安全；
- 禁止作为 Spring 单例 Bean 的可变字段共享；
- 一个查询创建一个实例，执行后不建议继续修改或复用；
- 文档和类型 Javadoc 必须明确线程安全边界。

### 8.3 空格与格式

- 构造器负责在 SQL 子句之间添加一个必要空格；
- 调用方不需要依赖片段头尾空格；
- SQL 输出不要求美化换行，但必须稳定、可预测且无关键字粘连；
- 测试断言以规范化后的固定 SQL 为准。

### 8.4 参数不可泄漏

- 禁止在 `toString()`、debug 日志和异常消息中输出参数值；
- 不提供包含实参替换后的“完整 SQL”；
- 排查问题时只能记录 SQL 模板、参数数量、traceId 和受控类型信息。

## 9. 向后兼容规范

现有以下方法至少保留一个正式发布周期：

```java
selectSQL(String)
fromSQL(String)
sqlAppend(String)
sqlParameterAppend(String, String)
sqlParametersAppend(String, String...)
sqlAppendLike(String, String)
sqlAppendMoreLike(String, String...)
getSelectSQL()
getFromSQL()
```

处理方式：

1. 旧方法标记 `@Deprecated`；
2. Javadoc 写明替代 API 和计划移除版本；
3. 旧方法尽量委托新实现，但必须保持已有 SQL 和空值处理行为；
4. 新增正确命名的 `getParameters()`、`getParameterValues()`；
5. 如果已发布 `getParametes()`，必须暂时保留并标记废弃；
6. 不在本次改造中同时改变 `NeParamList` 的旧动态条件语义；
7. 通过兼容测试确认旧调用的 SQL 和参数行为未变化。

## 10. 异常规范

| 场景 | 建议异常 | 信息要求 |
| --- | --- | --- |
| SQL 片段为空 | `IllegalArgumentException` | 指明方法名，不输出参数值 |
| 方法调用顺序错误 | `IllegalStateException` | 指明当前阶段和允许操作 |
| 占位符与参数数量不一致 | `IllegalArgumentException` | 输出两个数量，不输出参数值 |
| 重复调用唯一子句 | `IllegalStateException` | 指明重复的子句 |
| `limit <= 0` 或超过上限 | `IllegalArgumentException` | 指明允许范围 |
| `offset < 0` | `IllegalArgumentException` | 说明必须非负 |
| 执行空查询对象 | `NullPointerException` 或统一参数异常 | 明确 `query` 不能为空 |

不得捕获以上编程错误后继续执行，也不得返回空 SQL 或 `null` 掩盖问题。

## 11. 代码与注释规范

- `ParameterBean` 类型 Javadoc 必须说明用途、适用场景、线程安全边界、作者和时间标签；
- 每个公共方法必须说明参数、返回值、异常和安全边界；
- 使用 `StringBuilder`，不继续使用没有共享线程需求的 `StringBuffer`；
- 移除仅为生成可变 setter 而使用的 `@Data`，避免外部绕过状态校验直接替换内部结构；
- 不暴露可修改的 `StringBuilder` 或参数集合；
- 新增代码遵守项目格式和命名规范；
- 变更同步更新知识库、变更记录和工作记录。

## 12. 测试要求

### 12.1 正常流程

- `select + from` 生成正确 SQL；
- `where + and + or` 按调用顺序生成 SQL；
- 多个不同类型参数按顺序保存；
- `orderBy + limit + offset` 生成稳定结果；
- `findObj(Class, ParameterBean)` 正确委托现有查询方法。

### 12.2 动态条件

- `andIf(false, ...)` 不增加 SQL 和参数；
- `andIf(true, ...)` 同时增加 SQL 和参数；
- 多个条件交替启用时，参数顺序与最终 SQL 一致；
- 显式 `null` 参数能够保留，不触发旧的隐式删条件逻辑。

### 12.3 异常路径

- 空 `select`、`from`、条件和排序表达式被拒绝；
- 未调用 `from` 就调用 `where` 被拒绝；
- 未调用 `where` 就调用 `and` 或 `or` 被拒绝；
- 重复 `where`、`orderBy`、`limit` 被拒绝；
- 占位符与参数数量不一致被拒绝；
- 非法 `limit` 和 `offset` 被拒绝；
- 返回的参数列表不可被外部修改。

### 12.4 安全测试

- 用户输入作为参数时只出现在参数集合中，不进入 SQL 模板；
- 恶意字符串、引号、注释符和 SQL 关键字作为参数时不改变 SQL 结构；
- `toString()`、异常和日志不输出参数值；
- 标识符白名单示例覆盖非法排序字段和非法排序方向。

### 12.5 兼容测试

- 旧 `selectSQL/fromSQL/sqlAppend` 生成结果保持不变；
- 旧 `sqlParameterAppend`、Like 方法和空值语义保持不变；
- 旧 `getParametes()` 在兼容周期内仍可调用；
- 现有全部框架回归测试继续通过。

## 13. 验收标准

功能只有同时满足以下条件才能验收：

- 示例链式代码可以编译并生成预期 SQL；
- SQL 和参数由同一个 `ParameterBean` 实例维护；
- `IBaseService` 可以直接接收 `ParameterBean` 执行单对象和列表查询；
- 所有值参数使用 JDBC 占位符绑定；
- 动态条件通过显式 `If` 方法控制，不使用 `null` 猜测；
- 调用顺序、空片段、参数数量和分页范围能够快速失败；
- 参数集合不可由外部修改，日志和异常不泄漏参数值；
- 旧公共 API 至少保留一个正式发布周期并有废弃说明；
- 新增和兼容测试全部通过；
- 执行 `mvn clean verify` 成功；
- README、知识库、变更记录和工作记录同步更新。

## 14. 分阶段实施建议

### 第一阶段：链式核心

- 完成 `select/from/where/and/or/orderBy/limit/offset`；
- 完成 `whereIf/andIf/orIf`；
- 完成有序参数保存、占位符校验和只读访问；
- 增加单元测试。

### 第二阶段：查询服务集成

- 为 `IBaseService` 和 `BaseMySQLService` 增加 `ParameterBean` 查询重载；
- 增加委托和集成测试；
- 在一个真实查询中试点替换并检查可读性。

### 第三阶段：兼容迁移

- 旧 API 标记废弃并补充替代示例；
- 搜索各业务项目使用情况；
- 完成至少一个发布周期的兼容观察；
- 根据迁移结果决定旧 API 移除版本。

## 15. 实施决策

4.1.1.2 已按以下决策实施：

1. 第一阶段 `limit/offset` 明确生成 MySQL 方言；
2. 框架统一最大 `limit` 为 1000；
3. 使用框架内轻量占位符扫描器，不新增 SQL 解析依赖；
4. 允许构建没有 `where` 的查询；
5. 同时交付 `findObj` 和两个 `findList` 重载；
6. 旧 API 至少保留至 4.1.1.3，移除前仍需评估业务迁移情况；
7. 不可变 `SqlQuery` 执行对象延后评估。
