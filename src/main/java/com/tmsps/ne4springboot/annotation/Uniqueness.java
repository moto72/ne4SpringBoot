package com.tmsps.ne4springboot.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 *	@ClassName: Uniqueness
 *	@Description: 
 *	@author: zhangwei(Mr.z).396033084@qq.com
 *	@date： 2024/04/11
 *	@Copyright: 行歌信息
 *	<p>实现语义：当 {@code ne4.orm.uniqueness-enabled=true} 时，{@code save}/{@code saveTemplate}/
 *	{@code update}/{@code updateTemplate} 在写入前按标注字段的非空值查重（更新时排除自身主键），
 *	已存在则抛 {@code NEServiceException}；开关默认 false，关闭时不产生额外 SQL 与查询。</p>
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Inherited
public @interface Uniqueness {

}
