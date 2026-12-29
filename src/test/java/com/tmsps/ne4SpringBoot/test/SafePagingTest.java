package com.tmsps.ne4SpringBoot.test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;

import com.tmsps.ne4springboot.base.BaseMySQLService;
import com.tmsps.ne4springboot.orm.OrmMappingSupport;
import com.tmsps.ne4springboot.orm.page.Page;

/**
 * WP-2.4 安全分页测试：关闭时 SQL 逐字节不变；开启时 COUNT 包装/ORDER BY 剥离/GROUP BY/双 LIMIT 拒绝/pageSize 上限/long total。
 */
class SafePagingTest {

    private final RecordingJdbcTemplate jdbc = new RecordingJdbcTemplate();
    private final BaseMySQLService service = new BaseMySQLService(jdbc, null);

    @AfterEach
    void reset() {
        System.clearProperty("ne4.orm.safe-paging");
        System.clearProperty("ne4.orm.max-page-size");
        OrmMappingSupport.configure(new MockEnvironment());
    }

    @Test
    void safePagingDisabledKeepsLegacySqlAndParameters() {
        jdbc.countResult = 25L;
        Page page = service.pageinate(2, 20, "select *", "from t where a = ? order by id", 1);

        assertEquals("SELECT COUNT(*) from t where a = ? order by id", jdbc.countSql);
        assertEquals("select * from t where a = ? order by id LIMIT ?,?", jdbc.pageSql);
        assertArrayEquals(new Object[] { 1, 20, 20 }, jdbc.pageArgs);
        assertEquals(25, page.getTotalRow());
        assertEquals(25L, page.getTotal());
    }

    @Test
    void safePagingWrapsCountAndStripsTopLevelOrderBy() {
        System.setProperty("ne4.orm.safe-paging", "true");
        jdbc.countResult = 35L;

        Page page = service.pageinate(2, 10, "select *", "from t where a = ? order by id desc", 7);

        assertEquals("SELECT COUNT(*) FROM (select * from t where a = ?) ne4_count", jdbc.countSql);
        assertArrayEquals(new Object[] { 7 }, jdbc.countArgs);
        assertEquals("select * from t where a = ? order by id desc LIMIT ?,?", jdbc.pageSql);
        assertArrayEquals(new Object[] { 7, 10L, 10 }, jdbc.pageArgs);
        assertEquals(4, page.getTotalPage());
        assertEquals(35L, page.getTotal());
    }

    @Test
    void safePagingKeepsOrderByInsideLiteralOrSubquery() {
        System.setProperty("ne4.orm.safe-paging", "true");
        jdbc.countResult = 1L;

        service.pageinate(1, 10, "select *",
                "from t where name = 'order by x' and id in (select id from u order by id) order by id");

        assertEquals(
                "SELECT COUNT(*) FROM (select * from t where name = 'order by x' and id in (select id from u order by id)) ne4_count",
                jdbc.countSql);
    }

    @Test
    void safePagingWrapsGroupByQueriesSoCountReturnsGroupCount() {
        System.setProperty("ne4.orm.safe-paging", "true");
        jdbc.countResult = 3L;

        Page page = service.pageinate(1, 20, "select dept, count(1)", "from t group by dept order by dept");

        assertEquals("SELECT COUNT(*) FROM (select dept, count(1) from t group by dept) ne4_count", jdbc.countSql);
        assertEquals(3, page.getTotalRow());
        assertEquals(3L, page.getTotal());
    }

    @Test
    void safePagingRejectsTopLevelLimitInsteadOfProducingDoubleLimit() {
        System.setProperty("ne4.orm.safe-paging", "true");

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.pageinate(1, 10, "select *", "from t order by id limit 50"));
        assertEquals(true, error.getMessage().contains("LIMIT"));
        assertEquals(null, jdbc.pageSql);
    }

    @Test
    void safePagingRejectsPageSizeAboveConfiguredMaximum() {
        System.setProperty("ne4.orm.safe-paging", "true");
        System.setProperty("ne4.orm.max-page-size", "50");

        assertThrows(IllegalArgumentException.class,
                () -> service.pageinate(1, 51, "select *", "from t"));
        jdbc.countResult = 100L;
        Page page = service.pageinate(1, 50, "select *", "from t");
        assertEquals(50, page.getPageSize());
    }

    @Test
    void safePagingKeepsLongTotalBeyondIntRange() {
        System.setProperty("ne4.orm.safe-paging", "true");
        jdbc.countResult = 3_000_000_000L;

        Page page = service.pageinate(1, 20, "select *", "from t");

        assertEquals(3_000_000_000L, page.getTotal());
        assertEquals(Integer.MAX_VALUE, page.getTotalRow());
        assertEquals(150_000_000, page.getTotalPage());
    }

    @Test
    void safePagingNoParameterOverloadAlsoUsesWrappedCount() {
        System.setProperty("ne4.orm.safe-paging", "true");
        jdbc.countResult = 12L;

        Page page = service.pageinate(1, 5, "select *", "from t order by id");

        assertEquals("SELECT COUNT(*) FROM (select * from t) ne4_count", jdbc.countSql);
        assertEquals(12L, page.getTotal());
        assertArrayEquals(new Object[] { 0L, 5 }, jdbc.pageArgs);
    }

    static class RecordingJdbcTemplate extends JdbcTemplate {
        Long countResult = 0L;
        String countSql;
        Object[] countArgs;
        String pageSql;
        Object[] pageArgs;

        @Override
        public <T> T queryForObject(String sql, Class<T> requiredType) {
            this.countSql = sql;
            this.countArgs = new Object[0];
            return requiredType.cast(countResult);
        }

        @Override
        public <T> T queryForObject(String sql, Class<T> requiredType, Object... args) {
            this.countSql = sql;
            this.countArgs = args == null ? new Object[0] : args;
            return requiredType.cast(countResult);
        }

        @Override
        public List<Map<String, Object>> queryForList(String sql, Object... args) {
            this.pageSql = sql;
            this.pageArgs = args == null ? new Object[0] : args;
            return new ArrayList<Map<String, Object>>();
        }
    }
}
