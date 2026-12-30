package com.tmsps.ne4springboot.orm;

import java.lang.reflect.Field;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;

import org.springframework.jdbc.core.RowMapper;

import com.tmsps.ne4springboot.exception.NeMappingException;

/**
 * 通用实体行映射器：按结果集列标签与 {@code @Column(name)} 直接映射字段（忽略大小写与下划线/驼峰差异），
 * 复用 {@link OrmMappingSupport} 的类型转换与失败处理语义（严格模式抛 {@link NeMappingException}，
 * 宽松模式 WARN 跳过；异常与日志不含字段值）。
 * <p>
 * 字段-列键在构造时基于元数据预计算；同一实例在首次映射时解析结果集列标签到字段的索引并缓存，
 * 后续行复用列索引，不再重复扫描列标签与做字符串归一化。
 *
 * @param <T> 目标实体类型
 */
public class EntityRowMapper<T> implements RowMapper<T> {

	private final Class<T> type;
	private final List<Field> fields;
	private final String[] columnKeys;
	private final String[] fieldKeys;
	private volatile int[] columnIndexes;
	private volatile int cachedColumnCount = -1;

	public EntityRowMapper(Class<T> type) {
		this.type = Objects.requireNonNull(type, "type must not be null");
		this.fields = EntityMetadataCache.get(type).getFields();
		int fieldCount = fields.size();
		this.columnKeys = new String[fieldCount];
		this.fieldKeys = new String[fieldCount];
		for (int i = 0; i < fieldCount; i++) {
			Field field = fields.get(i);
			columnKeys[i] = OrmMappingSupport.normalizeColumnKey(EntityMetadataCache.columnName(field));
			fieldKeys[i] = OrmMappingSupport.normalizeColumnKey(field.getName());
		}
	}

	@Override
	public T mapRow(ResultSet rs, int rowNum) {
		T obj = ClassUtil.newInstance(type);
		int columnCount;
		try {
			ResultSetMetaData metaData = rs.getMetaData();
			columnCount = metaData.getColumnCount();
		} catch (SQLException e) {
			throw new NeMappingException("读取 ResultSet 失败", e);
		}

		int[] indexes = resolveColumnIndexes(rs, columnCount);
		for (int i = 0; i < fields.size(); i++) {
			int columnIndex = indexes[i];
			if (columnIndex <= 0) {
				continue;
			}
			Object value;
			try {
				value = rs.getObject(columnIndex);
			} catch (SQLException e) {
				throw new NeMappingException("读取 ResultSet 失败", e);
			}
			ClassUtil.trySetClassVal(fields.get(i), obj, value);
		}
		return obj;
	}

	private int[] resolveColumnIndexes(ResultSet rs, int columnCount) {
		int[] cached = this.columnIndexes;
		if (cached != null && cachedColumnCount == columnCount) {
			return cached;
		}
		String[] normalizedLabels;
		try {
			ResultSetMetaData metaData = rs.getMetaData();
			normalizedLabels = new String[columnCount];
			for (int i = 0; i < columnCount; i++) {
				normalizedLabels[i] = OrmMappingSupport.normalizeColumnKey(metaData.getColumnLabel(i + 1));
			}
		} catch (SQLException e) {
			throw new NeMappingException("读取 ResultSet 失败", e);
		}
		int[] indexes = new int[fields.size()];
		for (int i = 0; i < fields.size(); i++) {
			int columnIndex = findColumnIndex(normalizedLabels, columnKeys[i]);
			if (columnIndex < 0) {
				columnIndex = findColumnIndex(normalizedLabels, fieldKeys[i]);
			}
			indexes[i] = columnIndex;
		}
		this.cachedColumnCount = columnCount;
		this.columnIndexes = indexes;
		return indexes;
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
