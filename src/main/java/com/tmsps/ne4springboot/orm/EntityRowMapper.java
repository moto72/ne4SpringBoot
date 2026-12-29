package com.tmsps.ne4springboot.orm;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.Objects;

import org.springframework.jdbc.core.RowMapper;

import com.tmsps.ne4springboot.exception.NeMappingException;

/**
 * 通用实体行映射器：按结果集列标签与 {@code @Column(name)} 直接映射字段（忽略大小写与下划线/驼峰差异），
 * 复用 {@link OrmMappingSupport} 的类型转换与失败处理语义（严格模式抛 {@link NeMappingException}，
 * 宽松模式 WARN 跳过；异常与日志不含字段值）。
 *
 * @param <T> 目标实体类型
 */
public class EntityRowMapper<T> implements RowMapper<T> {

	private final Class<T> type;

	public EntityRowMapper(Class<T> type) {
		this.type = Objects.requireNonNull(type, "type must not be null");
	}

	@Override
	public T mapRow(ResultSet rs, int rowNum) {
		T obj;
		try {
			Constructor<T> constructor = type.getDeclaredConstructor();
			constructor.setAccessible(true);
			obj = constructor.newInstance();
		} catch (Exception e) {
			throw new NeMappingException("无法实例化映射实体: " + type.getName(), e);
		}

		ResultSetMetaData metaData;
		int columnCount;
		String[] normalizedLabels;
		try {
			metaData = rs.getMetaData();
			columnCount = metaData.getColumnCount();
			normalizedLabels = new String[columnCount];
			for (int i = 0; i < columnCount; i++) {
				normalizedLabels[i] = OrmMappingSupport.normalizeColumnKey(metaData.getColumnLabel(i + 1));
			}
		} catch (SQLException e) {
			throw new NeMappingException("读取 ResultSet 失败", e);
		}

		for (Field field : EntityMetadataCache.get(type).getFields()) {
			String columnKey = OrmMappingSupport.normalizeColumnKey(EntityMetadataCache.columnName(field));
			String fieldKey = OrmMappingSupport.normalizeColumnKey(field.getName());
			int columnIndex = findColumnIndex(normalizedLabels, columnKey);
			if (columnIndex < 0) {
				columnIndex = findColumnIndex(normalizedLabels, fieldKey);
			}
			if (columnIndex < 0) {
				continue;
			}
			Object value;
			try {
				value = rs.getObject(columnIndex);
			} catch (SQLException e) {
				throw new NeMappingException("读取 ResultSet 失败", e);
			}
			ClassUtil.trySetClassVal(field, obj, value);
		}
		return obj;
	}

	private static int findColumnIndex(String[] normalizedLabels, String key) {
		for (int i = 0; i < normalizedLabels.length; i++) {
			if (key.equals(normalizedLabels[i])) {
				return i + 1;
			}
		}
		return -1;
	}
}
