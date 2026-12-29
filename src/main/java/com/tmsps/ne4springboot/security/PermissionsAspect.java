package com.tmsps.ne4springboot.security;

import java.lang.reflect.Method;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.beans.factory.ObjectProvider;

import com.tmsps.ne4springboot.annotation.Permissions;
import com.tmsps.ne4springboot.exception.NEServiceException;
import com.tmsps.ne4springboot.orm.OrmMappingSupport;

import lombok.extern.slf4j.Slf4j;

/**
 * {@code @Permissions} 权限校验切面。
 * <p>
 * 仅在 {@code ne4.security.permissions-enabled=true} 时生效；开启但未提供
 * {@link PermissionResolver} Bean 时输出 ERROR 并抛出 {@link IllegalStateException}（不静默放行）。
 * 关闭时直接放行，行为与未实现前一致。
 */
@Slf4j
@Aspect
public class PermissionsAspect {

	private final ObjectProvider<PermissionResolver> resolverProvider;

	public PermissionsAspect(ObjectProvider<PermissionResolver> resolverProvider) {
		this.resolverProvider = resolverProvider;
	}

	@Around("@annotation(permissions)")
	public Object around(ProceedingJoinPoint joinPoint, Permissions permissions) throws Throwable {
		if (!OrmMappingSupport.isPermissionsEnabled()) {
			return joinPoint.proceed();
		}
		PermissionResolver resolver = resolverProvider.getIfAvailable();
		if (resolver == null) {
			log.error("ne4.security.permissions-enabled=true 但未提供 PermissionResolver Bean，拒绝执行: {}",
					permissions.name());
			throw new IllegalStateException("启用 @Permissions 校验需要提供 PermissionResolver Bean");
		}
		Method method = ((MethodSignature) joinPoint.getSignature()).getMethod();
		boolean allowed = check(resolver, permissions.name(), method) || check(resolver, permissions.follow(), method);
		if (!allowed) {
			throw new NEServiceException("无权限访问: " + permissions.name());
		}
		return joinPoint.proceed();
	}

	private static boolean check(PermissionResolver resolver, String permission, Method method) {
		return permission != null && !permission.isBlank() && resolver.hasPermission(permission, method);
	}
}
