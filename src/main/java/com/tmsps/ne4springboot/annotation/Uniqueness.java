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
 *	<p>当前状态：仅为元数据注解，框架尚未实现唯一性校验；使用本注解不会自动校验唯一性，
 *	需业务自行查询或依赖数据库唯一索引保证（计划在后续阶段落地）。</p>
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Inherited
public @interface Uniqueness {

}
