# 变更记录

本文记录 Ne4SpringBoot 各版本的重要变更。版本发布前应把 `Unreleased` 内容归入正式版本号。版本号规则：前三位标识所基于的 Spring Boot 版本，第四位为框架自身小版本号（例如 Spring Boot 4.2.1 对应框架版本 `4.2.1.1`）。

## Unreleased

### 阶段 3 工程化与能力增强（默认保持既有行为）

- WP-3.1：`Ne4AutoConfiguration` 在存在 `JdbcTemplate` 与 `NamedParameterJdbcTemplate` Bean 时自动注册默认 `IBaseService`（`BaseMySQLService`），业务工程无需 `@ComponentScan("com.tmsps.ne4springboot")` 即可注入；过渡期保留 `BaseMySQLService` 的 `@Service`，以 `@ConditionalOnMissingBean(IBaseService.class)` 避免与组件扫描重复注册，业务自定义 `IBaseService` Bean 时优先生效。
- WP-3.2：逻辑删除生效范围补齐：开启 `ne4.orm.logical-delete-enabled=true` 且实体存在 `@NeStatus` 字段时，带实体类参数的 `findList(Class, ...)`、`findObj(Class, ...)` 入口（含 `Object...`、`NeParamList`、`ParameterBean` 委托路径）与新增的 `pageinate(Class, Page, String, String, Object...)` / `pageinate(Class, Page, String, String, NeParamList)` 默认重载自动在顶层 WHERE 追加 `<状态列> <> -100`（插入位置在顶层 `GROUP BY`/`HAVING`/`ORDER BY`/`LIMIT`/`FOR UPDATE`/`UNION`/分号之前）；关闭开关或实体无状态字段时 SQL 逐字节不变。无实体类参数的原始 SQL / Map 返回入口不猜测表名、不自动改写，仍需业务显式过滤。
- WP-3.3 + WP-3.7：元数据缓存改用 `ClassValue` 与实体类弱关联（类卸载时自动释放，避免 ClassLoader 泄漏），保留按「实体类 + `ne4.orm.inherited-fields` 开关状态」命中与 `invalidate`/`clear` 失效能力；新增按实体预生成并缓存的 SQL（INSERT、普通/乐观锁 UPDATE、按主键 SELECT、物理/逻辑删除、NamedParameter INSERT/UPDATE）；字段与无参构造器在构建期一次开启访问权限并复用规范 Field/Constructor 实例，移除运行期反复 `setAccessible`；继承链遮蔽字段通过 `EntityMetadata.getShadowedFields()` 暴露（子类字段覆盖父类字段并保留父类声明位置，映射结果与既有 SQL 不变）。
- WP-3.4：`EntityRowMapper` 基于元数据预计算字段-列键，并在首次映射时缓存列标签到字段的列索引，后续行复用不再重复扫描与归一化列标签；`findList` / `findObj` 等带类型查询对非 `DataModel` 的 DTO / `record` 复用 Spring `DataClassRowMapper`；`findById` 改用元数据生成的显式列 SQL（`MySQLUtil.getSelectExplicitSQL`，保留逻辑删除过滤与原有返回语义），`EntityRowMapper` 与 `ORMUtil` 共用缓存的无参构造器。
- WP-3.5 + WP-3.6：`saves` 改为按实体类型分组、按 `ne4.orm.batch-size`（默认 500）分批调用 `JdbcTemplate.batchUpdate`，主键生成与 `@Uniqueness` 查重规则与 `save` 一致，整批同一事务、失败回滚；`IBaseService` 新增 `default int deleteByIds(...)`（`BaseMySQLService` 覆写为按批 `IN` 查询，开启逻辑删除且实体含 `@NeStatus` 时转为状态更新）与 `default int[] updateBatch(...)` 别名；`Page` 新增 `searchCount`（默认 `true`，设为 `false` 时带 `Page` 参数的分页入口跳过 COUNT，按结果是否满页设置 `haveNext`/`last`）；新增 keyset 分页 `seek(...)`（支持 `List`/数组排序键、`ParameterBean` 与带实体类重载，多取一条判断下一页，校验排序键白名单并拒绝查询中已有 `LIMIT`，不执行 COUNT）及公共类 `SeekSupport`（keyset 分页实现）；新增公共方法 `MySQLUtil.appendTopLevelCondition(String sql, String condition)`，用于在 SQL 顶层 WHERE 追加条件，插入位置保持在顶层 `GROUP BY`/`HAVING`/`ORDER BY`/`LIMIT`/`FOR UPDATE`/`UNION`/分号之前；现有 5 个 `pageinate` 重载签名与 `Page.totalRow` 保持不变。
- WP-3.8：修正 `findById`/`findObj` 的 `Class<T>` 泛型关联（擦除签名不变，保持二进制兼容）；新增 `findOptionalById` 与 `getById`（找不到抛 `NEServiceException`）；新增规范命名 `paginate(...)` 重载，旧拼写 `pageinate(...)` 委托新方法并标 `@Deprecated`；新增公共类型 `PageResult<T>`（`records`/`total`/`page`/`size` 与计算得到的 `hasNext`/`hasPrevious`）；`Page` 新增 `isFirst()`/`setFirst(...)` 规范别名（不改变旧 JSON 字段名 `frist`/`last`/`haveNext` 等）；各主包新增 JSpecify `package-info.java`（`@NullMarked`），`IBaseService` 可空查询方法标注 `@Nullable`。
- WP-3.9：新增公共类型 `SortWhitelist`（允许列/别名映射、方向仅 `asc`/`desc`、拒绝注入与未知字段，支持 `resolve`/`tryResolve`/`resolveAll`/`toOrderBy`）；新增 `@ConfigurationProperties("ne4.upload")` 的 `Ne4UploadProperties`（`base-path`、`img-suffixes`/`video-suffixes`/`txt-suffixes`、`max-file-size`/`max-total-size`，默认与历史一致、配额默认不限制），自动配置据此创建 `LocalStorageService`；`StorageService`/`LocalStorageService`/`UploadUtil` 新增魔数校验（JPEG/PNG/GIF/BMP/WEBP/FLV/AVI/MP4/文本）、上传校验与大小配额（单文件与总配额）、基于根目录的 `resolvePath` 防穿越能力；旧有 `UploadUtil` 入口与 `StorageServiceTest`/`UploadSecurityTest` 行为保持兼容。
- WP-3.10：新增 Testcontainers MySQL 8 集成测试 `MySql8IntegrationIT`（test 作用域依赖 `testcontainers-junit-jupiter`、`testcontainers-mysql`、`mysql-connector-j`，复用 Boot BOM 版本），覆盖附录 P1~P7、CRUD、`@Column` 读写、继承字段、类型转换、批量保存/更新、`deleteByIds`、分页/keyset、逻辑删除/乐观锁与事务回滚；通过 `maven-failsafe-plugin` 在 `verify` 阶段执行，支持 `-DskipITs` 跳过，无 Docker 环境通过 `disabledWithoutDocker = true` 自动跳过；连接信息完全由 Testcontainers 动态分配，不提交固定地址或凭据；CI `build-and-test` 任务在 `mvn -B clean verify` 中执行 IT 并归档 failsafe 报告。
- WP-3.11：新增 JMH 基准类 `MetadataCacheBenchmark`（test 作用域依赖 `jmh-core`、`jmh-generator-annprocess` 1.37）与基准报告 `docs/基准报告-WP-3.11-元数据缓存.md`，量化元数据缓存、预生成 SQL 缓存相对每次反射扫描的耗时收益（本地采样：字段扫描约 41 ns/op vs 未缓存约 201 ns/op，约 4.9×；预生成 INSERT SQL 约 34 ns/op）。
- WP-3.13：新增 `ArchitectureTest`（test 作用域依赖 `archunit-junit5` 1.4.1）：主代码禁止调用 `Throwable.printStackTrace`、ORM 包不得依赖 `jakarta.servlet`/`org.springframework.web`/`org.springframework.http`、异常包不得反向依赖 ORM，并校验映射异常不泄露字段值。
- WP-3.12：引入 `spring-boot-configuration-processor`（provided，编译期生成 `META-INF/spring-configuration-metadata.json`）；新增 JaCoCo（prepare-agent 与 verify 报告）、CycloneDX（package 阶段生成 `target/bom.json` 并附加 SBOM）、japicmp（`breakBuildOnBinaryIncompatibleModifications=false` 告警模式，默认 `-Djapicmp.skip=true` 跳过，提供旧版本基线后可 `-Djapicmp.skip=false` 启用）、Spotless（提供 `spotless:apply`/`spotless:check`，不绑定默认生命周期）与 `.github/dependabot.yml`（Maven 与 GitHub Actions 按周更新）；测试构建的 Mockito agent 参数改为 `@{argLine}` 以兼容 JaCoCo 注入。

### 兼容性修复（V-10 ~ V-12）

- V-10：恢复 `ParameterBean` 的三个 public setter（`setParametes(NeParamList)`、`setSelect(StringBuffer)`、`setFrom(StringBuffer)`）以保持二进制兼容；字段仍保留 `@Setter(AccessLevel.NONE)`，手写 setter 复用 `requireLegacyMode` 守卫：legacy 模式下正常赋值，链式模式下抛 `IllegalStateException` 并提示迁移到 `where(...)`/`and(...)`/`whereIf(...)`/`andIf(...)` 或 `ParameterBean.select(...).from(...)`。
- V-11：`IBaseService` 的 `findList(ParameterBean)`、`findList(Class<T>, ParameterBean)`、`findObj(Class<T>, ParameterBean)` 改为 `default` 方法，为未覆写的下游自定义实现类提供二进制兼容；默认实现抛出 `UnsupportedOperationException`（提示自定义实现需覆写，`BaseMySQLService` 已提供实现），`BaseMySQLService` 的覆写实现保持不变。
- 泛型变更说明：`IBaseService.findById`、`findObj(String, Class)`、`findObj(String, Object[], Class)` 的参数泛型由 `Class<? extends DataModel>` 收紧为 `Class<T>`。该调整属**源码不兼容但二进制兼容**（类型擦除后的描述符不变，已编译调用方无需重新编译；源码中若以 `Class<? extends DataModel>` 变量调用会编译失败，改用具体实体类型即可）：

  ```java
  // 旧写法：变量类型过宽，升级后源码编译可能失败
  Class<? extends DataModel> modelClass = getModelClass();
  DataModel first = baseService.findObj("select * from t", modelClass);

  // 迁移写法：使用具体实体类型（已编译的旧调用方二进制兼容）
  Order first = baseService.findObj("select * from t", Order.class);
  Order byId = baseService.findById(id, Order.class);
  ```

### 兼容性修复（V-13）

- V-13：`IBaseService` 的 5 个旧拼写 `pageinate(...)` 方法保持抽象契约（与 `4.1.1.1` 一致），新增的 `paginate(...)` 为 `default` 单向委派到 `pageinate(...)`；`BaseMySQLService` 内部链路仍走 `pageinate(...)`，下游覆写行为不变，同时消除 `paginate`/`pageinate` 互相委托的递归隐患与覆写被内部链路绕过的风险。

### 测试修复（V-14）

- V-14：`MySql8IntegrationIT` 的 `ItItem.status` 补上 `@NeStatus`，使逻辑删除用例在真实 MySQL 8 容器中真正走状态更新路径（此前缺注解导致 `deleteById` 走物理删除，该用例从未验证逻辑删除写路径）；`LogicalDeleteScopeTest` 新增用例覆盖 `MySQLUtil.getDelRealSQL` 在开关开启/关闭两种情况下的返回 SQL（此前该写路径无任何测试覆盖）。

## 4.2.1.1 - 2026-12-30

### 依赖升级

- 升级 Spring Boot `4.2.0` → `4.2.1`；随之升级 Spring Framework `7.1.0` → `7.1.1`、Lombok 与 AspectJ（均由 Spring Boot 4.2.1 BOM 统一管理）。
- 升级 `fastjson2` `2.0.64` → `2.0.67`（标准版，不使用 `.android8` 变体）、`hutool` `5.8.47` → `5.8.48`（保持 5.8.x，不跨大版本）。
- Tomcat 由显式覆盖 `11.0.29` 改为由 Spring Boot 4.2.1 BOM 管理的 `11.0.30`（`11.0.30 >= 11.0.29`，满足既有移除条件），移除 `pom.xml` 中 `tomcat-embed-core`、`tomcat-embed-el`、`tomcat-embed-websocket` 的显式覆盖以及 `<tomcat.version>` 属性与相关注释；移除后由 Boot BOM 统一管理 Tomcat 版本。

### 阶段 2 新特性（默认保持既有行为）

- WP-2.1：新增 `Ne4AutoConfiguration` 与 `Ne4Properties`（前缀 `ne4`），经 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` 自动注册；四个既有开关改由自动配置从 Spring `Environment` 统一注入，未构造 `BaseMySQLService`（仅用静态工具类或自定义 `IBaseService`）时 `application.yml` 开关同样生效。未配置任何 `ne4.*` 时默认值与优先级（Environment > 系统属性 > 环境变量 > 默认值）保持不变。
- WP-2.2：新增不可变 `EntityMetadata` 与 `EntityMetadataCache`（缓存键 = 实体类 + 当前 `ne4.orm.inherited-fields` 开关状态），`ClassUtil` 的 `getClassFields`/`getIdField`/`getColumnName`/`getTableName`/`getInsertableFields`/`getPropertyName` 等反射方法改为走缓存，公共方法签名与行为不变；返回集合均为不可变视图，开关 setter/`configure` 会清理缓存。
- WP-2.3：新增 `EntityRowMapper<T>`（实现 `RowMapper<T>`），按结果集列标签 + `@Column(name)`（大小写/下划线兼容）直接映射并复用 `OrmMappingSupport` 转换与失败语义；`BaseMySQLService.findList(String, Class)` 与 `MySQLUtil.fillPojoByResultSet` 改用该映射器，方法签名与异常/日志语义不变。
- WP-2.4：新增开关 `ne4.orm.safe-paging`（默认 `false`）与 `ne4.orm.max-page-size`（默认 `1000`，仅安全分页开启时生效）。开启后：COUNT 使用 `SELECT COUNT(*) FROM (select ... ) ne4_count` 子查询包装并剥离顶层 `ORDER BY`（正确统计 `GROUP BY`）；`sqlExceptSelect` 含顶层 `LIMIT` 时抛 `IllegalArgumentException`；`pageSize` 超过上限（按上限拒绝）抛 `IllegalArgumentException`；`Page` 新增 `long total` 精确总行数（`totalRow` 按 int 范围饱和兼容）；`BaseMySQLService.countSql(String, String)` 为可覆写 COUNT 入口；关闭时生成的 SQL 与参数与旧行为逐字节一致。
- WP-2.5：`IBaseService` 新增 `default int[] batchUpdate(List<? extends DataModel>)`（不破坏下游实现类），`BaseMySQLService` 覆写为基于 `JdbcTemplate.batchUpdate` 的批量更新（`@Transactional`，整批失败抛异常并回滚，不返回部分成功）；参数非法时抛 `IllegalArgumentException`。
- WP-2.6：新增 `StorageService` 接口与默认实现 `LocalStorageService`（持有上传根路径与不可变后缀白名单）；`Ne4AutoConfiguration` 默认注册 `StorageService` Bean（可被业务自定义 Bean 覆盖）并在容器初始化完成后注册到 `UploadUtil`。`UploadUtil.getUploadPath`/`MatchType`/`isAllowedSuffix` 改为委托当前 `StorageService`；未启用自动配置或未注入 Bean 时使用内置默认实现，行为与历史一致；旧字段 `_MEDIA_*`、`BASEPATH` 仍保持内部不读取。
- WP-2.7：五个元数据注解落地，开关默认全部关闭（关闭时行为与 SQL 与历史逐字节一致）：
  - `@Permissions`：`ne4.security.permissions-enabled`（默认 `false`）；开启时由切面调用业务提供的 `PermissionResolver` Bean 校验 `name`/`follow`，缺失 Bean 时启动 fail-fast，无权限抛 `NEServiceException`。
  - `@NeTokenCheck`：`ne4.web.token-check-enabled`（默认 `false`）；开启时由切面调用业务提供的 `TokenStore.tryAcquire(token, expireSeconds)`，重复提交抛 `NEServiceException`，缺失 Bean 时启动 fail-fast。
  - `@NeVersion`：`ne4.orm.optimistic-lock-enabled`（默认 `false`）；开启时 `update`/`updateTemplate` 排除版本字段普通赋值并追加 `<版本列> = <版本列> + 1` 与 `and <版本列> = ?`，受影响行数不为 1 抛 `NEServiceException`，成功后自增对象版本号。
  - `@NeStatus`：`ne4.orm.logical-delete-enabled`（默认 `false`）；开启时 `MySQLUtil.getSelectSQL`（`findById`）附加 `<状态列> <> -100` 过滤，`MySQLUtil.getDelRealSQL`（`deleteById`）转为 `<状态列> = -100` 更新；自定义 SQL 仍需业务自行过滤。
  - `@Uniqueness`：`ne4.orm.uniqueness-enabled`（默认 `false`）；开启时 `save`/`saveTemplate`/`update`/`updateTemplate` 写入前按非空值查重（更新排除自身主键），命中抛 `NEServiceException`。
  - 五个注解的 Javadoc 与《框架使用手册》已同步为实现语义 + 开关说明。

### 依赖安全

- 将传递依赖 `org.apache.tomcat.embed:tomcat-embed-core`、`tomcat-embed-el`、`tomcat-embed-websocket` 统一覆盖为 `11.0.29`（Spring Boot 4.2.0 BOM 原管理为 `11.0.27`；`tomcat-annotations-api` 当前不在依赖树中），修复 CRITICAL 漏洞 `CVE-2026-118028` / `GHSA-hjgg-fgrg-v37h`（Apache Tomcat RewriteValve `[F]`/`[G]`/`[R]` 规则匹配不停止处理）；仅调整构件版本，不改变任何行为语义。后续升级 Spring Boot 时若 BOM 已包含 `>= 11.0.29`，可移除该覆盖。

  > 本库已不再显式覆盖 Tomcat，依赖 Spring Boot BOM 管理（4.2.1 起为 `11.0.30`）。使用旧版 Spring Boot 的下游项目仍会解析到受影响版本，需升级到 Spring Boot `4.2.1` 及以上，或在自身 `dependencyManagement` 中覆盖 `org.apache.tomcat.embed:tomcat-embed-core`、`tomcat-embed-el`、`tomcat-embed-websocket` 三个构件至 `11.0.29` 及以上；否则下游仍会解析到受影响版本。

### 其它收口（第四轮 R-3/R-4/R-5）

- R-3：`pom.xml` 的 `mockito.version` 显式属性保留并加注“升级 Spring Boot 必须同步核对更新”，同时在《框架开发与维护规范》4.2 写明原因（BOM 属性不会导入本 POM，遗漏会导致 surefire `-javaagent` 指向不存在的 jar）。
- R-4：映射异常与 WARN 日志的 cause 定位改为首个既非 `com.tmsps.ne4springboot` 框架帧、又非 JDK 帧（`java.`/`javax.`/`jdk.`/`sun.`）的业务或第三方库堆栈位置；找不到时回退首个非 JDK 帧，仍不包含原始 message。
- R-5：CI 工作流补充 `GITLEAKS_LICENSE` 可选 Secret（私有组织仓库需要）与 OSV-Scanner `--lockfile=./pom.xml` 支持说明；若远端运行失败，替代方案为 `actions/dependency-review-action`（仅 PR）或 `org.owasp:dependency-check-maven`。

### 工程化与文档（WP-6 文档、测试与门禁）

- 《框架使用手册》更新：《框架使用手册》中 `@NeStatus`、`@NeVersion`、`@Permissions`、`@NeTokenCheck`、`@Uniqueness` 明确标注“当前仅为元数据、框架未实现”；补充 4.2.0.x 行为开关与生效范围、`updateOrThrow`、`handleSql` 支持范围、`ChkUtil`/`WebUtil`/`FileUtil`/`UploadUtil`/`DistUtil`/`MD5Util`/`LockUtil` 行为说明与旧 API 迁移清单。
- `Permissions`、`NeTokenCheck`、`NeVersion`、`NeStatus`、`Uniqueness` 注解 Javadoc 同步标注“仅为元数据、框架未实现”。
- `src/test/resources/application.properties` 删除内网 IP 与明文口令，改为环境变量占位（`NE4_TEST_DB_URL`/`NE4_TEST_DB_USER`/`NE4_TEST_DB_PASSWORD`），驱动类名改为 `com.mysql.cj.jdbc.Driver`。
- `MySQLTest`、`ModelTest`、`NeParamTest`、`ResultBeanTest` 补齐断言，不再仅打印控制台输出。
- 新增 `.github/workflows/ci.yml`：JDK 21 构建与测试（`mvn -B clean verify`）、gitleaks 密钥扫描、OSV-Scanner 依赖漏洞扫描。
- `maven-surefire-plugin` 通过 `argLine` 显式挂载 Mockito agent（`mockito-core` 5.24.0），消除 JDK 21 动态加载警告。
- 方言类 `DMSQLUtil`、`RDJCSQLUtil`、`SqlServerUtil` 标记 `@Deprecated`，Javadoc 写明与 `MySQLUtil` 的差异（S5）。

### 行为修正（WP-5 工具类与 API 细节）

- `ChkUtil.getInteger` 捕获 `NumberFormatException` 并做 `int` 范围校验，格式非法或越界时返回默认值（`getInteger("99999999999")` 不再抛异常）。
- `ChkUtil.in(String, String...)` 改用 `Objects.equals`，`in(null, ...)` 不再抛 `NullPointerException`。
- `ChkUtil.isMobile` 改为「11 位数字且以 1 开头 + 可配置前缀白名单」，默认覆盖 13~19 号段（含 166、199）；新增 `ChkUtil.setMobilePrefixes(String...)`，入参为空或非法时恢复默认。
- `WebUtil` 新增 `getExistingSession()`（内部 `getSession(false)`，不存在时返回 `null` 且不创建会话）；`getSession()` 行为不变。
- `FileUtil` 新增 `readString(String)`（UTF-8，保留换行符）；`FileToString` 标记 `@Deprecated` 并保持原有丢弃换行的拼接语义。
- `DistUtil` 修正单位注释：`getDistance` 实际返回「米」而非 KM；新增 `haversine(...)` 大圆距离方法，返回值单位同为米。
- `MD5Util` 整体标记 `@Deprecated`，明确禁止用于新口令与签名，仅限历史数据比对（《框架使用手册》对应说明随 WP-6 手册更新落地）。

### 行为修正（WP-4 文件与上传止血）

- `FileUtil.getTdCode` 校验 `videoId` 必须为单段名称（拒绝 `/`、`\`、`.`/`..`、绝对路径与多段路径），且解析后的文件父目录必须等于目标目录，否则抛 `IllegalArgumentException`。
- 新增 `FileUtil.deleteRecursively(Path root, Path target)`：`target` 规范化后必须严格位于 `root` 之内，越界（含 `..`、绝对路径、兄弟前缀目录、root 自身）返回 `false` 且不删除任何内容。
- `FileUtil.DelDir` 补充 Javadoc：仅能删除空目录或文件，非空返回 `false`；递归删除目录树请使用 `deleteRecursively(root, target)`。
- 新增 `UploadUtil.MEDIA_IMG_SUFFIXES`/`MEDIA_VIDEO_SUFFIXES`/`MEDIA_TXT_SUFFIXES` 不可变白名单常量，内部 `MatchType` 改用新常量；旧 `_MEDIA_IMG`/`_MEDIA_VIDEO`/`_MEDIA_TXT` 字段与 `BASEPATH` 保持原签名（`public static String`，`BASEPATH` 非 final）并标记 `@Deprecated`，保证二进制兼容（R-1）。
- `_MEDIA_*` 与 `BASEPATH` 仅保留签名与取值以保证二进制兼容，**内部不再读取**：`MatchType` 读取不可变常量 `MEDIA_*_SUFFIXES`，`getUploadPath` 使用内部路径前缀常量；运行时改写这些旧字段不再影响 `MatchType`/`getSuffixType`/`getUploadPath` 的分类与路径结果（R-8）。
- 迁移路径（R-8）：需要自定义后缀白名单时，改用 `UploadUtil.isAllowedSuffix(fileName, ".jpg", ".webp")` 自行校验，分类目录逻辑由业务自行判断。
- 显式警告（R-8）：升级后若项目原先通过改写 `UploadUtil.BASEPATH` 指定上传根目录，该改写不再生效；`getUploadPath` / `FileUtil.getTdCode` 会退化为 `File.separator` 前缀（Linux 下为 `/pic/...` 这类根目录绝对路径），可能导致写入失败或写到非预期目录。必须改为由业务自行拼接上传根目录。
- 新增 `UploadUtil.isAllowedSuffix(String fileName, String... allowedSuffixes)` 后缀白名单校验；`UploadUtil.getRealPath` 标记 `@Deprecated`，说明嵌入式容器下可能返回 `null` 且不建议写入 Web 应用目录。
- `FileUtil.DelAllFilesOnDir(String)` 与 `FileUtil.DleALLFiles(File)` 标记 `@Deprecated`，Javadoc 指向 `deleteRecursively(Path root, Path target)` 并说明无根目录约束的越权删除风险（R-2）。

### 行为修正（WP-3b 写操作参数校验开关与配置注入）

- 新增开关 `ne4.orm.strict-arguments`：默认 `true`（`update`/`updateTemplate` 空对象或空主键、`deleteById` 空主键抛 `IllegalArgumentException`）；设为 `false` 时退回旧返回值（`update` 返回 `0`，`updateTemplate`/`deleteById` 返回 `-1`，空主键继续执行旧 SQL）并输出 WARN。迁移方式：存量项目若依赖旧返回值，配置 `ne4.orm.strict-arguments=false` 过渡，再逐步适配异常语义。
- `findById(null)` 保持旧行为返回 `null`（仅日志提示），已在 Javadoc 注明与写操作校验的差异。
- 开关读取优先级调整为：Spring `Environment`（`BaseMySQLService` 构造时注入）> 系统属性 > 环境变量 > 默认值。`OrmMappingSupport` 增加静态 setter `setStrictMapping`/`setInheritedFields`/`setStrictArguments`，`SqlLogger` 增加 `setLogParameterValues`，覆盖全部四个开关（`ne4.orm.strict-mapping`、`ne4.orm.inherited-fields`、`ne4.orm.strict-arguments`、`ne4.sql.log-parameter-values`）。

### 行为修正（WP-1b 映射转换补丁）

- 数值转换不再静默截断：目标为整数类型时，带小数部分或超出目标范围的值在严格模式抛 `NeMappingException`，宽松模式输出 WARN 并跳过该字段（`true` 时严格）。
- 浮点目标精确性校验（N4）：整数来源转 `Double`/`Float` 时必须是精确表示（如 `9007199254740993L → Double`、`16777217L → Float` 视为有损），严格模式抛 `NeMappingException`、宽松模式 WARN 跳过；小数来源允许常规浮点舍入。
- `TINYINT(1)` 等数值 `0`/`1` 可无损转换为 `Boolean`，其余数值仍视为不支持。
- 映射异常信息与 WARN 日志不再拼接原始异常 message，只包含异常类型名与 cause 首个非 JDK 堆栈位置（`类名:行号`），避免枚举/日期解析等原始消息带出字段值（N5）。
- 新增 `ClassUtil.trySetClassVal(Field, Object, Object)` 返回 boolean；`ClassUtil.setClassVal` 签名（`void`）与行为不变，`DataModel.setValtoField` 与 `ORMUtil` 内部改用 `trySetClassVal`，宽松模式写入失败返回 `false`（N2）。
- 新增开关 `ne4.orm.inherited-fields`：默认 `true`（沿继承链映射父类字段）；设为 `false` 时仅映射当前类声明字段，适用于父类字段不在子表中的场景。
- 配置注入范围说明（N6）：`application.yml` 中的 `ne4.*` 开关仅在 `BaseMySQLService` 被 Spring 实例化、构造注入 `Environment` 时生效；只用静态工具类或自定义 `IBaseService` 实现时需改用系统属性/环境变量或静态 setter（阶段 2 由自动配置补齐）。`configure(Environment)` 会清除未配置键的静态覆盖，回退到系统属性/环境变量/默认值。

### 行为修正（WP-2b 动态条件补丁）

- `NeParamTools.handleSql` 定位 `AND`/`WHERE` 关键字与占位符时跳过引号与注释区段（`--`、`#`、块注释），修复字符串字面量或注释含关键字时条件被截断的问题。
- 移除空值条件后的空白归一化不再折叠行注释后的换行，避免后续 `WHERE` 被并入注释导致过滤条件整体失效。
- 链式 `ParameterBean` 中访问 `getParametes()`，或检测到旧 `NeParamList` 参数非空时抛 `IllegalStateException`，防止写入被静默忽略。
- 复杂条件保护（N1）：`handleSql` 支持范围限定为「`WHERE` + `AND` 串联的扁平条件」的 SELECT 查询，不支持 OR、括号组、子查询条件，也不用于 UPDATE/DELETE；待移除片段含 OR、条件后连接 OR、片段括号不配平，或移除后 `WHERE` 无剩余条件时抛 `IllegalStateException` 且不做任何删除，异常信息提示“复杂条件请迁移至 ParameterBean.whereIf/andIf”。
- 链式守卫加固（N3）：`ParameterBean` 的 `parametes`/`select`/`from` 关闭 Lombok setter；旧参数容器检测改为按 `NeParamList.getParamList().size()` 判断，仅含 null 参数的容器同样拦截。
- 补充“参数数量多于占位符时安全中断”的回归用例（Q3）。

### 行为修正（WP-3 日志脱敏与写操作语义）

- 新增 `SqlLogger`：SQL 日志默认只输出 SQL 模板、参数个数与参数类型；新增开关 `ne4.sql.log-parameter-values`，默认 `false`，仅显式设为 `true` 时输出参数值。
- `NeParamList.toString()` 只输出参数数量。
- `update`、`updateTemplate`、`deleteById` 对空对象、空主键统一抛 `IllegalArgumentException`；`IBaseService` 新增 `updateOrThrow(DataModel)`，受影响行数不为 1 时抛 `NEServiceException`。
- `LockUtil.asserts` 标记 `@Deprecated`，Javadoc 指向 `updateOrThrow`。

### 行为修正（WP-2 动态条件与查询入口）

- 链式 `ParameterBean` 中混用旧拼接方法（`selectSQL`/`fromSQL`/`sqlAppend`/`sqlParameterAppend`/`sqlParametersAppend`/`sqlAppendLike`/`sqlAppendMoreLike`）抛 `IllegalStateException`，异常信息写明 `whereIf`/`andIf` 等替代方案；旧模式行为不变。
- `BaseMySQLService.findObj(Class, String, NeParamList)` 补齐 `NeParamTools.handleSql` 处理。
- `NeParamTools.handleSql` 忽略 `WHERE`/`AND` 关键字大小写与任意空白分隔，并归一化移除空值条件后留下的空白。
- `MySQLUtil`、`DMSQLUtil`、`RDJCSQLUtil`、`SqlServerUtil` 的 `getCntSql` 改为定位括号深度为 0 且不在引号/注释中的顶层 `FROM`，不再使用 `lastIndexOf("FROM")` 截取；缺少 `FROM` 时抛 `IllegalArgumentException`。
- `NeParamList`、`NeParamTools` 标记 `@Deprecated`，Javadoc 与异常信息指向 `ParameterBean.whereIf`/`andIf`。

### 行为修正（WP-1 映射层止血）

- 新增 `NeMappingException`（继承 `NEServiceException`）；`src/main` 不再使用 `printStackTrace`，反射与映射失败在严格模式下抛出异常。
- `ClassUtil.getClassFields` 过滤 `static`、`transient`、合成字段，并沿继承链收集父类字段（父类字段优先）。
- 无 `@PK` 时仅在 `id`、`<表名>_id` 中推断主键，推断不到抛 `NeMappingException`。
- 结果集与 Map 读映射支持 `@Column(name)`，匹配忽略大小写及下划线/驼峰差异；赋值前按字段类型转换。
- `BaseMySQLService.saveTemplate` 复用 `getInsertableFields` 与 `@Column(name)`，遵守 `insertable=false`。
- SQL 生成器遇到空字段列表或“仅主键可更新”时抛 `IllegalArgumentException`。
- 新增开关 `ne4.orm.strict-mapping`：默认 `true`（严格，抛 `NeMappingException`）；设为 `false` 时映射失败输出 WARN 并跳过该字段。

## 4.2.0.1 - 2026-12-29

### 基线升级

- 升级 Spring Boot 到 4.2.0，框架版本号提升为 `4.2.0.1`。
- 本提交仅固化依赖基线，不含任何行为语义修改；后续整改按 WP 独立提交。

## 4.1.1.2 - 2026-09-17

### 新增

- `ParameterBean` 新增 SELECT、FROM、JOIN、WHERE、AND、OR、ORDER BY、LIMIT 和 OFFSET 链式构造能力。
- 新增显式动态条件方法 `whereIf`、`andIf` 和 `orIf`，并支持任意 JDBC 参数类型及显式 `null`。
- `IBaseService` 与 `BaseMySQLService` 新增直接执行 `ParameterBean` 的对象和列表查询重载。

### 兼容与安全

- 保留旧 `ParameterBean` 字段访问器和拼接方法，旧方法进入弃用观察期，不早于 4.1.1.3 移除。
- 构造阶段校验调用顺序、空片段、占位符数量和分页范围；占位符扫描忽略引号及 SQL 注释中的问号。
- 参数访问返回副本或不可修改集合，`toString()` 和新增查询日志不输出实际参数值。

## 4.1.1.1 - 2026-09-07

### 基线升级

- 主线升级到 Java 21、Spring Boot 4.1.1。
- Fastjson2 升级到 2.0.64，并保留已有长整型与全字符串序列化契约。
- Hutool 升级到 5.8.47，Lombok 升级到 1.18.46。
- Maven 编译、测试、源码、Javadoc、签名、发布和 Enforcer 插件升级。
- 发布通道从已停止服务的 OSSRH 迁移到 Sonatype Central Publisher Portal。
- 启用默认测试执行，并限制构建 JDK 为 21。

### 行为修正

- 修复 `NeParamList.add(Object[])` 复用同一个参数对象导致空值状态串扰的问题。
- 修复 `WebUtil.getResponse()` 返回对象错误，并保留旧拼写方法作为兼容入口。
- 文件和上传工具改用 UTF-8、NIO 与精确扩展名匹配。
- MD5 输入统一使用 UTF-8；文档明确禁止将其用于新密码和签名设计。
- ORM 更新 SQL 统一遵守 `@UpdateIgnore` 与 `Column(updateable=false)`。
- ORM 插入 SQL 和参数列表统一遵守 `Column(insertable=false)`。
- 修复 `Column.name` 为空时生成空列名，以及命名参数把数据库列名误当 Bean 属性名的问题。
- `BaseMySQLService` 支持构造器注入，同时保留无参构造器兼容历史代码。
- 修复零记录分页时页码可能变为 0，以及空对象保存先触发空指针的问题。

### 文档

- 新增框架开发与演进约定、贡献指南和架构决策记录。
- 明确 Spring AI Agent 采用独立 Starter 按需接入。
