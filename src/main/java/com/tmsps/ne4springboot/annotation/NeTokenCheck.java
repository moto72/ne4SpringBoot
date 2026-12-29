package com.tmsps.ne4springboot.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * @ClassName: NeTokenCheck
 * @Description: 防止重复提交的Token
 * @author: zhangwei(Mr.z).396033084@qq.com @date： 2024/02/19
 * @Copyright: 行歌信息
 * <p>实现语义：当 {@code ne4.web.token-check-enabled=true} 时，由 {@code TokenCheckAspect}
 * 调用 {@code TokenStore.tryAcquire(令牌, expireSeconds)} 获取一次性操作令牌，重复提交抛
 * {@code NEServiceException}；开启但未提供 {@code TokenStore} Bean 时启动失败（fail-fast）。
 * 开关默认 false，关闭时不注册切面、行为与未实现前一致。</p>
 */
@Inherited
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface NeTokenCheck {

	String value() default "value";

	/**
	 * 防重复操作过期时间
	 */
	long expireSeconds() default 10;
}
