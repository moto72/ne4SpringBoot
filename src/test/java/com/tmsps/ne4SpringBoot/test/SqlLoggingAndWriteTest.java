package com.tmsps.ne4SpringBoot.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;

import com.tmsps.ne4SpringBoot.test.DynamicConditionTest.Row;
import com.tmsps.ne4springboot.annotation.PK;
import com.tmsps.ne4springboot.annotation.Table;
import com.tmsps.ne4springboot.base.BaseMySQLService;
import com.tmsps.ne4springboot.exception.NEServiceException;
import com.tmsps.ne4springboot.orm.OrmMappingSupport;
import com.tmsps.ne4springboot.orm.SqlLogger;
import com.tmsps.ne4springboot.orm.model.DataModel;
import com.tmsps.ne4springboot.orm.param.NeParamList;
import com.tmsps.ne4springboot.util.LockUtil;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

/**
 * WP-3 日志脱敏与写操作语义回归测试（对应 Q9）。
 */
@SuppressWarnings("deprecation")
class SqlLoggingAndWriteTest {

    private static final String SECRET = "S3CR3T-PAYLOAD-98765";

    @AfterEach
    void resetSwitches() {
        System.clearProperty("ne4.orm.strict-arguments");
    }

    @Test
    void strictArgumentsSwitchRestoresLegacyReturnValues() {
        BaseMySQLService service = new BaseMySQLService(new RecordingJdbcTemplate(0), null);
        SecretRow withoutPk = new SecretRow();
        withoutPk.setValtoField("secret", SECRET);

        // 默认严格（true）：非法参数抛 IllegalArgumentException（见 writeOperationsRejectIllegalArguments）
        System.setProperty("ne4.orm.strict-arguments", "false");
        assertEquals(0, service.update((DataModel) null));
        assertEquals(-1, service.updateTemplate(null));
        assertEquals(-1, service.deleteById(null, SecretRow.class));
        assertEquals(0, service.update(withoutPk));
        assertEquals(0, service.updateTemplate(withoutPk));
    }

    @Test
    void saveAndUpdateLogsDoNotContainParameterValues() {
        Logger logger = (Logger) LoggerFactory.getLogger(SqlLogger.class);
        Level originalLevel = logger.getLevel();
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        logger.setLevel(Level.DEBUG);
        System.clearProperty(SqlLogger.LOG_PARAMETER_VALUES_PROPERTY);
        try {
            RecordingJdbcTemplate jdbc = new RecordingJdbcTemplate(1);
            BaseMySQLService service = new BaseMySQLService(jdbc, null);
            SecretRow row = new SecretRow();
            row.setValtoField("id", 1L);
            row.setValtoField("secret", SECRET);

            service.save(row);
            service.update(row);

            List<ILoggingEvent> events = appender.list;
            assertFalse(events.isEmpty());
            boolean sawSave = false;
            boolean sawUpdate = false;
            for (ILoggingEvent event : events) {
                String message = event.getFormattedMessage();
                assertFalse(message.contains(SECRET), "日志不应包含参数值: " + message);
                if (message.contains("save SQL=")) {
                    sawSave = true;
                    assertTrue(message.contains("parameterCount=2"));
                    assertTrue(message.contains("java.lang.String"));
                }
                if (message.contains("update SQL=")) {
                    sawUpdate = true;
                    assertTrue(message.contains("parameterCount=2"));
                }
            }
            assertTrue(sawSave, "应输出 save 的 SQL 模板日志");
            assertTrue(sawUpdate, "应输出 update 的 SQL 模板日志");
        } finally {
            logger.detachAppender(appender);
            appender.stop();
            logger.setLevel(originalLevel);
        }
    }

    @Test
    void switchesCanBeInjectedFromEnvironment() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("ne4.orm.strict-mapping", "false")
                .withProperty("ne4.orm.inherited-fields", "false")
                .withProperty("ne4.orm.strict-arguments", "false")
                .withProperty("ne4.sql.log-parameter-values", "true");
        new BaseMySQLService(new RecordingJdbcTemplate(0), null, environment);
        try {
            assertFalse(OrmMappingSupport.isStrictMapping());
            assertFalse(OrmMappingSupport.isInheritedFieldsEnabled());
            assertFalse(OrmMappingSupport.isStrictArguments());
            assertTrue(SqlLogger.isLogParameterValuesEnabled());
        } finally {
            new BaseMySQLService(new RecordingJdbcTemplate(0), null, new MockEnvironment());
        }
        assertTrue(OrmMappingSupport.isStrictMapping());
        assertTrue(OrmMappingSupport.isInheritedFieldsEnabled());
        assertTrue(OrmMappingSupport.isStrictArguments());
        assertFalse(SqlLogger.isLogParameterValuesEnabled());
    }

    @Test
    void neParamListToStringOnlyReportsCount() {
        NeParamList params = NeParamList.makeParams().add(SECRET).add("second-secret");
        String text = params.toString();
        assertFalse(text.contains(SECRET));
        assertFalse(text.contains("second-secret"));
        assertEquals("NeParamList{parameterCount=2}", text);
    }

    @Test
    void writeOperationsRejectIllegalArguments() {
        BaseMySQLService service = new BaseMySQLService(new RecordingJdbcTemplate(0), null);

        assertThrows(IllegalArgumentException.class, () -> service.update((DataModel) null));
        assertThrows(IllegalArgumentException.class, () -> service.updateTemplate(null));
        assertThrows(IllegalArgumentException.class, () -> service.deleteById(null, SecretRow.class));

        SecretRow withoutPk = new SecretRow();
        withoutPk.setValtoField("secret", SECRET);
        assertThrows(IllegalArgumentException.class, () -> service.update(withoutPk));
        assertThrows(IllegalArgumentException.class, () -> service.updateTemplate(withoutPk));
    }

    @Test
    void updateOrThrowThrowsWhenNoRowAffected() {
        SecretRow row = new SecretRow();
        row.setValtoField("id", 1L);
        row.setValtoField("secret", SECRET);

        BaseMySQLService updated = new BaseMySQLService(new RecordingJdbcTemplate(1), null);
        assertEquals(1, updated.updateOrThrow(row));

        BaseMySQLService notUpdated = new BaseMySQLService(new RecordingJdbcTemplate(0), null);
        assertThrows(NEServiceException.class, () -> notUpdated.updateOrThrow(row));
    }

    @Test
    void lockUtilAssertsIsDeprecated() throws Exception {
        Method asserts = LockUtil.class.getMethod("asserts", boolean[].class);
        assertTrue(asserts.isAnnotationPresent(Deprecated.class));
    }

    @Table("secret_row")
    public static class SecretRow extends DataModel {
        @PK
        private Long id;
        private String secret;
    }

    static class RecordingJdbcTemplate extends JdbcTemplate {
        private final int rows;

        RecordingJdbcTemplate(int rows) {
            this.rows = rows;
        }

        @Override
        public int update(String sql, Object... args) {
            return rows;
        }

        @Override
        public int update(String sql, Object[] args, int[] argTypes) {
            return rows;
        }
    }
}
