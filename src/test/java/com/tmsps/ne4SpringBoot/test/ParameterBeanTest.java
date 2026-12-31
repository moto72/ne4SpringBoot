package com.tmsps.ne4SpringBoot.test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import com.tmsps.ne4springboot.base.BaseMySQLService;
import com.tmsps.ne4springboot.orm.param.NeParamList;
import com.tmsps.ne4springboot.orm.param.ParameterBean;

class ParameterBeanTest {

    @Test
    @SuppressWarnings("deprecation")
    void legacySettersRemainForBinaryCompatibilityAndRejectChainMode() {
        NeParamList params = NeParamList.makeParams().add(1);
        StringBuffer select = new StringBuffer("select * from t");
        StringBuffer from = new StringBuffer("from t");

        ParameterBean legacy = new ParameterBean();
        legacy.setParametes(params);
        legacy.setSelect(select);
        legacy.setFrom(from);
        assertSame(params, legacy.getParametes());
        assertEquals("select * from t", legacy.getSelectSQL());
        assertEquals("from t", legacy.getFromSQL());

        ParameterBean chain = ParameterBean.select("id").from("t");
        assertThrows(IllegalStateException.class, () -> chain.setParametes(params));
        assertThrows(IllegalStateException.class, () -> chain.setSelect(select));
        assertThrows(IllegalStateException.class, () -> chain.setFrom(from));
    }

    @Test
    void chainBuildsStableSqlAndKeepsParameterOrder() {
        LocalDateTime created = LocalDateTime.of(2026, 9, 17, 12, 0);

        ParameterBean query = ParameterBean.select("m.id, m.name")
                .from("agent_model m")
                .join("LEFT JOIN provider p ON p.id = m.provider_id AND p.type = ?", 2)
                .where("m.tenant_id = ?", 8L)
                .and("m.created >= ?", created)
                .or("(m.status = ? AND m.deleted_at IS NULL)", 1)
                .orderBy("m.sort DESC, m.id DESC")
                .limit(20)
                .offset(40);

        assertEquals("SELECT m.id, m.name FROM agent_model m "
                + "LEFT JOIN provider p ON p.id = m.provider_id AND p.type = ? "
                + "WHERE m.tenant_id = ? AND m.created >= ? "
                + "OR (m.status = ? AND m.deleted_at IS NULL) "
                + "ORDER BY m.sort DESC, m.id DESC LIMIT 20 OFFSET 40", query.getSQL());
        assertArrayEquals(new Object[] {2, 8L, created, 1}, query.getParameterValues());
    }

    @Test
    void dynamicConditionsAreExplicitAndNullRemainsBound() {
        ParameterBean query = ParameterBean.select("m.id")
                .from("agent_model m")
                .whereIf(false, "m.ignored = ?", "ignored")
                .where("m.deleted_at = ?", (Object) null)
                .andIf(false, "m.type = ?", "ignored")
                .orIf(true, "m.status = ?", 1);

        assertEquals("SELECT m.id FROM agent_model m WHERE m.deleted_at = ? OR m.status = ?", query.getSQL());
        assertArrayEquals(new Object[] {null, 1}, query.getParameterValues());
        assertThrows(UnsupportedOperationException.class, () -> query.getParameters().add("unsafe"));
    }

    @Test
    void placeholderScannerIgnoresQuotedAndCommentedQuestionMarks() {
        ParameterBean query = ParameterBean.select("m.id")
                .from("agent_model m")
                .where("m.text = '?' AND m.code = ? /* ? */ -- ?\nAND m.tag = \"?\"", "safe");

        assertArrayEquals(new Object[] {"safe"}, query.getParameterValues());
    }

    @Test
    void invalidFragmentsOrderCountsAndPaginationFailFast() {
        assertThrows(IllegalArgumentException.class, () -> ParameterBean.select(" "));
        assertThrows(IllegalStateException.class, () -> ParameterBean.select("id").where("id = ?", 1));
        assertThrows(IllegalStateException.class,
                () -> ParameterBean.select("id").from("sample").and("id = ?", 1));
        assertThrows(IllegalArgumentException.class,
                () -> ParameterBean.select("id").from("sample").where("id = ?"));
        assertThrows(IllegalStateException.class,
                () -> ParameterBean.select("id").from("sample").where("id = ?", 1).where("name = ?", "x"));
        assertThrows(IllegalStateException.class,
                () -> ParameterBean.select("id").from("sample").orderBy("id").orderBy("name"));
        assertThrows(IllegalArgumentException.class,
                () -> ParameterBean.select("id").from("sample").limit(0));
        assertThrows(IllegalArgumentException.class,
                () -> ParameterBean.select("id").from("sample").limit(ParameterBean.MAX_LIMIT + 1));
        assertThrows(IllegalStateException.class,
                () -> ParameterBean.select("id").from("sample").offset(0));
        assertThrows(IllegalArgumentException.class,
                () -> ParameterBean.select("id").from("sample").limit(1).offset(-1));
    }

    @Test
    void maliciousParameterValuesStayOutOfSqlTemplate() {
        String injection = "'; DROP TABLE agent_model; --";
        String quoted = "a\" OR 1=1 --";
        ParameterBean query = ParameterBean.select("m.id")
                .from("agent_model m")
                .where("m.name = ?", injection)
                .and("m.remark = ?", quoted);

        assertEquals("SELECT m.id FROM agent_model m WHERE m.name = ? AND m.remark = ?", query.getSQL());
        assertArrayEquals(new Object[] {injection, quoted}, query.getParameterValues());
    }

    @Test
    void exceptionMessagesDoNotExposeParameterValues() {
        IllegalArgumentException mismatch = assertThrows(IllegalArgumentException.class,
                () -> ParameterBean.select("id").from("sample").where("a = ? AND b = ?", "secret-value"));

        String message = mismatch.getMessage();
        assertFalse(message.contains("secret-value"));
        assertTrue(message.contains("where"));
        assertTrue(message.contains("2"));
        assertTrue(message.contains("1"));
    }

    @Test
    void toStringDoesNotExposeParameterValues() {
        ParameterBean query = ParameterBean.select("id").from("sample").where("secret = ?", "private-value");

        assertTrue(query.toString().contains("parameterCount=1"));
        assertFalse(query.toString().contains("private-value"));
    }

    @SuppressWarnings("deprecation")
    @Test
    void legacyApiKeepsSqlAndParameterBehavior() {
        ParameterBean query = new ParameterBean();
        query.selectSQL("select id");
        query.fromSQL("from sample");
        query.sqlParameterAppend("where name = ?", "alice");
        query.sqlParameterAppend("and ignored = ?", " ");
        query.sqlAppendLike("and title like ?", "engineer");

        assertEquals("select id from sample where name = ? and title like ?", query.getSQL());
        assertArrayEquals(new Object[] {"alice", "%engineer%"}, query.getParametes().getParamValues());
        assertArrayEquals(new Object[] {"alice", "%engineer%"}, query.getParameterValues());
    }

    @Test
    void serviceOverloadsExecuteQueryTemplateAndRejectNull() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        NamedParameterJdbcTemplate namedTemplate = mock(NamedParameterJdbcTemplate.class);
        List<Map<String, Object>> rows = List.of(Map.of("id", 7L));
        when(jdbcTemplate.queryForList(anyString(), any(Object[].class))).thenReturn(rows);
        BaseMySQLService service = new BaseMySQLService(jdbcTemplate, namedTemplate);
        ParameterBean query = ParameterBean.select("id").from("sample").where("status = ?", 1);

        assertEquals(rows, service.findList(query));
        when(jdbcTemplate.queryForList(anyString(), any(Object[].class))).thenReturn(List.of());
        assertEquals(List.of(), service.findList(QueryRow.class, query));
        assertNull(service.findObj(QueryRow.class, query));
        assertThrows(NullPointerException.class, () -> service.findList((ParameterBean) null));
        assertThrows(NullPointerException.class, () -> service.findList(Map.class, null));
        assertThrows(NullPointerException.class, () -> service.findObj(Map.class, null));
    }

    static class QueryRow {
        Long id;
    }
}
