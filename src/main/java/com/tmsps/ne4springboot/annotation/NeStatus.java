package com.tmsps.ne4springboot.annotation;

import java.lang.annotation.*;

/**
 * 逻辑删除
 * <p>实现语义：当 {@code ne4.orm.logical-delete-enabled=true} 时，{@code MySQLUtil.getSelectSQL}
 * （{@code findById} 使用）自动附加 {@code <状态列> <> -100} 过滤；{@code MySQLUtil.getDelRealSQL}
 * （{@code deleteById} 使用）转换为 {@code update ... set <状态列> = -100 where ...}；
 * 带实体类参数的 {@code findList(Class, ...)}、{@code findObj(Class, ...)} 以及
 * {@code pageinate(Class, Page, ...)} 重载会在顶层 WHERE 追加 {@code <状态列> <> -100} 过滤；
 * 无实体类参数的原始 SQL / Map 查询入口与自定义 SQL 仍需业务自行过滤。开关默认 false，
 * 关闭时生成的 SQL 与未实现前逐字节一致。</p>
 *
 * @author zhangwei 396033084@qq.com
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Inherited
public @interface NeStatus {

}
