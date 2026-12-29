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

/**
 * WP-1 映射层止血回归测试：对应评审附录 P1~P5 与 SQL 生成边界。
 */
class OrmMappingTest {

    @AfterEach
    void resetStrictSwitch() {
        System.clearProperty(OrmMappingSupport.STRICT_MAPPING_PROPERTY);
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
        private Boolean flag;
        private LocalDateTime happenedAt;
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
