package com.tmsps.ne4SpringBoot.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.mock.env.MockEnvironment;

import com.tmsps.ne4springboot.annotation.NeStatus;
import com.tmsps.ne4springboot.annotation.PK;
import com.tmsps.ne4springboot.annotation.Table;
import com.tmsps.ne4springboot.base.BaseMySQLService;
import com.tmsps.ne4springboot.orm.MySQLUtil;
import com.tmsps.ne4springboot.orm.OrmMappingSupport;
import com.tmsps.ne4springboot.orm.model.DataModel;
import com.tmsps.ne4springboot.orm.page.Page;
import com.tmsps.ne4springboot.orm.param.NeParamList;

/**
 * WP-3.2 逻辑删除生效范围测试：关闭时 SQL 逐字节不变，开启时带实体类入口与分页重载自动过滤。
 */
@SuppressWarnings("unchecked")
class LogicalDeleteScopeTest {

    @AfterEach
    void resetSwitches() {
        OrmMappingSupport.configure(new MockEnvironment());
    }

    @Test
    void disabledKeepsAllSqlByteIdentical() {
        CaptureJdbcTemplate jdbc = new CaptureJdbcTemplate();
        BaseMySQLService service = new BaseMySQLService(jdbc, mock(NamedParameterJdbcTemplate.class));

        service.findList("select * from ld_row where a = ? order by id", LogicalEntity.class);
        assertEquals("select * from ld_row where a = ? order by id", jdbc.sqls.get(0));

        jdbc.sqls.clear();
        service.findList(LogicalEntity.class, "select * from ld_row where a = ?", 1);
        assertEquals("select * from ld_row where a = ?", jdbc.sqls.get(0));

        jdbc.sqls.clear();
        service.findObj(LogicalEntity.class, "select * from ld_row where a = ?", 1);
        assertEquals("select * from ld_row where a = ?", jdbc.sqls.get(0));

        jdbc.sqls.clear();
        service.findObj("select * from ld_row where a = ?", new Object[] { 1 }, LogicalEntity.class);
        assertEquals("select * from ld_row where a = ?", jdbc.sqls.get(0));

        jdbc.sqls.clear();
        service.pageinate(LogicalEntity.class, new Page(1, 10), "select *", "from ld_row where a = ?", 1);
        assertEquals(List.of("SELECT COUNT(*) from ld_row where a = ?",
                "select * from ld_row where a = ? LIMIT ?,?"), jdbc.sqls);
    }

    @Test
    void filterIsInsertedBeforeTopLevelTailClauses() {
        OrmMappingSupport.setLogicalDeleteEnabled(true);
        assertEquals("select * from ld_row where `status` <> -100",
                MySQLUtil.appendLogicalDeleteFilter("select * from ld_row", LogicalEntity.class));
        assertEquals("select * from ld_row where a = ? and `status` <> -100 order by id",
                MySQLUtil.appendLogicalDeleteFilter("select * from ld_row where a = ? order by id", LogicalEntity.class));
        assertEquals("select * from ld_row where a = ? and `status` <> -100 group by a",
                MySQLUtil.appendLogicalDeleteFilter("select * from ld_row where a = ? group by a", LogicalEntity.class));
        assertEquals("select * from ld_row where a = ? and `status` <> -100;",
                MySQLUtil.appendLogicalDeleteFilter("select * from ld_row where a = ?;", LogicalEntity.class));
        assertEquals("select * from (select * from ld_row where x = ?) s where a = ? and `status` <> -100",
                MySQLUtil.appendLogicalDeleteFilter("select * from (select * from ld_row where x = ?) s where a = ?",
                        LogicalEntity.class));
        assertEquals("select * from ld_row where note = 'order by' and `status` <> -100",
                MySQLUtil.appendLogicalDeleteFilter("select * from ld_row where note = 'order by'", LogicalEntity.class));
    }

    @Test
    void enabledFiltersTypedFindEntries() {
        OrmMappingSupport.setLogicalDeleteEnabled(true);
        CaptureJdbcTemplate jdbc = new CaptureJdbcTemplate();
        BaseMySQLService service = new BaseMySQLService(jdbc, mock(NamedParameterJdbcTemplate.class));

        service.findList("select * from ld_row where a = ?", LogicalEntity.class);
        assertEquals("select * from ld_row where a = ? and `status` <> -100", jdbc.sqls.get(0));

        jdbc.sqls.clear();
        service.findList(LogicalEntity.class, "select * from ld_row where a = ?", 1);
        assertEquals("select * from ld_row where a = ? and `status` <> -100", jdbc.sqls.get(0));

        jdbc.sqls.clear();
        service.findObj(LogicalEntity.class, "select * from ld_row where a = ?", 1);
        assertEquals("select * from ld_row where a = ? and `status` <> -100", jdbc.sqls.get(0));

        jdbc.sqls.clear();
        service.findObj("select * from ld_row where a = ?", new Object[] { 1 }, LogicalEntity.class);
        assertEquals("select * from ld_row where a = ? and `status` <> -100", jdbc.sqls.get(0));

        jdbc.sqls.clear();
        NeParamList params = NeParamList.makeParams().add("x");
        service.findList(LogicalEntity.class, "select * from ld_row where a = ?", params);
        assertEquals("select * from ld_row where a = ? and `status` <> -100", jdbc.sqls.get(0));

        jdbc.sqls.clear();
        service.findObj(LogicalEntity.class, "select * from ld_row where a = ?", NeParamList.makeParams().add("x"));
        assertEquals("select * from ld_row where a = ? and `status` <> -100", jdbc.sqls.get(0));
        assertEquals(1, countOccurrences(jdbc.sqls.get(0), "`status` <> -100"));
    }

    @Test
    void enabledFiltersTypedPageinateOverload() {
        OrmMappingSupport.setLogicalDeleteEnabled(true);
        CaptureJdbcTemplate jdbc = new CaptureJdbcTemplate();
        BaseMySQLService service = new BaseMySQLService(jdbc, mock(NamedParameterJdbcTemplate.class));

        service.pageinate(LogicalEntity.class, new Page(1, 10), "select *", "from ld_row where a = ? order by id", 1);
        assertEquals(List.of("SELECT COUNT(*) from ld_row where a = ? and `status` <> -100 order by id",
                "select * from ld_row where a = ? and `status` <> -100 order by id LIMIT ?,?"), jdbc.sqls);
        assertTrue(jdbc.sqls.stream().allMatch(sql -> countOccurrences(sql, "`status` <> -100") == 1));
    }

    @Test
    void deleteByIdTurnsIntoStatusUpdateOnlyWhenEnabled() {
        assertEquals("delete from ld_row where id = ?", MySQLUtil.getDelRealSQL(LogicalEntity.class));

        OrmMappingSupport.setLogicalDeleteEnabled(true);
        assertEquals("update ld_row set `status` = -100 where id = ?",
                MySQLUtil.getDelRealSQL(LogicalEntity.class));
    }

    private static int countOccurrences(String text, String token) {
        int count = 0;
        int index = 0;
        while ((index = text.indexOf(token, index)) >= 0) {
            count++;
            index += token.length();
        }
        return count;
    }

    @Table("ld_row")
    public static class LogicalEntity extends DataModel {
        private static final long serialVersionUID = 1L;
        @PK
        private Long id;
        private String name;
        @NeStatus
        private Integer status;
    }

    static class CaptureJdbcTemplate extends JdbcTemplate {
        final List<String> sqls = new ArrayList<>();

        @Override
        public <T> List<T> query(String sql, RowMapper<T> rowMapper) {
            sqls.add(sql);
            return List.of();
        }

        @Override
        public List<Map<String, Object>> queryForList(String sql) {
            sqls.add(sql);
            return List.of();
        }

        @Override
        public List<Map<String, Object>> queryForList(String sql, Object... args) {
            sqls.add(sql);
            return List.of();
        }

        @Override
        public <T> T queryForObject(String sql, Class<T> requiredType, Object... args) {
            sqls.add(sql);
            return requiredType.cast(0L);
        }

        @Override
        public <T> T queryForObject(String sql, Class<T> requiredType) {
            sqls.add(sql);
            return requiredType.cast(0L);
        }
    }
}
