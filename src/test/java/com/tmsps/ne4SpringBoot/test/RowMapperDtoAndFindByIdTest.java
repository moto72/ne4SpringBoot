package com.tmsps.ne4SpringBoot.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.sql.ResultSet;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.sql.rowset.CachedRowSet;
import javax.sql.rowset.RowSetMetaDataImpl;
import javax.sql.rowset.RowSetProvider;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.DataClassRowMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.mock.env.MockEnvironment;

import com.tmsps.ne4springboot.annotation.Column;
import com.tmsps.ne4springboot.annotation.NeStatus;
import com.tmsps.ne4springboot.annotation.PK;
import com.tmsps.ne4springboot.annotation.Table;
import com.tmsps.ne4springboot.base.BaseMySQLService;
import com.tmsps.ne4springboot.orm.EntityRowMapper;
import com.tmsps.ne4springboot.orm.OrmMappingSupport;
import com.tmsps.ne4springboot.orm.model.DataModel;

/**
 * WP-3.4 测试：DTO/record 复用 DataClassRowMapper、findById 使用显式列 SQL 且保持返回语义。
 */
@SuppressWarnings("unchecked")
class RowMapperDtoAndFindByIdTest {

    @AfterEach
    void resetSwitches() {
        OrmMappingSupport.configure(new MockEnvironment());
    }

    @Test
    void entityQueryUsesEntityRowMapper() {
        StubJdbcTemplate jdbc = new StubJdbcTemplate(new String[] { "id", "name" }, new Object[] { 1L, "n" });
        BaseMySQLService service = new BaseMySQLService(jdbc, mock(NamedParameterJdbcTemplate.class));

        List<ExplicitEntity> rows = service.findList("select id,name from explicit_row", ExplicitEntity.class);
        assertEquals(1, rows.size());
        assertTrue(jdbc.lastRowMapper instanceof EntityRowMapper);
        assertEquals("n", rows.get(0).getFieldValByName("name"));
    }

    @Test
    void recordAndConstructorDtoUseDataClassRowMapper() {
        StubJdbcTemplate jdbc = new StubJdbcTemplate(new String[] { "id", "name" }, new Object[] { 7L, "alice" });
        BaseMySQLService service = new BaseMySQLService(jdbc, mock(NamedParameterJdbcTemplate.class));

        List<UserRecord> records = service.findList("select id,name from user_row", UserRecord.class);
        assertEquals(1, records.size());
        assertEquals(new UserRecord(7L, "alice"), records.get(0));
        assertTrue(jdbc.lastRowMapper instanceof DataClassRowMapper);

        List<UserDto> dtos = service.findList(UserDto.class, "select id,name from user_row", 1);
        assertEquals(1, dtos.size());
        assertEquals(7L, dtos.get(0).getId());
        assertEquals("alice", dtos.get(0).getName());
        assertTrue(jdbc.lastRowMapper instanceof DataClassRowMapper);

        UserDto object = service.findObj(UserDto.class, "select id,name from user_row", 1);
        assertNotNull(object);
        assertEquals("alice", object.getName());
    }

    @Test
    void findByIdUsesExplicitColumnsAndKeepsLogicalDeleteFilter() {
        StubJdbcTemplate jdbc = new StubJdbcTemplate(new String[0], new Object[0]);
        BaseMySQLService service = new BaseMySQLService(jdbc, mock(NamedParameterJdbcTemplate.class));

        service.findById(5L, ExplicitEntity.class);
        assertEquals("select id,first_name,display_name,status from  explicit_row where id = ?", jdbc.lastSql);
        assertFalse(jdbc.lastSql.contains("select *"));

        OrmMappingSupport.setLogicalDeleteEnabled(true);
        service.findById(5L, ExplicitEntity.class);
        assertEquals(
                "select id,first_name,display_name,status from  explicit_row where id = ? and `status` <> -100",
                jdbc.lastSql);
    }

    public record UserRecord(Long id, String name) {
    }

    public static class UserDto {
        private final Long id;
        private final String name;

        public UserDto(Long id, String name) {
            this.id = id;
            this.name = name;
        }

        public Long getId() {
            return id;
        }

        public String getName() {
            return name;
        }
    }

    @Table("explicit_row")
    public static class ExplicitEntity extends DataModel {
        private static final long serialVersionUID = 1L;
        @PK
        private Long id;
        @Column(name = "first_name")
        private String firstName;
        @Column(name = "display_name")
        private String name;
        @NeStatus
        private Integer status;
    }

    static class StubJdbcTemplate extends JdbcTemplate {
        final String[] labels;
        final Object[] values;
        String lastSql;
        RowMapper<?> lastRowMapper;

        StubJdbcTemplate(String[] labels, Object[] values) {
            this.labels = labels;
            this.values = values;
        }

        private ResultSet resultSet() throws Exception {
            CachedRowSet rs = RowSetProvider.newFactory().createCachedRowSet();
            RowSetMetaDataImpl meta = new RowSetMetaDataImpl();
            meta.setColumnCount(labels.length);
            for (int i = 0; i < labels.length; i++) {
                meta.setColumnName(i + 1, labels[i]);
                meta.setColumnLabel(i + 1, labels[i]);
                Object value = values[i];
                int type = value instanceof Long ? Types.BIGINT
                        : value instanceof Integer ? Types.INTEGER : Types.VARCHAR;
                meta.setColumnType(i + 1, type);
            }
            rs.setMetaData(meta);
            rs.moveToInsertRow();
            for (int i = 0; i < labels.length; i++) {
                rs.updateObject(i + 1, values[i]);
            }
            rs.insertRow();
            rs.moveToCurrentRow();
            rs.beforeFirst();
            rs.next();
            return rs;
        }

        private <T> List<T> map(RowMapper<T> rowMapper) {
            lastRowMapper = rowMapper;
            try {
                List<T> result = new ArrayList<T>();
                result.add(rowMapper.mapRow(resultSet(), 0));
                return result;
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public <T> List<T> query(String sql, RowMapper<T> rowMapper) {
            lastSql = sql;
            return map(rowMapper);
        }

        @Override
        public <T> List<T> query(String sql, RowMapper<T> rowMapper, Object... args) {
            lastSql = sql;
            return map(rowMapper);
        }

        @Override
        public <T> T query(String sql, ResultSetExtractor<T> rse, Object... args) {
            lastSql = sql;
            return null;
        }

        @Override
        public List<Map<String, Object>> queryForList(String sql) {
            lastSql = sql;
            return List.of();
        }

        @Override
        public List<Map<String, Object>> queryForList(String sql, Object... args) {
            lastSql = sql;
            return List.of();
        }
    }
}
