package com.tmsps.ne4springboot.orm.model;

import java.io.Serializable;
import java.lang.reflect.Field;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONWriter;
import com.alibaba.fastjson2.annotation.JSONField;
import com.tmsps.ne4springboot.annotation.NotMap;
import com.tmsps.ne4springboot.orm.ClassUtil;
import com.tmsps.ne4springboot.orm.OrmMappingSupport;

/**
 * 
 * @author zhangwei 396033084@qq.com
 *
 */
public class DataModel implements Serializable {
	
	@NotMap
	private static final long serialVersionUID = -2624604146613754567L;

	@JSONField(serialize = false)
	public Object getPK() {
		// 获取对象中ID属性字段
		Field idField = ClassUtil.getIdField(this.getClass());
		// 获取ID的值
		Object idVal = ClassUtil.getClassVal(idField, this);
		return idVal;
	}
	
	@JSONField(serialize = false)
	public String getTableName() {
		return ClassUtil.getTableName(getClass());
	}
	
	/**
	 * 	@Description: 根据字段名称获取字段的值.
	 * 	getDeclaredFiled 仅能获取类本身的属性成员(包括私有、共有、保护).
	 * 	getField 仅能获取类(及其父类) public属性成员.
	 *	@author: zhangwei(Administrator).396033084@qq.com
	 *	@date： 2022/08/22
	 */
	@JSONField(serialize = false)
	public Object getFieldValByName(String fieldName) {
		Field field = ClassUtil.getFieldByName(this.getClass(), fieldName);
		if (field == null) {
			OrmMappingSupport.handleFailure("读取字段", this.getClass().getName() + "." + fieldName,
					new IllegalArgumentException("字段不存在或不可访问"));
			return null;
		}
		return ClassUtil.getClassVal(field, this);
	}
	
	/**
	 * 	@Description: 给Model对象中的属性赋值
	 *	@author: zhangwei(Administrator).396033084@qq.com
	 *	@date： 2022/08/22
	 */
	@JSONField(serialize = false)
	public boolean setValtoField(String fieldName, Object fieldValue) {
		Field field = ClassUtil.getFieldByName(this.getClass(), fieldName);
		if (field == null) {
			OrmMappingSupport.handleFailure("写入字段", this.getClass().getName() + "." + fieldName,
					new IllegalArgumentException("字段不存在或不可访问"));
			return false;
		}
		ClassUtil.setClassVal(field, this, fieldValue);
		return true;
	}
	
	public String toJsonString() {
		return JSON.toJSONString(this);
	}

	public String toAllStringJson() {
		return JSON.toJSONString(this, JSONWriter.Feature.WriteNonStringValueAsString, JSONWriter.Feature.WriteNullListAsEmpty, JSONWriter.Feature.WriteMapNullValue);
	}
}
