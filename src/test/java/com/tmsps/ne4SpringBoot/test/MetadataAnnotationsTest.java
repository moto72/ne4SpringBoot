package com.tmsps.ne4SpringBoot.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;

import com.tmsps.ne4springboot.annotation.Column;
import com.tmsps.ne4springboot.annotation.NeStatus;
import com.tmsps.ne4springboot.annotation.NeTokenCheck;
import com.tmsps.ne4springboot.annotation.NeVersion;
import com.tmsps.ne4springboot.annotation.PK;
import com.tmsps.ne4springboot.annotation.Permissions;
import com.tmsps.ne4springboot.annotation.Table;
import com.tmsps.ne4springboot.annotation.Uniqueness;
import com.tmsps.ne4springboot.base.BaseMySQLService;
import com.tmsps.ne4springboot.config.Ne4AutoConfiguration;
import com.tmsps.ne4springboot.exception.NEServiceException;
import com.tmsps.ne4springboot.orm.MySQLUtil;
import com.tmsps.ne4springboot.orm.OrmMappingSupport;
import com.tmsps.ne4springboot.orm.model.DataModel;
import com.tmsps.ne4springboot.security.PermissionResolver;
import com.tmsps.ne4springboot.security.PermissionsAspect;
import com.tmsps.ne4springboot.security.TokenCheckAspect;
import com.tmsps.ne4springboot.security.TokenStore;

/**
 * WP-2.7 五个元数据注解测试：默认关闭时行为/SQL 不变，开启时生效。
 */
@SuppressWarnings("unchecked")
class MetadataAnnotationsTest {

    @AfterEach
    void resetSwitches() {
        OrmMappingSupport.configure(new MockEnvironment());
    }

    @Test
    void allFiveSwitchesDefaultToFalse() {
        assertFalse(OrmMappingSupport.isPermissionsEnabled());
        assertFalse(OrmMappingSupport.isTokenCheckEnabled());
        assertFalse(OrmMappingSupport.isOptimisticLockEnabled());
        assertFalse(OrmMappingSupport.isLogicalDeleteEnabled());
        assertFalse(OrmMappingSupport.isUniquenessEnabled());
    }

    @Test
    void ormAnnotationSwitchesKeepSqlByteIdenticalWhenDisabled() {
        assertEquals("update annot_row set `name`= ?,`version`= ?,`status`= ?,`email`= ? where id = ?",
                MySQLUtil.getUpdateSQL(AnnotEntity.class));
        assertEquals("select * from  annot_row where id = ?", MySQLUtil.getSelectSQL(AnnotEntity.class, false));
        assertEquals("delete from annot_row where id = ?", MySQLUtil.getDelRealSQL(AnnotEntity.class));
    }

    @Test
    void optimisticLockEnabledChangesUpdateSql() {
        OrmMappingSupport.setOptimisticLockEnabled(true);
        assertEquals(
                "update annot_row set `name`= ?,`status`= ?,`email`= ?,`version`= `version` + 1 where id = ? and `version` = ?",
                MySQLUtil.getUpdateSQL(AnnotEntity.class));

        AnnotEntity obj = new AnnotEntity();
        obj.setValtoField("id", 1L);
        obj.setValtoField("name", "n");
        obj.setValtoField("version", 2L);
        assertEquals(
                "update annot_row set `name`= ?,`version`= `version` + 1 where id = ? and `version` = ?",
                MySQLUtil.getChangeUpdateSQL(obj));

        OrmMappingSupport.setOptimisticLockEnabled(false);
        assertEquals("update annot_row set `name`= ?,`version`= ?,`status`= ?,`email`= ? where id = ?",
                MySQLUtil.getUpdateSQL(AnnotEntity.class));
    }

    @Test
    void logicalDeleteEnabledFiltersSelectAndConvertsDeleteToUpdate() {
        OrmMappingSupport.setLogicalDeleteEnabled(true);
        assertEquals("select * from  annot_row where id = ? and `status` <> -100",
                MySQLUtil.getSelectSQL(AnnotEntity.class, false));
        assertEquals("update annot_row set `status` = -100 where id = ?",
                MySQLUtil.getDelRealSQL(AnnotEntity.class));

        OrmMappingSupport.setLogicalDeleteEnabled(false);
        assertEquals("delete from annot_row where id = ?", MySQLUtil.getDelRealSQL(AnnotEntity.class));
    }

    @Test
    void optimisticLockUpdateBindsVersionIncrementsObjectAndFailsOnConflict() {
        OrmMappingSupport.setOptimisticLockEnabled(true);
        StubJdbcTemplate jdbc = new StubJdbcTemplate();
        jdbc.affectedRows = 1;
        BaseMySQLService service = new BaseMySQLService(jdbc, null);
        AnnotEntity obj = new AnnotEntity();
        obj.setValtoField("id", 1L);
        obj.setValtoField("name", "n");
        obj.setValtoField("version", 3L);

        assertEquals(1, service.update(obj));
        assertTrue(jdbc.updateSql.contains("`version`= `version` + 1 where id = ? and `version` = ?"));
        assertEquals(java.util.Arrays.asList("n", null, null, 1L, 3L), java.util.Arrays.asList(jdbc.updateArgs));
        assertEquals(4L, obj.getFieldValByName("version"));

        jdbc.affectedRows = 0;
        AnnotEntity stale = new AnnotEntity();
        stale.setValtoField("id", 1L);
        stale.setValtoField("name", "n");
        stale.setValtoField("version", 3L);
        assertThrows(NEServiceException.class, () -> service.update(stale));
        assertEquals(3L, stale.getFieldValByName("version"));

        // updateTemplate 同样附加版本条件并自增
        jdbc.affectedRows = 1;
        AnnotEntity template = new AnnotEntity();
        template.setValtoField("id", 2L);
        template.setValtoField("name", "m");
        template.setValtoField("version", 5L);
        assertEquals(1, service.updateTemplate(template));
        assertTrue(jdbc.updateSql.contains("`version`= `version` + 1 where id = ? and `version` = ?"));
        assertEquals(6L, template.getFieldValByName("version"));
    }

    @Test
    void uniquenessChecksOnSaveAndUpdateOnlyWhenEnabled() {
        StubJdbcTemplate jdbc = new StubJdbcTemplate();
        BaseMySQLService service = new BaseMySQLService(jdbc, null);
        AnnotEntity obj = new AnnotEntity();
        obj.setValtoField("id", 1L);
        obj.setValtoField("name", "n");
        obj.setValtoField("email", "a@b.com");

        // 关闭时不查重
        service.save(obj);
        assertEquals(0, jdbc.countQueries);

        // 开启后查重：命中则抛异常
        OrmMappingSupport.setUniquenessEnabled(true);
        jdbc.countResult = 1L;
        NEServiceException duplicate = assertThrows(NEServiceException.class, () -> service.save(obj));
        assertTrue(duplicate.getMessage().contains("email"));
        assertEquals("select count(*) from annot_row where `email` = ?", jdbc.lastCountSql);
        assertEquals(List.of("a@b.com"), java.util.Arrays.asList(jdbc.lastCountArgs));

        // 未命中则继续写入
        jdbc.countResult = 0L;
        service.save(obj);
        assertTrue(jdbc.updateSql.startsWith("insert into annot_row"));

        // update 查重排除自身主键
        service.update(obj);
        assertEquals("select count(*) from annot_row where `email` = ? and `id` <> ?", jdbc.lastCountSql);
        assertEquals(List.of("a@b.com", 1L), java.util.Arrays.asList(jdbc.lastCountArgs));
    }

    @Test
    void permissionsAspectRespectsSwitchResolverAndFailsFastWhenResolverMissing() throws Throwable {
        Method method = PermissionSample.class.getMethod("secured");
        Permissions ann = method.getAnnotation(Permissions.class);
        ProceedingJoinPoint pjp = mock(ProceedingJoinPoint.class);
        MethodSignature signature = mock(MethodSignature.class);
        when(pjp.getSignature()).thenReturn(signature);
        when(signature.getMethod()).thenReturn(method);
        when(pjp.proceed()).thenReturn("ok");
        ObjectProvider<PermissionResolver> provider = mock(ObjectProvider.class);
        PermissionsAspect aspect = new PermissionsAspect(provider);

        // 关闭：直接放行且不需要 resolver
        assertEquals("ok", aspect.around(pjp, ann));

        // 开启 + 无 resolver：fail-fast 异常
        OrmMappingSupport.setPermissionsEnabled(true);
        when(provider.getIfAvailable()).thenReturn(null);
        assertThrows(IllegalStateException.class, () -> aspect.around(pjp, ann));

        // 开启 + 无权限：拒绝
        when(provider.getIfAvailable()).thenReturn((permission, m) -> false);
        assertThrows(NEServiceException.class, () -> aspect.around(pjp, ann));

        // 开启 + 有权限：放行
        when(provider.getIfAvailable()).thenReturn((permission, m) -> true);
        assertEquals("ok", aspect.around(pjp, ann));
        verify(pjp, org.mockito.Mockito.times(2)).proceed();
    }

    @Test
    void tokenCheckAspectRespectsSwitchStoreAndFailsFastWhenStoreMissing() throws Throwable {
        Method method = TokenSample.class.getMethod("submit");
        NeTokenCheck ann = method.getAnnotation(NeTokenCheck.class);
        ProceedingJoinPoint pjp = mock(ProceedingJoinPoint.class);
        MethodSignature signature = mock(MethodSignature.class);
        when(pjp.getSignature()).thenReturn(signature);
        when(signature.getMethod()).thenReturn(method);
        when(pjp.proceed()).thenReturn("submitted");
        ObjectProvider<TokenStore> provider = mock(ObjectProvider.class);
        TokenCheckAspect aspect = new TokenCheckAspect(provider);

        assertEquals("submitted", aspect.around(pjp, ann));

        OrmMappingSupport.setTokenCheckEnabled(true);
        when(provider.getIfAvailable()).thenReturn(null);
        assertThrows(IllegalStateException.class, () -> aspect.around(pjp, ann));

        when(provider.getIfAvailable()).thenReturn((token, expire) -> false);
        assertThrows(NEServiceException.class, () -> aspect.around(pjp, ann));

        List<String> acquired = new ArrayList<>();
        when(provider.getIfAvailable()).thenReturn((token, expire) -> {
            acquired.add(token + "#" + expire);
            return true;
        });
        assertEquals("submitted", aspect.around(pjp, ann));
        assertEquals(1, acquired.size());
        assertTrue(acquired.get(0).startsWith("order-token:"));
        assertTrue(acquired.get(0).endsWith("#5"));
    }

    @Test
    void autoConfigurationFailsFastWhenAnnotationSwitchEnabledWithoutSpiBean() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(Ne4AutoConfiguration.class))
                .withPropertyValues("ne4.security.permissions-enabled=true")
                .run(context -> {
                    assertTrue(context.getStartupFailure() != null);
                });

        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(Ne4AutoConfiguration.class))
                .withPropertyValues("ne4.web.token-check-enabled=true")
                .run(context -> {
                    assertTrue(context.getStartupFailure() != null);
                });

        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(Ne4AutoConfiguration.class))
                .withPropertyValues("ne4.security.permissions-enabled=true")
                .withBean(PermissionResolver.class, () -> (permission, method) -> true)
                .run(context -> {
                    assertTrue(context.getStartupFailure() == null);
                    assertEquals(1, context.getBeansOfType(PermissionsAspect.class).size());
                });
    }

    @Test
    void switchesAreAllFalseByDefaultAndCanBeReadFromEnvironment() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(Ne4AutoConfiguration.class))
                .run(context -> {
                    assertFalse(context.getBean(com.tmsps.ne4springboot.config.Ne4Properties.class)
                            .getSecurity().getPermissionsEnabled());
                    assertFalse(OrmMappingSupport.isOptimisticLockEnabled());
                    assertFalse(OrmMappingSupport.isLogicalDeleteEnabled());
                    assertFalse(OrmMappingSupport.isUniquenessEnabled());
                });

        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(Ne4AutoConfiguration.class))
                .withPropertyValues(
                        "ne4.security.permissions-enabled=false",
                        "ne4.web.token-check-enabled=false",
                        "ne4.orm.optimistic-lock-enabled=false",
                        "ne4.orm.logical-delete-enabled=false",
                        "ne4.orm.uniqueness-enabled=false")
                .run(context -> {
                    assertFalse(OrmMappingSupport.isPermissionsEnabled());
                    assertFalse(OrmMappingSupport.isTokenCheckEnabled());
                    assertFalse(OrmMappingSupport.isOptimisticLockEnabled());
                    assertFalse(OrmMappingSupport.isLogicalDeleteEnabled());
                    assertFalse(OrmMappingSupport.isUniquenessEnabled());
                });
    }

    @Table("annot_row")
    public static class AnnotEntity extends DataModel {
        @PK
        private Long id;
        private String name;
        @NeVersion
        private Long version;
        @NeStatus
        private Integer status;
        @Uniqueness
        @Column(name = "email")
        private String email;
    }

    public static class PermissionSample {
        @Permissions(name = "user:add", follow = "user:uniqueCheck")
        public void secured() {
        }
    }

    public static class TokenSample {
        @NeTokenCheck(value = "order-token", expireSeconds = 5)
        public String submit() {
            return "submitted";
        }
    }

    static class StubJdbcTemplate extends JdbcTemplate {
        int affectedRows = 1;
        Long countResult = 0L;
        int countQueries = 0;
        String updateSql;
        Object[] updateArgs;
        String lastCountSql;
        Object[] lastCountArgs;

        @Override
        public int update(String sql, Object... args) {
            this.updateSql = sql;
            this.updateArgs = args;
            return affectedRows;
        }

        @Override
        public <T> T queryForObject(String sql, Class<T> requiredType, Object... args) {
            this.countQueries++;
            this.lastCountSql = sql;
            this.lastCountArgs = args;
            return requiredType.cast(countResult);
        }
    }
}
