package com.tmsps.ne4springboot.annotation;

import java.lang.annotation.*;

/**
 * 乐观锁注解
 * <p>实现语义：当 {@code ne4.orm.optimistic-lock-enabled=true} 时，{@code update}/{@code updateTemplate}
 * 的 SET 中排除该字段普通赋值并改为 {@code 版本列 = 版本列 + 1}，WHERE 附加 {@code and 版本列 = ?}；
 * 受影响行数不为 1 抛 {@code NEServiceException}，成功后对象版本号自增。开关默认 false，
 * 关闭时生成的 SQL 与未实现前逐字节一致。</p>
 *
 * @author zhangwei 396033084@qq.com
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Inherited
public @interface NeVersion {

}
