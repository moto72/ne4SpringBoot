package com.tmsps.ne4SpringBoot.test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;

import com.tmsps.ne4springboot.annotation.NeStatus;
import com.tmsps.ne4springboot.annotation.PK;
import com.tmsps.ne4springboot.annotation.Table;
import com.tmsps.ne4springboot.base.BaseMySQLService;
import com.tmsps.ne4springboot.base.IBaseService;
import com.tmsps.ne4springboot.orm.OrmMappingSupport;
import com.tmsps.ne4springboot.orm.model.DataModel;
import com.tmsps.ne4springboot.orm.page.Page;

/**
 * WP-3.5 + WP-3.6 测试：saves 批量分批、deleteByIds、Page.searchCount、keyset seek。
 */
class BatchSaveAndKeysetPagingTest {

    @AfterEach
    void reset() {
        System.clearProperty(OrmMappingSupport.BATCH_SIZE_PROPERTY);
        System.clearProperty(OrmMappingSupport.SAFE_PAGING_PROPERTY);
        OrmMappingSupport.configure(new MockEnvironment());
    }

    @Test
    void newMethodsAreDefaultOnInterface() throws Exception {
        assertTrue(IBaseService.class.getMethod("saves", List.class).isDefault() == false);
        assertTrue(IBaseService.class.getMethod("deleteByIds", Collection.class, Class.class).isDefault());
        assertTrue(IBaseService.class.getMethod("deleteByIds", List.class, Class.class).isDefault());
        assertTrue(IBaseService.class.getMethod("updateBatch", List.class).isDefault());
        assertTrue(IBaseService.class.getMethod("seek", String.class, String.class, List.class, List.class,
                int.class, Object[].class).isDefault());
    }

    @Test
    void savesUsesBatchUpdateChunkedByConfiguredBatchSize() {
        StubBatchJdbcTemplate jdbc = new StubBatchJdbcTemplate();
        OrmMappingSupport.setBatchSize(2);
        BaseMySQLService service = new BaseMySQLService(jdbc, null);
        List<SaveRow> rows = new ArrayList<SaveRow>();
        for (int i = 0; i < 5; i++) {
            SaveRow row = new SaveRow();
            row.setValtoField("name", "n" + i);
            rows.add(row);
        }

        service.saves(rows);

        assertEquals(3, jdbc.batchCalls.size());
        assertEquals(List.of(2, 2, 1), jdbc.batchCalls.stream().map(c -> c.args.size()).toList());
        assertEquals("insert into batch_save_row(`id`,`name`,`status`) values (?, ?, ?)",
                jdbc.batchCalls.get(0).sql);
        rows.forEach(row -> assertNotNull(row.getPK()));
        assertEquals(3, jdbc.batchCalls.get(0).args.get(0).length);
    }

    @Test
    void deleteByIdsBatchesInClauseAndSupportsLogicalDelete() {
        StubBatchJdbcTemplate jdbc = new StubBatchJdbcTemplate();
        OrmMappingSupport.setBatchSize(2);
        BaseMySQLService service = new BaseMySQLService(jdbc, null);

        int affected = service.deleteByIds(List.of(1L, 2L, 3L), SaveRow.class);
        assertEquals(2, affected);
        assertEquals(List.of("delete from batch_save_row where id in (?,?)",
                "delete from batch_save_row where id = ?".replace("id = ?", "id in (?)")), jdbc.updateSqls);
        assertArrayEquals(new Object[] { 1L, 2L }, jdbc.updateArgs.get(0));
        assertArrayEquals(new Object[] { 3L }, jdbc.updateArgs.get(1));

        jdbc.updateSqls.clear();
        jdbc.updateArgs.clear();
        OrmMappingSupport.setLogicalDeleteEnabled(true);
        service.deleteByIds(SaveRow.class, List.of(4L, 5L));
        assertEquals(List.of("update batch_save_row set `status` = -100 where id in (?,?)"),
                jdbc.updateSqls);
        assertArrayEquals(new Object[] { 4L, 5L }, jdbc.updateArgs.get(0));

        assertThrows(IllegalArgumentException.class, () -> service.deleteByIds(List.of(), SaveRow.class));
    }

    @Test
    void searchCountFalseSkipsCountAndUsesResultSizeForHaveNext() {
        StubPageJdbcTemplate jdbc = new StubPageJdbcTemplate();
        jdbc.rows = List.of(Map.of("id", 1), Map.of("id", 2), Map.of("id", 3));
        BaseMySQLService service = new BaseMySQLService(jdbc, null);
        Page request = new Page(2, 3);
        request.setSearchCount(false);

        Page page = service.pageinate(request, "select *", "from t where a = ?", 9);

        assertEquals(0, jdbc.countCalls);
        assertEquals("select * from t where a = ? LIMIT ?,?", jdbc.lastSql);
        assertArrayEquals(new Object[] { 9, 3L, 3 }, jdbc.lastArgs);
        assertFalse(page.isSearchCount());
        assertEquals(3, page.getList().size());
        assertEquals(0, page.getTotalRow());
        assertEquals(0L, page.getTotal());
        assertTrue(page.isHaveNext());
        assertFalse(page.isLast());
        assertTrue(page.isHavePrevious());
    }

    @Test
    void searchCountTrueStillCountsNormally() {
        StubPageJdbcTemplate jdbc = new StubPageJdbcTemplate();
        jdbc.countResult = 10L;
        BaseMySQLService service = new BaseMySQLService(jdbc, null);
        Page page = service.pageinate(new Page(1, 3), "select *", "from t");
        assertEquals(1, jdbc.countCalls);
        assertTrue(page.isSearchCount());
        assertEquals(10L, page.getTotal());
    }

    @Test
    void seekBuildsKeysetConditionAndHasNext() {
        StubPageJdbcTemplate jdbc = new StubPageJdbcTemplate();
        jdbc.rows = List.of(Map.of("id", 101), Map.of("id", 102), Map.of("id", 103));
        BaseMySQLService service = new BaseMySQLService(jdbc, null);

        Page page = service.seek("select *", "from t where a = ?", List.of("id asc"), List.of(100L), 2, 9);

        assertEquals("select * from t where a = ? and ((id > ?)) order by id asc LIMIT ?", jdbc.lastSql);
        assertArrayEquals(new Object[] { 9, 100L, 3 }, jdbc.lastArgs);
        assertEquals(0, jdbc.countCalls);
        assertEquals(2, page.getList().size());
        assertFalse(page.isSearchCount());
        assertTrue(page.isHaveNext());
        assertFalse(page.isLast());
    }

    @Test
    void seekSupportsMultiColumnKeysetAndParameterBean() {
        StubPageJdbcTemplate jdbc = new StubPageJdbcTemplate();
        jdbc.rows = List.of(Map.of("id", 1));
        BaseMySQLService service = new BaseMySQLService(jdbc, null);

        service.seek("select *", "from t where a = ?", List.of("id asc", "created desc"),
                List.of(10L, 99L), 5, 7);
        assertEquals(
                "select * from t where a = ? and ((id > ?) or (id = ? and created < ?)) order by id asc, created desc LIMIT ?",
                jdbc.lastSql);
        assertArrayEquals(new Object[] { 7, 10L, 10L, 99L, 6 }, jdbc.lastArgs);

        com.tmsps.ne4springboot.orm.param.ParameterBean query = com.tmsps.ne4springboot.orm.param.ParameterBean
                .selectAll().from("t").where("a = ?", 9).orderBy("id asc");
        service.seek(query, List.of("id asc"), List.of(), 4);
        assertEquals("SELECT * FROM t WHERE a = ? order by id asc LIMIT ?", jdbc.lastSql);
        assertArrayEquals(new Object[] { 9, 5 }, jdbc.lastArgs);

        assertThrows(IllegalArgumentException.class,
                () -> service.seek("select *", "from t", List.of("id; drop table t"), List.of(), 5));
        assertThrows(IllegalArgumentException.class,
                () -> service.seek("select *", "from t limit 10", List.of("id asc"), List.of(), 5));
        assertThrows(IllegalArgumentException.class,
                () -> service.seek("select *", "from t", List.of("id asc", "created desc"), List.of(1L), 5));
    }

    @Table("batch_save_row")
    public static class SaveRow extends DataModel {
        private static final long serialVersionUID = 1L;
        @PK
        private Long id;
        private String name;
        @NeStatus
        private Integer status;
    }

    static class StubBatchJdbcTemplate extends JdbcTemplate {
        record BatchCall(String sql, List<Object[]> args) {
        }

        final List<BatchCall> batchCalls = new ArrayList<BatchCall>();
        final List<String> updateSqls = new ArrayList<String>();
        final List<Object[]> updateArgs = new ArrayList<Object[]>();

        @Override
        public int[] batchUpdate(String sql, List<? extends Object[]> batchArgs) {
            List<Object[]> copy = new ArrayList<Object[]>();
            batchArgs.forEach(arg -> copy.add(arg));
            batchCalls.add(new BatchCall(sql, copy));
            return batchArgs.stream().mapToInt(arg -> 1).toArray();
        }

        @Override
        public int update(String sql, Object... args) {
            updateSqls.add(sql);
            updateArgs.add(args);
            return 1;
        }
    }

    static class StubPageJdbcTemplate extends JdbcTemplate {
        Long countResult = 0L;
        int countCalls;
        String lastSql;
        Object[] lastArgs;
        List<Map<String, Object>> rows = List.of();

        @Override
        public <T> T queryForObject(String sql, Class<T> requiredType, Object... args) {
            countCalls++;
            return requiredType.cast(countResult);
        }

        @Override
        public <T> T queryForObject(String sql, Class<T> requiredType) {
            countCalls++;
            return requiredType.cast(countResult);
        }

        @Override
        public List<Map<String, Object>> queryForList(String sql, Object... args) {
            lastSql = sql;
            lastArgs = args == null ? new Object[0] : args;
            return rows;
        }
    }
}
