package com.tmsps.ne4SpringBoot.benchmark;

import java.lang.reflect.Field;
import java.util.concurrent.TimeUnit;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

import com.tmsps.ne4springboot.annotation.Column;
import com.tmsps.ne4springboot.annotation.PK;
import com.tmsps.ne4springboot.annotation.Table;
import com.tmsps.ne4springboot.orm.ClassUtil;
import com.tmsps.ne4springboot.orm.EntityMetadataCache;
import com.tmsps.ne4springboot.orm.MySQLUtil;
import com.tmsps.ne4springboot.orm.model.DataModel;

/**
 * WP-3.11 JMH 基准：量化元数据缓存与预编译 SQL 缓存的收益。
 * <p>
 * 运行方式（需已生成 target/classes 与 target/test-classes）：
 * {@code java -cp "target/classes;target/test-classes;<deps>" org.openjdk.jmh.Main MetadataCacheBenchmark}
 * <p>
 * 基准报告见 {@code docs/基准报告-WP-3.11-元数据缓存.md}。
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(1)
public class MetadataCacheBenchmark {

    private static final int ITERATIONS = 1_000;

    @Benchmark
    public Object cachedMetadataLookup() {
        return EntityMetadataCache.get(BenchEntity.class);
    }

    @Benchmark
    public Object cachedInsertSql() {
        return MySQLUtil.getInsSQL(BenchEntity.class);
    }

    @Benchmark
    public Object cachedUpdateSql() {
        return MySQLUtil.getUpdateSQL(BenchEntity.class);
    }

    @Benchmark
    public Object cachedFieldList() {
        return ClassUtil.getClassFields(BenchEntity.class);
    }

    /**
     * 未缓存基线：每轮重新反射扫描 declaredFields 并收集注解字段（模拟改造前的反射路径）。
     */
    @Benchmark
    public int rawReflectionFieldScan() {
        int count = 0;
        for (int round = 0; round < ITERATIONS; round++) {
            Field[] declared = BenchEntity.class.getDeclaredFields();
            for (Field field : declared) {
                if (field.isSynthetic() || java.lang.reflect.Modifier.isStatic(field.getModifiers())
                        || java.lang.reflect.Modifier.isTransient(field.getModifiers())) {
                    continue;
                }
                if (field.isAnnotationPresent(Column.class)) {
                    count++;
                }
            }
            count += declared.length;
        }
        return count;
    }

    /**
     * 改造前的 SQL 生成基线：每次通过 ClassUtil 反射拼接 INSERT SQL（当前已走缓存，此方法用于
     * 对比每次重复拼装 StringBuilder 的开销，主要观察字段扫描/字符串分配差异）。
     */
    @Benchmark
    public String rebuildInsertSqlString() {
        StringBuilder sb = new StringBuilder("insert into ne4_bench(");
        java.util.List<String> columns = ClassUtil.getInsertablePropertyNames(BenchEntity.class);
        for (int i = 0; i < columns.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append('`').append(columns.get(i)).append('`');
        }
        sb.append(") values (");
        for (int i = 0; i < columns.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append('?');
        }
        return sb.append(')').toString();
    }

    @Table("ne4_bench")
    public static class BenchEntity extends DataModel {
        private static final long serialVersionUID = 1L;
        @PK
        private Long id;
        @Column(name = "user_name")
        private String name;
        private Integer status;
        private Long created;
    }
}
