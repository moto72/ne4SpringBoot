package com.tmsps.ne4springboot.security;

import java.lang.reflect.Method;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.beans.factory.ObjectProvider;

import com.tmsps.ne4springboot.annotation.NeTokenCheck;
import com.tmsps.ne4springboot.exception.NEServiceException;
import com.tmsps.ne4springboot.orm.OrmMappingSupport;

import lombok.extern.slf4j.Slf4j;

/**
 * {@code @NeTokenCheck} 防重复提交切面。
 * <p>
 * 仅在 {@code ne4.web.token-check-enabled=true} 时生效；开启但未提供 {@link TokenStore} Bean 时输出 ERROR
 * 并抛出 {@link IllegalStateException}（不静默放行）。关闭时直接放行，行为与未实现前一致。
 */
@Slf4j
@Aspect
public class TokenCheckAspect {

	private final ObjectProvider<TokenStore> tokenStoreProvider;

	public TokenCheckAspect(ObjectProvider<TokenStore> tokenStoreProvider) {
		this.tokenStoreProvider = tokenStoreProvider;
	}

	@Around("@annotation(tokenCheck)")
	public Object around(ProceedingJoinPoint joinPoint, NeTokenCheck tokenCheck) throws Throwable {
		if (!OrmMappingSupport.isTokenCheckEnabled()) {
			return joinPoint.proceed();
		}
		TokenStore tokenStore = tokenStoreProvider.getIfAvailable();
		if (tokenStore == null) {
			log.error("ne4.web.token-check-enabled=true 但未提供 TokenStore Bean，拒绝执行");
			throw new IllegalStateException("启用 @NeTokenCheck 需要提供 TokenStore Bean");
		}
		Method method = ((MethodSignature) joinPoint.getSignature()).getMethod();
		String token = tokenCheck.value() + ":" + method.getDeclaringClass().getName() + "." + method.getName();
		if (!tokenStore.tryAcquire(token, tokenCheck.expireSeconds())) {
			throw new NEServiceException("重复提交，请稍后再试");
		}
		return joinPoint.proceed();
	}
}
