package com.tmsps.ne4springboot.orm;

import java.lang.reflect.Field;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.tmsps.ne4springboot.exception.NeMappingException;
import com.tmsps.ne4springboot.orm.model.DataModel;

import cn.hutool.core.util.ObjectUtil;

/**
 * @author zhangwei 396033084@qq.com
 */
public class ORMUtil {

	public static List<String> getColumnLables(ResultSet rs) {
		try {
			ResultSetMetaData metaData = rs.getMetaData();
			int count = metaData.getColumnCount();
			List<String> columnLables = new ArrayList<String>();
			for (int i = 1; i <= count; i++) {
				columnLables.add(metaData.getColumnLabel(i));
			}
			return columnLables;
		} catch (SQLException e) {
			throw new NeMappingException("读取 ResultSet 元数据失败", e);
		}
	}

	public static <T extends DataModel> T fillMapToBean(final Class<?> clazz, Map<String, Object> map) {
		@SuppressWarnings("unchecked")
		T obj = (T) fillBean(clazz, map);
		return obj;
	}

	public static <T> T fillMapToAnyBean(final Class<T> clazz, Map<String, Object> map) {
		return fillBean(clazz, map);
	}

	/**
	 * 将列名/属性名 Map 映射到 Bean：支持 {@code @Column(name)}，匹配时忽略大小写与下划线/驼峰差异，
	 * 赋值前按字段类型转换。映射失败行为受 {@code ne4.orm.strict-mapping} 控制。
	 */
	private static <T> T fillBean(final Class<T> clazz, Map<String, Object> map) {
		if (ObjectUtil.isNull(map)) {
			return null;
		}
		T obj;
		try {
			java.lang.reflect.Constructor<T> constructor = clazz.getDeclaredConstructor();
			constructor.setAccessible(true);
			obj = constructor.newInstance();
		} catch (Exception e) {
			throw new NeMappingException("无法实例化映射实体: " + clazz.getName(), e);
		}
		Map<String, Object> lookup = OrmMappingSupport.normalizeLookup(map);
		for (Field field : ClassUtil.getClassFields(clazz)) {
			String columnKey = OrmMappingSupport.normalizeColumnKey(ClassUtil.getColumnName(field));
			String fieldKey = OrmMappingSupport.normalizeColumnKey(field.getName());
			Object value;
			if (lookup.containsKey(columnKey)) {
				value = lookup.get(columnKey);
			} else if (lookup.containsKey(fieldKey)) {
				value = lookup.get(fieldKey);
			} else {
				continue;
			}
			ClassUtil.trySetClassVal(field, obj, value);
		}
		return obj;
	}

	public static String replaceFormatSqlOrderBy(String sql) {
		sql = sql.replaceAll("(\\s)+", " ");
		int index = sql.toLowerCase().lastIndexOf("order by");
		if (index > sql.toLowerCase().lastIndexOf(")")) {
			String sql1 = sql.substring(0, index);
			String sql2 = sql.substring(index);
			sql2 = sql2.replaceAll("[oO][rR][dD][eE][rR] [bB][yY] [\u4e00-\u9fa5a-zA-Z0-9_.]+((\\s)+(([dD][eE][sS][cC])|([aA][sS][cC])))?(( )*,( )*[\u4e00-\u9fa5a-zA-Z0-9_.]+(( )+(([dD][eE][sS][cC])|([aA][sS][cC])))?)*", "");
			return sql1 + sql2;
		}
		return sql;
	}

	/**
	 * Author: zhangwei 396033084@qq.com
	 */
	public static Map<String, Object> convertResultSetToMap(ResultSet rs) {
		Map<String, Object> map = new HashMap<String, Object>();
		try {
			ResultSetMetaData rm = rs.getMetaData();
			int columnCount = rm.getColumnCount();
			for (int i = 1; i <= columnCount; i++) {
				map.put(rm.getColumnLabel(i), rs.getObject(i));
			}
		} catch (SQLException e) {
			throw new NeMappingException("读取 ResultSet 失败", e);
		}
		return map;
	}

	public static <T> T fillResultSetToBean(final ResultSet rs, final Class<T> clazz) {
		if (ObjectUtil.isNotNull(rs)) {
			return fillMapToAnyBean(clazz, convertResultSetToMap(rs));
		}
		return null;
	}

	public static <T> List<T> fillMapToList(final List<Map<String, Object>> list, final Class<T> clazz) {
		if (ObjectUtil.isNull(list)) {
			return null;
		}else{
			List<T> targetList = new ArrayList<T>();
			for (Map<String, Object> map : list) {
				targetList.add(fillMapToAnyBean(clazz, map));
			}
			return targetList;
		}
	}

}
