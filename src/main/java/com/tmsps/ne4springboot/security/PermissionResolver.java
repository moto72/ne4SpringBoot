package com.tmsps.ne4springboot.security;

import java.lang.reflect.Method;

/**
 * {@code @Permissions} 权限解析 SPI：由业务提供实现（Spring Bean），在
 * {@code ne4.security.permissions-enabled=true} 时用于判定当前调用者是否拥有指定权限。
 */
public interface PermissionResolver {

	/**
	 * 判定当前调用者是否拥有指定权限。
	 *
	 * @param permission 权限标识（来自 {@code @Permissions#name()} 或 {@code follow()}）
	 * @param method 被调用方法
	 * @return 拥有权限返回 true
	 */
	boolean hasPermission(String permission, Method method);
}
