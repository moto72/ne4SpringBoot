package com.tmsps.ne4SpringBoot.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

import com.tmsps.ne4springboot.base.BaseMySQLService;
import com.tmsps.ne4springboot.orm.DMSQLUtil;
import com.tmsps.ne4springboot.orm.MySQLUtil;
import com.tmsps.ne4springboot.orm.RDJCSQLUtil;
import com.tmsps.ne4springboot.orm.SqlServerUtil;
import com.tmsps.ne4springboot.orm.param.NeParamList;
import com.tmsps.ne4springboot.orm.param.NeParamTools;
import com.tmsps.ne4springboot.orm.param.ParameterBean;

/**
 * WP-2 动态条件与查询入口回归测试：对应混用拦截、P7、findObj+NeParamList、getCntSql。
 */
@SuppressWarnings("deprecation")
class DynamicConditionTest {

    @Test
    void legacyMutationMethodsRejectChainModeWithAlternativeHint() {
        assertHint(() -> chained().selectSQL("select id"), "ParameterBean.select");
        assertHint(() -> chained().fromSQL("from t"), "from(");
        assertHint(() -> chained().sqlAppend("where a = ?"), "where(");
        assertHint(() -> chained().sqlParameterAppend("and a = ?", "x"), "whereIf");
        assertHint(() -> chained().sqlParametersAppend("and a = ?", "x"), "whereIf");
        assertHint(() -> chained().sqlAppendLike("and a like ?", "x"), "whereIf");
        assertHint(() -> chained().sqlAppendMoreLike("and (a like ? or b like ?)", "x", "y"), "whereIf");
    }

    @Test
    void legacyModeBehaviorIsUnchanged() {
        ParameterBean query = new ParameterBean();
        query.selectSQL("select id");
        query.fromSQL("from sample");
        query.sqlParameterAppend("where name = ?", "alice");
        query.sqlAppendLike("and title like ?", "engineer");

        assertEquals("select id from sample where name = ? and title like ?", query.getSQL());
    }

    @Test
    void handleSqlIgnoresKeywordCaseAndWhitespace() {
        NeParamList params = NeParamList.makeParams().add((Object) null).add("A");

        assertEquals("SELECT * FROM t WHERE b = ?",
                NeParamTools.handleSql("SELECT * FROM t WHERE a = ? AND b = ?", params));
        assertEquals("select * from t where b = ?",
                NeParamTools.handleSql("select * from t where a = ? and b = ?", params));
        assertEquals("select * from t where b = ?",
                NeParamTools.handleSql("select * from t\n\twhere  a = ?\n  And   b = ?", params));
    }

    @Test
    void handleSqlRemovesMiddleLastAndAllConditionsWithoutLeakingParameters() {
        NeParamList middle = NeParamList.makeParams().add("A").add((Object) null).add("C");
        assertEquals("select * from t where a = ? and c = ?",
                NeParamTools.handleSql("select * from t where a = ? and b = ? and c = ?", middle));

        NeParamList last = NeParamList.makeParams().add("A").add("B").add((Object) null);
        assertEquals("select * from t where a = ? and b = ?",
                NeParamTools.handleSql("select * from t where a = ? and b = ? and c = ?", last));

        NeParamList all = NeParamList.makeParams().add((Object) null).add((Object) null).add("C");
        assertEquals("select * from t where c = ?",
                NeParamTools.handleSql("select * from t where a = ? and b = ? and c = ?", all));

        NeParamList single = NeParamList.makeParams().add((Object) null);
        assertComplexRejected("select * from t where a = ?", single);
    }

    @Test
    void handleSqlKeepsSqlUntouchedWhenAllParametersPresent() {
        NeParamList params = NeParamList.makeParams().add("A").add("B");
        assertEquals("select * from t where a = ? and b = ?",
                NeParamTools.handleSql("select * from t where a = ? and b = ?", params));
    }

    @Test
    void findObjWithNeParamListAppliesHandleSql() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        when(jdbcTemplate.queryForList(anyString(), any(Object[].class))).thenReturn(List.of(Map.of("id", 7L)));
        BaseMySQLService service = new BaseMySQLService(jdbcTemplate, null);
        NeParamList params = NeParamList.makeParams().add((Object) null).add(1L);

        Row row = service.findObj(Row.class, "SELECT id FROM t WHERE a = ? AND b = ?", params);

        assertEquals(7L, row.id);
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).queryForList(sql.capture(), any(Object[].class));
        assertEquals("SELECT id FROM t WHERE b = ?", sql.getValue());
    }

    @Test
    void countSqlUsesTopLevelFromAndRejectsMissingFrom() {
        assertEquals("SELECT COUNT(*) from t where a = ?", MySQLUtil.getCntSql("select id from t where a = ?"));
        assertEquals("SELECT COUNT(*) from (select id from t where x = ?) s where s.id = ?",
                MySQLUtil.getCntSql("select * from (select id from t where x = ?) s where s.id = ?"));
        assertEquals("SELECT COUNT(*) from t where name = 'from here'",
                MySQLUtil.getCntSql("select id from t where name = 'from here'"));

        assertNull(MySQLUtil.getCntSql(null));
        assertThrows(IllegalArgumentException.class, () -> MySQLUtil.getCntSql("select 1"));
        assertThrows(IllegalArgumentException.class, () -> MySQLUtil.getCntSql("select 'from x' as s"));

        assertEquals("SELECT COUNT(*) from t", DMSQLUtil.getCntSql("select * from t"));
        assertEquals("SELECT COUNT(*) from t", RDJCSQLUtil.getCntSql("select * from t"));
        assertEquals("SELECT COUNT(*) from t", SqlServerUtil.getCntSql("select * from t"));
        assertThrows(IllegalArgumentException.class, () -> DMSQLUtil.getCntSql("select 1"));
        assertThrows(IllegalArgumentException.class, () -> RDJCSQLUtil.getCntSql("select 1"));
        assertThrows(IllegalArgumentException.class, () -> SqlServerUtil.getCntSql("select 1"));
    }

    @Test
    void handleSqlPreservesLineAndBlockComments() {
        NeParamList line = NeParamList.makeParams().add((Object) null).add("B");
        assertEquals("select * from t -- note\nwhere b = ?",
                NeParamTools.handleSql("select * from t -- note\nwhere a = ? and b = ?", line));

        NeParamList hash = NeParamList.makeParams().add((Object) null).add("B");
        assertEquals("select * from t # note\nwhere b = ?",
                NeParamTools.handleSql("select * from t # note\nwhere a = ? and b = ?", hash));

        NeParamList block = NeParamList.makeParams().add((Object) null).add("B");
        assertEquals("select * from t /* note */ where b = ?",
                NeParamTools.handleSql("select * from t /* note */ where a = ? and b = ?", block));
    }

    @Test
    void handleSqlSkipsKeywordsInsideQuotesAndComments() {
        NeParamList only = NeParamList.makeParams().add((Object) null);
        assertComplexRejected("select * from t where name = 'x and y' or c = ?", only);

        NeParamList where = NeParamList.makeParams().add((Object) null);
        assertComplexRejected("select * from t where name = 'x where y' or c = ?", where);

        NeParamList comment = NeParamList.makeParams().add((Object) null).add("B");
        assertEquals("select * from t where b = ?",
                NeParamTools.handleSql("select * from t where /* and */ a = ? and b = ?", comment));

        NeParamList lineComment = NeParamList.makeParams().add((Object) null).add("B");
        assertEquals("select * from t -- and here\nwhere b = ?",
                NeParamTools.handleSql("select * from t -- and here\nwhere a = ? and b = ?", lineComment));
    }

    @Test
    void handleSqlRejectsOrGroupsAndEmptyWhere() {
        NeParamList orCase = NeParamList.makeParams().add((Object) null).add("B");
        assertComplexRejected("select * from t where a = ? or b = ?", orCase);

        NeParamList parenOr = NeParamList.makeParams().add("A").add((Object) null);
        assertComplexRejected("select * from t where a = ? and (b = ? or c = 1)", parenOr);

        NeParamList literalOr = NeParamList.makeParams().add((Object) null);
        assertComplexRejected("select * from t where name = 'x and y' or c = ?", literalOr);

        NeParamList onlyCondition = NeParamList.makeParams().add((Object) null);
        assertComplexRejected("select * from t where a = ?", onlyCondition);
    }

    private static void assertComplexRejected(String sql, NeParamList params) {
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> NeParamTools.handleSql(sql, params));
        assertTrue(error.getMessage().contains("ParameterBean.whereIf"), error.getMessage());
        assertTrue(error.getMessage().contains("andIf"), error.getMessage());
    }

    @Test
    void handleSqlStopsSafelyWhenParametersOutnumberPlaceholders() {
        NeParamList params = NeParamList.makeParams().add("A").add("B").add("C");
        assertEquals("select * from t where a = ? and b = ?",
                NeParamTools.handleSql("select * from t where a = ? and b = ?", params));
    }

    @Test
    void chainModeRejectsLegacyParameterContainerWrites() throws Exception {
        ParameterBean chained = ParameterBean.select("id").from("sample");
        IllegalStateException error = assertThrows(IllegalStateException.class, chained::getParametes);
        assertTrue(error.getMessage().contains("where"));

        // 兼容旧二进制的 public setter 必须存在，但链式模式下同样受守卫保护
        assertTrue(ParameterBean.class.getMethod("setParametes", NeParamList.class) != null);
        assertTrue(ParameterBean.class.getMethod("setSelect", StringBuffer.class) != null);
        assertTrue(ParameterBean.class.getMethod("setFrom", StringBuffer.class) != null);
        assertHint(() -> chained().setParametes(NeParamList.makeParams()), "where");
        assertHint(() -> chained().setSelect(new StringBuffer("select id")), "ParameterBean.select");
        assertHint(() -> chained().setFrom(new StringBuffer("from sample")), "from(");

        // 通过反射模拟历史代码把仅含 null 参数的旧容器写入链式实例，参数容器非空必须被检测到
        java.lang.reflect.Field parametes = ParameterBean.class.getDeclaredField("parametes");
        parametes.setAccessible(true);
        parametes.set(chained, NeParamList.makeParams().add((Object) null));
        assertThrows(IllegalStateException.class, chained::getParameterValues);
        assertThrows(IllegalStateException.class, chained::getParameters);
    }

    @Test
    void legacyParamTypesAreDeprecatedWithGuidance() {
        assertTrue(NeParamTools.class.isAnnotationPresent(Deprecated.class));
        assertTrue(NeParamList.class.isAnnotationPresent(Deprecated.class));
    }

    private static ParameterBean chained() {
        return ParameterBean.select("id").from("sample");
    }

    private static void assertHint(org.junit.jupiter.api.function.Executable action, String expectedHint) {
        IllegalStateException error = assertThrows(IllegalStateException.class, action);
        assertTrue(error.getMessage().contains(expectedHint),
                "异常信息应包含替代方案 " + expectedHint + "，实际: " + error.getMessage());
    }

    public static class Row {
        Long id;
    }
}
