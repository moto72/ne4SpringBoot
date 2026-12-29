package com.tmsps.ne4SpringBoot.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.tmsps.ne4springboot.annotation.PK;
import com.tmsps.ne4springboot.annotation.Table;
import com.tmsps.ne4springboot.annotation.UpdateIgnore;
import com.tmsps.ne4springboot.base.BaseMySQLService;
import com.tmsps.ne4springboot.base.IBaseService;
import com.tmsps.ne4springboot.orm.model.DataModel;

/**
 * WP-2.5 batchUpdate 测试：接口 default 方法、批量 SQL/参数、参数校验与整批失败语义。
 */
class BatchUpdateTest {

    @Test
    void interfaceBatchUpdateIsDefaultAndServiceOverridesIt() throws Exception {
        Method method = IBaseService.class.getMethod("batchUpdate", List.class);
        assertTrue(method.isDefault(), "IBaseService.batchUpdate 必须是 default 方法");
        assertTrue(!Modifier.isAbstract(method.getModifiers()));
        Method impl = BaseMySQLService.class.getMethod("batchUpdate", List.class);
        assertTrue(impl.isAnnotationPresent(Transactional.class));
    }

    @Test
    void batchUpdateUsesJdbcTemplateBatchUpdateWithAlignedSqlAndParameters() {
        StubBatchJdbcTemplate jdbc = new StubBatchJdbcTemplate();
        jdbc.rowsToReturn = new int[] { 1, 1 };
        BaseMySQLService service = new BaseMySQLService(jdbc, null);

        BatchRow first = row(1L, "a");
        BatchRow second = row(2L, "b");
        int[] rows = service.batchUpdate(List.of(first, second));

        assertEquals(List.of(1, 1), Arrays.stream(rows).boxed().toList());
        assertEquals("update batch_row set `name`= ? where id = ?", jdbc.sql);
        assertEquals(2, jdbc.batchArgs.size());
        assertEquals(List.of("a", 1L), Arrays.asList(jdbc.batchArgs.get(0)));
        assertEquals(List.of("b", 2L), Arrays.asList(jdbc.batchArgs.get(1)));
    }

    @Test
    void batchUpdateRejectsIllegalArguments() {
        BaseMySQLService service = new BaseMySQLService(new StubBatchJdbcTemplate(), null);
        BatchRow valid = row(1L, "a");
        DataModel otherType = new OtherRow();
        otherType.setValtoField("id", 2L);
        BatchRow missingPk = row(null, "c");

        assertThrows(IllegalArgumentException.class, () -> service.batchUpdate(null));
        assertThrows(IllegalArgumentException.class, () -> service.batchUpdate(List.of()));
        assertThrows(IllegalArgumentException.class, () -> service.batchUpdate(Arrays.asList(valid, null)));
        assertThrows(IllegalArgumentException.class, () -> service.batchUpdate(Arrays.<DataModel>asList(valid, otherType)));
        assertThrows(IllegalArgumentException.class, () -> service.batchUpdate(List.of(missingPk)));
    }

    @Test
    void batchUpdatePropagatesWholeBatchFailure() {
        StubBatchJdbcTemplate jdbc = new StubBatchJdbcTemplate();
        jdbc.failure = new DataIntegrityViolationException("boom");
        BaseMySQLService service = new BaseMySQLService(jdbc, null);

        assertThrows(DataIntegrityViolationException.class,
                () -> service.batchUpdate(List.of(row(1L, "a"), row(2L, "b"))));
    }

    private static BatchRow row(Long id, String name) {
        BatchRow row = new BatchRow();
        row.setValtoField("id", id);
        row.setValtoField("name", name);
        return row;
    }

    @Table("batch_row")
    public static class BatchRow extends DataModel {
        @PK
        private Long id;
        private String name;
        @UpdateIgnore
        private Long created;
    }

    @Table("other_row")
    public static class OtherRow extends DataModel {
        @PK
        private Long id;
        private String name;
    }

    static class StubBatchJdbcTemplate extends JdbcTemplate {
        int[] rowsToReturn = new int[0];
        RuntimeException failure;
        String sql;
        List<? extends Object[]> batchArgs = new ArrayList<>();

        @Override
        public int[] batchUpdate(String sql, List<? extends Object[]> batchArgs) {
            this.sql = sql;
            this.batchArgs = batchArgs;
            if (failure != null) {
                throw failure;
            }
            return rowsToReturn;
        }
    }
}
