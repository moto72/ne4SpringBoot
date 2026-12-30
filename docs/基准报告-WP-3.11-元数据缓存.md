# WP-3.11 元数据缓存与预编译 SQL 基准报告

- 日期：2026-12-30
- 代码版本：`4.x.c`（WP-3.11 所在提交）
- 运行环境：Windows 10 x64，JDK 21.0.6，单线程，未固定 CPU 频率
- 基准入口：`src/test/java/com/tmsps/ne4SpringBoot/benchmark/MetadataCacheBenchmark.java`
  （JMH 注解：`@Benchmark`、`@BenchmarkMode(AverageTime)`、`@OutputTimeUnit(NANOSECONDS)`、
  3 次预热 × 1s、5 次测量 × 1s、`@Fork(1)`）

## 1. 目的

量化 WP-3.3（元数据 `ClassValue` 缓存 + 预生成 SQL 缓存 + 消除运行期反复 `setAccessible`）
相对“每次调用重新反射扫描字段/拼装 SQL”的收益，为后续性能回归提供参考基线。

## 2. 测试场景与结果

使用与 JMH 基准类相同的实体 `BenchEntity`（4 个业务字段：`id`、`name`、`status`、`created`），
在相同 JVM 内预热 100,000 次后测量 500,000 次，记录单次调用平均耗时（ns/op）：

| 场景 | 平均耗时（ns/op） | 说明 |
| --- | ---: | --- |
| `EntityMetadataCache.get(BenchEntity.class)`（缓存命中） | 45.09 | 读取开关状态 + ClassValue 命中 + 原子数组读取 |
| `ClassUtil.getClassFields(BenchEntity.class)`（缓存命中） | 41.21 | 直接返回不可变字段列表 |
| `MySQLUtil.getInsSQL(BenchEntity.class)`（预生成 SQL 缓存） | 33.98 | 直接返回元数据中预生成的 INSERT SQL |
| `MySQLUtil.getUpdateSQL(BenchEntity.class)`（预生成 SQL 缓存） | 72.52 | 含乐观锁开关判断与缓存变体选择 |
| 未缓存基线：每轮重新 `getDeclaredFields()` + 注解扫描 | 200.96 | 模拟改造前反射扫描路径（不含 SQL 字符串拼接） |

折算：字段扫描路径缓存后约 **41 ns/op**，未缓存反射扫描基线约 **201 ns/op**（约 **4.9×** 加速）；
SQL 生成路径直接返回预生成字符串（约 **34 ns/op**），不再重复分配 `StringBuilder` 与扫描注解。

> 说明：以上为本地等价循环采样结果，用于验证量级与缓存收益；正式压测可在 CI 或开发机使用
> JMH 基准类运行 `org.openjdk.jmh.Main MetadataCacheBenchmark`（开启 JMH annotation processor）获得
> 更严格的统计结果。缓存收益主要来自消除每行/每次 SQL 生成的反射数组复制、注解扫描与字符串分配。

## 3. 运行方式

在 IDE 中启用 `jmh-generator-annprocess` 注解处理器后运行：

```bash
mvn -B test-compile
java -cp "target/classes;target/test-classes;<依赖类路径>" org.openjdk.jmh.Main MetadataCacheBenchmark
```

Linux/macOS 将类路径分隔符 `;` 替换为 `:`；依赖类路径可通过
`mvn -q dependency:build-classpath -Dmdep.outputFile=cp.txt` 获取。

## 4. 结论

- 元数据缓存命中路径稳定在约 40~45 ns/op，且 `ClassValue` 与实体类弱关联，不阻止类卸载。
- 预生成 SQL 直接返回不可变字符串，避免运行期重复拼接；开关切换只改变缓存变体选择，
  不重建元数据（继承开关切换时按设计失效重建）。
- 字段访问权限在元数据构建期一次性打开并复用规范 `Field`/`Constructor` 实例，
  运行期不再反复调用 `setAccessible`，避免多线程下权限来回切换的竞态风险。
