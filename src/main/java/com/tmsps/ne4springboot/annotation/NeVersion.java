package com.tmsps.ne4springboot.annotation;

import java.lang.annotation.*;

/**
 * 乐观锁注解
 * <p>当前状态：仅为元数据注解，框架尚未实现乐观锁校验：UPDATE 语句不会附加版本条件、也不会自增版本号，
 * 并发更新防护需业务自行实现（计划在后续阶段落地）。</p>
 *
 * @author zhangwei 396033084@qq.com
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Inherited
public @interface NeVersion {

}
