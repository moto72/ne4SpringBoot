package com.tmsps.ne4SpringBoot.test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.Field;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.tmsps.ne4springboot.exception.NeMappingException;
import com.tmsps.ne4springboot.orm.ClassUtil;
import com.tmsps.ne4springboot.orm.OrmMappingSupport;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;

/**
 * WP-3.13 ArchUnit 架构约束：禁止 printStackTrace、ORM 不依赖 Web、异常层不反向依赖 ORM，
 * 以及异常不携带字段值的回归校验。
 */
class ArchitectureTest {

    private static JavaClasses mainClasses;

    @BeforeAll
    static void importMainClasses() {
        mainClasses = new ClassFileImporter().importPackages("com.tmsps.ne4springboot");
    }

    @Test
    void mainCodeDoesNotCallPrintStackTrace() {
        noClasses()
                .that().resideInAPackage("com.tmsps.ne4springboot..")
                .should().callMethod(Throwable.class, "printStackTrace")
                .allowEmptyShould(true)
                .check(mainClasses);
    }

    @Test
    void ormDoesNotDependOnWebPackages() {
        noClasses()
                .that().resideInAPackage("..orm..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("jakarta.servlet..", "org.springframework.web..", "org.springframework.http..")
                .allowEmptyShould(true)
                .check(mainClasses);
    }

    @Test
    void exceptionPackageDoesNotDependOnOrm() {
        noClasses()
                .that().resideInAPackage("..exception..")
                .should().dependOnClassesThat().resideInAPackage("..orm..")
                .allowEmptyShould(true)
                .check(mainClasses);
    }

    @Test
    void mappingExceptionsDoNotExposeFieldValues() throws Exception {
        Field countField = Sample.class.getDeclaredField("count");
        NeMappingException error = assertThrows(NeMappingException.class,
                () -> ClassUtil.trySetClassVal(countField, new Sample(), "secret-field-value-123"));
        assertFalse(error.getMessage().contains("secret-field-value-123"));
        assertFalse(error.getMessage().contains("secret"));
    }

    static class Sample {
        private Long count;
    }
}
