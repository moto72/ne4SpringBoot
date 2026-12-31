package com.tmsps.ne4SpringBoot.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

import org.junit.jupiter.api.Test;

import com.tmsps.ne4springboot.base.BaseMySQLService;
import com.tmsps.ne4springboot.base.IBaseService;
import com.tmsps.ne4springboot.orm.param.ParameterBean;

/**
 * V-11 兼容性测试：未覆写三个 ParameterBean 查询方法的自定义 IBaseService 实现可加载，
 * 调用时抛出 UnsupportedOperationException；BaseMySQLService 仍提供覆写实现。
 */
class InterfaceDefaultCompatibilityTest {

    @Test
    void threeParameterBeanMethodsAreDefaultOnInterface() throws Exception {
        for (Method method : new Method[] {
                IBaseService.class.getMethod("findList", ParameterBean.class),
                IBaseService.class.getMethod("findList", Class.class, ParameterBean.class),
                IBaseService.class.getMethod("findObj", Class.class, ParameterBean.class) }) {
            assertTrue(method.isDefault(), method + " 必须是 default 方法");
            assertFalse(java.lang.reflect.Modifier.isAbstract(method.getModifiers()));
        }
        assertTrue(BaseMySQLService.class.getDeclaredMethod("findList", ParameterBean.class) != null);
        assertTrue(BaseMySQLService.class.getDeclaredMethod("findList", Class.class, ParameterBean.class) != null);
        assertTrue(BaseMySQLService.class.getDeclaredMethod("findObj", Class.class, ParameterBean.class) != null);
    }

    @Test
    void implementationWithoutOverridesLoadsAndThrowsUnsupportedOperationException() {
        InvocationHandler handler = (proxy, method, args) -> {
            if (method.isDefault()) {
                return InvocationHandler.invokeDefault(proxy, method, args);
            }
            return null;
        };
        IBaseService minimal = (IBaseService) Proxy.newProxyInstance(
                IBaseService.class.getClassLoader(), new Class<?>[] { IBaseService.class }, handler);

        ParameterBean query = ParameterBean.select("id").from("t");
        UnsupportedOperationException first = assertThrows(UnsupportedOperationException.class,
                () -> minimal.findList(query));
        assertEquals("该方法为兼容性默认实现，自定义 IBaseService 实现类需覆写；BaseMySQLService 已提供实现",
                first.getMessage());
        assertThrows(UnsupportedOperationException.class, () -> minimal.findList(String.class, query));
        assertThrows(UnsupportedOperationException.class, () -> minimal.findObj(String.class, query));
    }
}
