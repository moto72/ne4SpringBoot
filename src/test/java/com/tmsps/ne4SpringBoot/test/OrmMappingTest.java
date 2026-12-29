package com.tmsps.ne4SpringBoot.test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;

import com.tmsps.ne4springboot.annotation.Column;
import com.tmsps.ne4springboot.annotation.PK;
import com.tmsps.ne4springboot.annotation.Table;
import com.tmsps.ne4springboot.base.BaseMySQLService;
import com.tmsps.ne4springboot.exception.NeMappingException;
import com.tmsps.ne4springboot.orm.ClassUtil;
import com.tmsps.ne4springboot.orm.MySQLUtil;
import com.tmsps.ne4springboot.orm.ORMUtil;
import com.tmsps.ne4springboot.orm.OrmMappingSupport;
import com.tmsps.ne4springboot.orm.model.DataModel;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

/**
 * WP-1 映射层止血回归测试：对应评审附录 P1~P5 与 SQL 生成边界。
 */
class OrmMappingTest {

    @AfterEach
    void resetStrictSwitch() {
        System.clearProperty(OrmMappingSupport.STRICT_MAPPING_PROPERTY);
        System.clearProperty("ne4.orm.inherited-fields");
    }

    @Test
    void lossyNumericConversionsFollowStrictSwitch() {
        Map<String, Object> decimal = new HashMap<>();
        decimal.put("id", 1L);
        decimal.put("count", new BigDecimal("3.14"));
        NeMappingException fractional = assertThrows(NeMappingException.class,
                () -> ORMUtil.fillMapToBean(Typed.class, decimal));
        assertFalse(fractional.getMessage().contains("3.14"));

        Map<String, Object> overflow = new HashMap<>();
        overflow.put("id", 1L);
        overflow.put("amount", 3000000000L);
        NeMappingException overflowError = assertThrows(NeMappingException.class,
                () -> ORMUtil.fillMapToBean(Typed.class, overflow));
        assertFalse(overflowError.getMessage().contains("3000000000"));

        System.setProperty(OrmMappingSupport.STRICT_MAPPING_PROPERTY, "false");
        Typed lenient = ORMUtil.fillMapToBean(Typed.class, decimal);
        assertNotNull(lenient);
        assertNull(lenient.getFieldValByName("count"));
        Typed lenientOverflow = ORMUtil.fillMapToBean(Typed.class, overflow);
        assertNotNull(lenientOverflow);
        assertNull(lenientOverflow.getFieldValByName("amount"));
    }

    @Test
    void numericZeroAndOneConvertToBoolean() {
        assertEquals(Boolean.TRUE, fillTyped("flag", Integer.valueOf(1)).getFieldValByName("flag"));
        assertEquals(Boolean.FALSE, fillTyped("flag", Integer.valueOf(0)).getFieldValByName("flag"));
        assertEquals(Boolean.TRUE, fillTyped("flag", 1L).getFieldValByName("flag"));
        assertEquals(Boolean.FALSE, fillTyped("flag", 0L).getFieldValByName("flag"));
        assertThrows(NeMappingException.class, () -> fillTyped("flag", 2L));
    }

    @Test
    void exceptionMessageAndWarnLogDoNotExposeFieldValues() {
        Map<String, Object> enumRow = new HashMap<>();
        enumRow.put("id", 1L);
        enumRow.put("state", "SECRET-ENUM-VALUE");
        NeMappingException enumError = assertThrows(NeMappingException.class,
                () -> ORMUtil.fillMapToBean(EnumRow.class, enumRow));
        assertNoSecret(enumError, "SECRET-ENUM-VALUE");
        assertFalse(enumError.getMessage().contains("No enum constant"));
        assertTrue(enumError.getMessage().matches("(?s).*[A-Za-z_$][\\w.$]*:\\d+.*"),
                "异常信息应包含 cause 首个代码位置: " + enumError.getMessage());
        assertFalse(enumError.getMessage().contains("com.tmsps.ne4springboot"),
                "异常定位应指向框架之外的调用方/库代码: " + enumError.getMessage());
        assertLocationOutsideJdkAndFramework(enumError.getMessage());

        Map<String, Object> dateRow = new HashMap<>();
        dateRow.put("id", 1L);
        dateRow.put("happenedAt", "SECRET-DATE");
        NeMappingException dateError = assertThrows(NeMappingException.class,
                () -> ORMUtil.fillMapToBean(Typed.class, dateRow));
        assertNoSecret(dateError, "SECRET-DATE");
        assertTrue(dateError.getMessage().matches("(?s).*[A-Za-z_$][\\w.$]*:\\d+.*"),
                "异常信息应包含 cause 首个代码位置: " + dateError.getMessage());
        assertFalse(dateError.getMessage().contains("com.tmsps.ne4springboot"),
                "异常定位应指向框架之外的调用方/库代码: " + dateError.getMessage());
        assertLocationOutsideJdkAndFramework(dateError.getMessage());

        Logger logger = (Logger) LoggerFactory.getLogger(OrmMappingSupport.class);
        Level original = logger.getLevel();
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        logger.setLevel(Level.DEBUG);
        System.setProperty(OrmMappingSupport.STRICT_MAPPING_PROPERTY, "false");
        try {
            ORMUtil.fillMapToBean(EnumRow.class, enumRow);
            ORMUtil.fillMapToBean(Typed.class, dateRow);
            assertFalse(appender.list.isEmpty());
            for (ILoggingEvent event : appender.list) {
                String message = event.getFormattedMessage();
                assertFalse(message.contains("SECRET-ENUM-VALUE"), message);
                assertFalse(message.contains("SECRET-DATE"), message);
                assertTrue(message.matches("(?s).*[A-Za-z_$][\\w.$]*:\\d+.*"),
                        "WARN 日志应包含 cause 首个代码位置: " + message);
                assertFalse(message.contains("com.tmsps.ne4springboot"),
                        "WARN 定位应指向框架之外的调用方/库代码: " + message);
                assertLocationOutsideJdkAndFramework(message);
            }
        } finally {
            logger.detachAppender(appender);
            appender.stop();
            logger.setLevel(original);
        }
    }

    @Test
    void setClassValKeepsVoidSignatureAndTrySetClassValReturnsBoolean() throws Exception {
        Method setClassVal = ClassUtil.class.getMethod("setClassVal", Field.class, Object.class, Object.class);
        assertEquals(void.class, setClassVal.getReturnType());
        Method trySetClassVal = ClassUtil.class.getMethod("trySetClassVal", Field.class, Object.class, Object.class);
        assertEquals(boolean.class, trySetClassVal.getReturnType());

        Typed typed = new Typed();
        Field countField = ClassUtil.getClassFields(Typed.class).stream()
                .filter(f -> f.getName().equals("count")).findFirst().orElseThrow();
        assertTrue((boolean) trySetClassVal.invoke(null, countField, typed, 7L));
        assertEquals(7L, typed.getFieldValByName("count"));
        setClassVal.invoke(null, countField, typed, 8L);
        assertEquals(8L, typed.getFieldValByName("count"));
    }

    @Test
    void lossyFloatingConversionsFollowStrictSwitch() {
        Map<String, Object> largeIntegral = new HashMap<>();
        largeIntegral.put("id", 1L);
        largeIntegral.put("ratio", 9007199254740993L);
        NeMappingException doubleError = assertThrows(NeMappingException.class,
                () -> ORMUtil.fillMapToBean(Typed.class, largeIntegral));
        assertFalse(doubleError.getMessage().contains("9007199254740993"));

        Map<String, Object> floatLoss = new HashMap<>();
        floatLoss.put("id", 1L);
        floatLoss.put("factor", 16777217L);
        assertThrows(NeMappingException.class, () -> ORMUtil.fillMapToBean(Typed.class, floatLoss));

        Map<String, Object> exact = new HashMap<>();
        exact.put("id", 1L);
        exact.put("ratio", 12L);
        exact.put("factor", 1.5d);
        Typed typed = ORMUtil.fillMapToBean(Typed.class, exact);
        assertEquals(12.0d, typed.getFieldValByName("ratio"));
        assertEquals(1.5f, typed.getFieldValByName("factor"));

        System.setProperty(OrmMappingSupport.STRICT_MAPPING_PROPERTY, "false");
        Typed lenient = ORMUtil.fillMapToBean(Typed.class, largeIntegral);
        assertNull(lenient.getFieldValByName("ratio"));
    }

    @Test
    void setValtoFieldPropagatesWriteFailureInLenientMode() {
        System.setProperty(OrmMappingSupport.STRICT_MAPPING_PROPERTY, "false");
        Typed typed = new Typed();
        assertFalse(typed.setValtoField("count", "not-a-number-secret"));
        assertNull(typed.getFieldValByName("count"));
        assertTrue(typed.setValtoField("count", 5L));
        assertEquals(5L, typed.getFieldValByName("count"));
    }

    @Test
    void inheritedFieldsSwitchExcludesParentColumnsMissingFromChildTable() {
        System.setProperty("ne4.orm.inherited-fields", "false");
        List<String> names = ClassUtil.getClassFields(Child.class).stream().map(Field::getName)
                .collect(Collectors.toList());
        assertEquals(List.of("name"), names);
        assertEquals("insert into child(`name`) values (?)", MySQLUtil.getInsSQL(Child.class));
    }

    private static Typed fillTyped(String field, Object value) {
        Map<String, Object> row = new HashMap<>();
        row.put("id", 1L);
        row.put(field, value);
        return ORMUtil.fillMapToBean(Typed.class, row);
    }

    private static void assertNoSecret(Throwable error, String secret) {
        for (Throwable current = error; current != null; current = current.getCause()) {
            if (current.getMessage() != null) {
                assertFalse(current.getMessage().contains(secret), "异常链不应包含字段值: " + current.getMessage());
            }
        }
    }

    /**
     * 断言异常定位类名既不属于 java.*（及 javax./jdk./sun.），也不属于 com.tmsps.ne4springboot 框架包。
     */
    private static void assertLocationOutsideJdkAndFramework(String message) {
        int marker = message.lastIndexOf(" @ ");
        assertTrue(marker >= 0, "缺少异常定位: " + message);
        String location = message.substring(marker + 3).trim();
        int colon = location.indexOf(':');
        String className = colon >= 0 ? location.substring(0, colon) : location;
        assertFalse(className.startsWith("java."), message);
        assertFalse(className.startsWith("javax."), message);
        assertFalse(className.startsWith("jdk."), message);
        assertFalse(className.startsWith("sun."), message);
        assertFalse(className.startsWith("com.tmsps.ne4springboot"), message);
    }

    @Test
    void staticAndTransientFieldsAreNotMapped() {
        List<String> names = ClassUtil.getClassFields(WithSerial.class).stream().map(Field::getName)
                .collect(Collectors.toList());

        assertFalse(names.contains("serialVersionUID"));
        assertFalse(names.contains("cache"));
        assertEquals(List.of("id", "name"), names);
        assertEquals("insert into with_serial(`id`,`name`) values (?, ?)", MySQLUtil.getInsSQL(WithSerial.class));
    }

    @Test
    void pkInferenceOnlyAcceptsIdOrTableIdCandidates() {
        assertEquals("id", ClassUtil.getIdField(NoPk.class).getName());
        assertEquals("app_user_id", ClassUtil.getIdField(TableIdPk.class).getName());
        assertThrows(NeMappingException.class, () -> ClassUtil.getIdField(NoPkNoCandidate.class));
    }

    @Test
    void inheritedFieldsAreMappedInParentFirstOrder() {
        assertEquals("id", ClassUtil.getIdField(Child.class).getName());
        assertEquals("insert into child(`id`,`created`,`name`) values (?, ?, ?)", MySQLUtil.getInsSQL(Child.class));
        assertEquals("update child set `created`= ?,`name`= ? where id = ?", MySQLUtil.getUpdateSQL(Child.class));

        Map<String, Object> row = new HashMap<>();
        row.put("id", 9L);
        row.put("created", 100L);
        row.put("name", "kid");
        Child child = ORMUtil.fillMapToBean(Child.class, row);
        assertEquals(9L, child.getPK());
        assertEquals(100L, child.getFieldValByName("created"));
        assertEquals("kid", child.getFieldValByName("name"));
    }

    @Test
    void readMappingMatchesColumnNameIgnoringCaseAndUnderscore() {
        Map<String, Object> row = new HashMap<>();
        row.put("record_id", 7L);
        row.put("display_name", "n");
        Renamed renamed = ORMUtil.fillMapToBean(Renamed.class, row);
        assertNotNull(renamed);
        assertEquals(7L, renamed.getPK());
        assertEquals("n", renamed.getFieldValByName("name"));

        Map<String, Object> upperCamel = new HashMap<>();
        upperCamel.put("RECORD_ID", 8L);
        upperCamel.put("displayName", "m");
        Renamed second = ORMUtil.fillMapToBean(Renamed.class, upperCamel);
        assertEquals(8L, second.getPK());
        assertEquals("m", second.getFieldValByName("name"));
    }

    @Test
    void resultSetMappingUsesColumnNames() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        ResultSetMetaData meta = mock(ResultSetMetaData.class);
        when(rs.getMetaData()).thenReturn(meta);
        when(meta.getColumnCount()).thenReturn(2);
        when(meta.getColumnLabel(1)).thenReturn("record_id");
        when(meta.getColumnLabel(2)).thenReturn("display_name");
        when(rs.getObject(1)).thenReturn(7L);
        when(rs.getObject(2)).thenReturn("n");

        Renamed renamed = MySQLUtil.fillPojoByResultSet(rs, Renamed.class);
        assertNotNull(renamed);
        assertEquals(7L, renamed.getPK());
        assertEquals("n", renamed.getFieldValByName("name"));
    }

    @Test
    void valuesAreConvertedBeforeAssignment() {
        Map<String, Object> row = new HashMap<>();
        row.put("id", 1L);
        row.put("count", Integer.valueOf(5));
        row.put("flag", "true");
        row.put("happenedAt", Timestamp.valueOf(LocalDateTime.of(2026, 12, 29, 8, 0)));
        Typed typed = ORMUtil.fillMapToBean(Typed.class, row);

        assertEquals(5L, typed.getFieldValByName("count"));
        assertEquals(Boolean.TRUE, typed.getFieldValByName("flag"));
        assertEquals(LocalDateTime.of(2026, 12, 29, 8, 0), typed.getFieldValByName("happenedAt"));

        Map<String, Object> numericText = new HashMap<>();
        numericText.put("id", 2L);
        numericText.put("count", "6");
        Typed second = ORMUtil.fillMapToBean(Typed.class, numericText);
        assertEquals(6L, second.getFieldValByName("count"));
    }

    @Test
    void failedConversionFollowsStrictSwitchAndHidesValues() {
        Map<String, Object> row = new HashMap<>();
        row.put("id", 1L);
        row.put("count", "not-a-number-secret");

        NeMappingException error = assertThrows(NeMappingException.class,
                () -> ORMUtil.fillMapToBean(Typed.class, row));
        assertFalse(error.getMessage().contains("not-a-number-secret"));
        assertTrue(error.getMessage().contains("count"));

        System.setProperty(OrmMappingSupport.STRICT_MAPPING_PROPERTY, "false");
        Typed lenient = ORMUtil.fillMapToBean(Typed.class, row);
        assertNotNull(lenient);
        assertNull(lenient.getFieldValByName("count"));
    }

    @Test
    void unknownFieldAccessFollowsStrictSwitch() {
        Typed typed = new Typed();
        assertThrows(NeMappingException.class, () -> typed.getFieldValByName("missing"));
        assertThrows(NeMappingException.class, () -> typed.setValtoField("missing", 1L));

        System.setProperty(OrmMappingSupport.STRICT_MAPPING_PROPERTY, "false");
        assertNull(typed.getFieldValByName("missing"));
        assertFalse(typed.setValtoField("missing", 1L));
    }

    @Test
    void sqlGeneratorsRejectEmptyColumnLists() {
        assertThrows(IllegalArgumentException.class, () -> MySQLUtil.getInsSQL(AllInsertExcluded.class));
        assertThrows(IllegalArgumentException.class, () -> MySQLUtil.getUpdateSQL(OnlyPkUpdatable.class));
        assertThrows(IllegalArgumentException.class, () -> MySQLUtil.getNamedParameterInsertSQL(AllInsertExcluded.class));
        assertThrows(IllegalArgumentException.class, () -> MySQLUtil.getNamedParameterUpdateSQL(OnlyPkUpdatable.class));
        assertThrows(IllegalArgumentException.class, () -> MySQLUtil.getTemplateInsSQL("t", List.of()));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> MySQLUtil.getUpdateSQL(OnlyPkUpdatable.class));
        assertFalse(error.getMessage().toLowerCase().contains("set where"));
    }

    @Test
    void saveTemplateUsesInsertableColumnsAndSkipsNulls() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        BaseMySQLService service = new BaseMySQLService(jdbcTemplate, null);

        Renamed model = new Renamed();
        model.setValtoField("id", 1L);
        model.setValtoField("name", "x");
        model.setValtoField("createdAt", 99L);

        service.saveTemplate(model);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object> first = ArgumentCaptor.forClass(Object.class);
        ArgumentCaptor<Object> second = ArgumentCaptor.forClass(Object.class);
        verify(jdbcTemplate).update(sql.capture(), first.capture(), second.capture());
        assertEquals("insert into renamed(`record_id`,`display_name`) values (?,?)", sql.getValue());
        assertEquals(1L, first.getValue());
        assertEquals("x", second.getValue());
    }

    @Table("with_serial")
    static class WithSerial extends DataModel {
        private static final long serialVersionUID = 1L;
        private transient String cache;
        @PK
        private Long id;
        private String name;
    }

    @Table("no_pk")
    static class NoPk extends DataModel {
        private static final long serialVersionUID = 1L;
        private Long id;
        private String name;
    }

    @Table("app_user")
    static class TableIdPk extends DataModel {
        private String name;
        private Long app_user_id;
    }

    @Table("no_pk_no_candidate")
    static class NoPkNoCandidate extends DataModel {
        private String name;
    }

    static class BaseEntity extends DataModel {
        @PK
        protected Long id;
        protected Long created;
    }

    @Table("child")
    static class Child extends BaseEntity {
        private String name;
    }

    @Table("renamed")
    static class Renamed extends DataModel {
        @PK
        @Column(name = "record_id")
        private Long id;
        @Column(name = "display_name")
        private String name;
        @Column(insertable = false, updateable = false)
        private Long createdAt;
    }

    @Table("typed")
    static class Typed extends DataModel {
        @PK
        private Long id;
        private Long count;
        private Integer amount;
        private Boolean flag;
        private Double ratio;
        private Float factor;
        private LocalDateTime happenedAt;
    }

    @Table("enum_row")
    static class EnumRow extends DataModel {
        @PK
        private Long id;
        private State state;
    }

    enum State {
        OK, FAIL
    }

    @Table("all_insert_excluded")
    static class AllInsertExcluded extends DataModel {
        @PK
        @Column(insertable = false)
        private Long id;
        @Column(insertable = false)
        private String name;
    }

    @Table("only_pk_updatable")
    static class OnlyPkUpdatable extends DataModel {
        @PK
        private Long id;
        @Column(updateable = false)
        private String name;
    }
}
