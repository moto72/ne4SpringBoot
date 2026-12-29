package com.tmsps.ne4SpringBoot.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.core.io.ClassPathResource;

import com.tmsps.ne4springboot.config.Ne4AutoConfiguration;
import com.tmsps.ne4springboot.config.Ne4Properties;
import com.tmsps.ne4springboot.orm.OrmMappingSupport;
import com.tmsps.ne4springboot.orm.SqlLogger;

/**
 * WP-2.1 自动配置测试：自动配置注册生效、未配置时默认值不变、优先级顺序保持。
 */
class Ne4AutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(Ne4AutoConfiguration.class));

    @AfterEach
    void resetSwitches() {
        System.clearProperty(OrmMappingSupport.STRICT_MAPPING_PROPERTY);
        System.clearProperty(OrmMappingSupport.INHERITED_FIELDS_PROPERTY);
        System.clearProperty(OrmMappingSupport.STRICT_ARGUMENTS_PROPERTY);
        System.clearProperty(SqlLogger.LOG_PARAMETER_VALUES_PROPERTY);
        // 清除自动配置留下的静态覆盖
        OrmMappingSupport.configure(new MockEnvironment());
        SqlLogger.configure(new MockEnvironment());
    }

    @Test
    void autoConfigurationImportIsRegistered() throws Exception {
        try (InputStream in = new ClassPathResource(
                "META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports").getInputStream()) {
            String content = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(content.contains("com.tmsps.ne4springboot.config.Ne4AutoConfiguration"));
        }
    }

    @Test
    void defaultsRemainUnchangedWhenNothingConfigured() {
        runner.run(context -> {
            assertNotNull(context.getBean(Ne4AutoConfiguration.class));
            Ne4Properties properties = context.getBean(Ne4Properties.class);
            assertNotNull(properties);
            assertTrue(properties.getOrm().getStrictMapping());
            assertTrue(properties.getOrm().getInheritedFields());
            assertTrue(properties.getOrm().getStrictArguments());
            assertFalse(properties.getSql().getLogParameterValues());

            assertTrue(OrmMappingSupport.isStrictMapping());
            assertTrue(OrmMappingSupport.isInheritedFieldsEnabled());
            assertTrue(OrmMappingSupport.isStrictArguments());
            assertFalse(SqlLogger.isLogParameterValuesEnabled());
        });
    }

    @Test
    void applicationPropertiesApplyEvenWithoutBaseMySQLService() {
        runner.withPropertyValues(
                "ne4.orm.strict-mapping=false",
                "ne4.orm.inherited-fields=false",
                "ne4.orm.strict-arguments=false",
                "ne4.sql.log-parameter-values=true")
                .run(context -> {
                    Ne4Properties properties = context.getBean(Ne4Properties.class);
                    assertFalse(properties.getOrm().getStrictMapping());
                    assertFalse(properties.getOrm().getInheritedFields());
                    assertFalse(properties.getOrm().getStrictArguments());
                    assertTrue(properties.getSql().getLogParameterValues());

                    assertFalse(OrmMappingSupport.isStrictMapping());
                    assertFalse(OrmMappingSupport.isInheritedFieldsEnabled());
                    assertFalse(OrmMappingSupport.isStrictArguments());
                    assertTrue(SqlLogger.isLogParameterValuesEnabled());
                });
    }

    @Test
    void environmentBeatsSystemPropertyWhichBeatsDefault() {
        // 未配置时：系统属性生效
        System.setProperty(OrmMappingSupport.STRICT_MAPPING_PROPERTY, "false");
        runner.run(context -> assertFalse(OrmMappingSupport.isStrictMapping()));

        // Environment 配置优先于系统属性
        runner.withPropertyValues("ne4.orm.strict-mapping=true")
                .run(context -> assertTrue(OrmMappingSupport.isStrictMapping()));

        // 再次以空环境构建：未配置键清除静态覆盖，回退系统属性
        runner.run(context -> assertFalse(OrmMappingSupport.isStrictMapping()));

        // 清除系统属性后回到默认 true
        System.clearProperty(OrmMappingSupport.STRICT_MAPPING_PROPERTY);
        runner.run(context -> assertTrue(OrmMappingSupport.isStrictMapping()));
    }

    @Test
    void staticSettersRemainSupported() {
        OrmMappingSupport.setStrictMapping(false);
        SqlLogger.setLogParameterValues(true);
        assertFalse(OrmMappingSupport.isStrictMapping());
        assertTrue(SqlLogger.isLogParameterValuesEnabled());
        // 空 Environment 配置清除未配置键的静态覆盖
        OrmMappingSupport.configure(new MockEnvironment());
        SqlLogger.configure(new MockEnvironment());
        assertTrue(OrmMappingSupport.isStrictMapping());
        assertFalse(SqlLogger.isLogParameterValuesEnabled());
    }
}
