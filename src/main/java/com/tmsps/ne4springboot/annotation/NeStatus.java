package com.tmsps.ne4springboot.annotation;

import java.lang.annotation.*;

/**
 * 逻辑删除
 * <p>当前状态：仅为元数据注解，框架尚未实现逻辑删除行为：CRUD 不会自动过滤 {@code status=-100}，
 * 也不会把删除转换为状态更新，需业务在查询/更新中显式处理（计划在后续阶段落地）。</p>
 *
 * @author zhangwei 396033084@qq.com
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Inherited
public @interface NeStatus {

}
