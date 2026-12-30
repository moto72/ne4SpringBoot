package com.tmsps.ne4SpringBoot.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.ResultSet;
import java.sql.ResultSetMetaData;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import com.tmsps.ne4springboot.annotation.Column;
import com.tmsps.ne4springboot.annotation.PK;
import com.tmsps.ne4springboot.exception.NeMappingException;
import com.tmsps.ne4springboot.orm.EntityRowMapper;
import com.tmsps.ne4springboot.orm.OrmMappingSupport;
import com.tmsps.ne4springboot.orm.model.DataModel;

/**
 * WP-2.3 EntityRowMapper 测试：列标签 / 大小写 / @Column / 类型转换 / 失败语义。
 */
class EntityRowMapperTest {

    @AfterEach
    void reset() {
        System.clearProperty(OrmMappingSupport.STRICT_MAPPING_PROPERTY);
        OrmMappingSupport.configure(new MockEnvironment());
    }

    @Test
    void mapsByColumnLabelWithCaseAndUnderscoreCompatibility() throws Exception {
        ResultSet rs = mockResultSet(
                new String[] { "RECORD_ID", "Display_Name", "count", "flag" },
                new Object[] { 7L, "n", Integer.valueOf(5), Integer.valueOf(1) });

        RowBean bean = new EntityRowMapper<RowBean>(RowBean.class).mapRow(rs, 0);

        assertEquals(7L, bean.getPK());
        assertEquals("n", bean.getFieldValByName("name"));
        assertEquals(5L, bean.getFieldValByName("count"));
        assertEquals(Boolean.TRUE, bean.getFieldValByName("flag"));
    }

    @Test
    void columnNameTakesPrecedenceOverFieldName() throws Exception {
        ResultSet rs = mockResultSet(
                new String[] { "name", "display_name" },
                new Object[] { "wrong", "right" });

        RowBean bean = new EntityRowMapper<RowBean>(RowBean.class).mapRow(rs, 0);

        assertEquals("right", bean.getFieldValByName("name"));
    }

    @Test
    void conversionFailureFollowsStrictSwitchWithoutLeakingValue() throws Exception {
        ResultSet rs = mockResultSet(new String[] { "id", "count" }, new Object[] { 1L, "not-a-number-secret" });

        NeMappingException error = assertThrows(NeMappingException.class,
                () -> new EntityRowMapper<RowBean>(RowBean.class).mapRow(rs, 0));
        assertTrue(error.getMessage().contains("count"));
        assertTrue(error.getMessage().contains("字段赋值失败"));
        assertTrue(!error.getMessage().contains("not-a-number-secret"));

        System.setProperty(OrmMappingSupport.STRICT_MAPPING_PROPERTY, "false");
        RowBean lenient = new EntityRowMapper<RowBean>(RowBean.class).mapRow(rs, 0);
        assertNull(lenient.getFieldValByName("count"));
    }

    @Test
    void missingDefaultConstructorFailsWithMappingException() throws Exception {
        ResultSet rs = mockResultSet(new String[] { "id" }, new Object[] { 1L });
        NeMappingException error = assertThrows(NeMappingException.class,
                () -> new EntityRowMapper<NoDefaultCtor>(NoDefaultCtor.class).mapRow(rs, 0));
        assertTrue(error.getMessage().contains("无法实例化映射实体"));
    }

    @Test
    void columnIndexesAreCachedAcrossRows() throws Exception {
        ResultSet rs = mockResultSet(
                new String[] { "RECORD_ID", "Display_Name", "count", "flag" },
                new Object[] { 7L, "n", Integer.valueOf(5), Integer.valueOf(1) });
        EntityRowMapper<RowBean> mapper = new EntityRowMapper<RowBean>(RowBean.class);

        RowBean first = mapper.mapRow(rs, 0);
        RowBean second = mapper.mapRow(rs, 1);

        assertEquals(7L, first.getPK());
        assertEquals(7L, second.getPK());
        verify(rs.getMetaData(), times(4)).getColumnLabel(anyInt());
    }

    @Test
    void resultSetFailureWrapsAsMappingException() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getMetaData()).thenThrow(new java.sql.SQLException("boom"));
        NeMappingException error = assertThrows(NeMappingException.class,
                () -> new EntityRowMapper<RowBean>(RowBean.class).mapRow(rs, 0));
        assertTrue(error.getMessage().contains("读取 ResultSet 失败"));
    }

    private static ResultSet mockResultSet(String[] labels, Object[] values) throws Exception {
        ResultSet rs = mock(ResultSet.class);
        ResultSetMetaData meta = mock(ResultSetMetaData.class);
        when(rs.getMetaData()).thenReturn(meta);
        when(meta.getColumnCount()).thenReturn(labels.length);
        for (int i = 0; i < labels.length; i++) {
            when(meta.getColumnLabel(i + 1)).thenReturn(labels[i]);
            when(rs.getObject(i + 1)).thenReturn(values[i]);
        }
        return rs;
    }

    static class RowBean extends DataModel {
        @PK
        @Column(name = "record_id")
        private Long id;
        @Column(name = "display_name")
        private String name;
        private Long count;
        private Boolean flag;
    }

    static class NoDefaultCtor {
        private final String value;

        NoDefaultCtor(String value) {
            this.value = value;
        }
    }
}
