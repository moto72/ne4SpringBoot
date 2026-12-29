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
 * <p>当前状态：仅为元数据注解，框架尚未实现防重复提交拦截；使用本注解不会阻止重复请求，
 * 业务需自行实现基于 Token 的幂等/防重控制（计划在后续阶段落地）。</p>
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
