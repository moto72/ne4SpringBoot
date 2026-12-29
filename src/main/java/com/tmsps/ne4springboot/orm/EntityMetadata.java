package com.tmsps.ne4springboot.orm;

import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;

import com.tmsps.ne4springboot.annotation.Column;
import com.tmsps.ne4springboot.annotation.NotMap;
import com.tmsps.ne4springboot.annotation.PK;
import com.tmsps.ne4springboot.annotation.Table;
import com.tmsps.ne4springboot.annotation.UpdateIgnore;

import cn.hutool.core.util.StrUtil;

/**
 * 实体映射元数据（不可变）：缓存表名、字段列表、主键字段、可插入/可更新字段与字段-列名映射等反射结果。
 * <p>
 * 元数据按「实体类 + 当前 {@code ne4.orm.inherited-fields} 开关状态」缓存，返回的集合均为不可变视图。
 */
public final class EntityMetadata {

	private final Class<?> entityClass;
	private final boolean inheritedFieldsEnabled;
	private final String tableName;
	private final List<Field> fields;
	private final List<String> propertyNames;
	private final List<String> propertyNamesWithoutPk;
	private final List<Field> insertableFields;
	private final List<String> insertablePropertyNames;
	private final List<String> updateablePropertyNames;
	private final Field primaryKeyField;

	private EntityMetadata(Class<?> entityClass, boolean inheritedFieldsEnabled, String tableName, List<Field> fields,
			List<String> propertyNames, List<String> propertyNamesWithoutPk, List<Field> insertableFields,
			List<String> insertablePropertyNames, List<String> updateablePropertyNames, Field primaryKeyField) {
		this.entityClass = entityClass;
		this.inheritedFieldsEnabled = inheritedFieldsEnabled;
		this.tableName = tableName;
		this.fields = fields;
		this.propertyNames = propertyNames;
		this.propertyNamesWithoutPk = propertyNamesWithoutPk;
		this.insertableFields = insertableFields;
		this.insertablePropertyNames = insertablePropertyNames;
		this.updateablePropertyNames = updateablePropertyNames;
		this.primaryKeyField = primaryKeyField;
	}

	static EntityMetadata build(Class<?> clazz, boolean inheritedFieldsEnabled) {
		List<Class<?>> hierarchy = new ArrayList<Class<?>>();
		hierarchy.add(clazz);
		if (inheritedFieldsEnabled) {
			for (Class<?> current = clazz.getSuperclass(); current != null && current != Object.class; current = current.getSuperclass()) {
				hierarchy.add(current);
			}
			Collections.reverse(hierarchy);
		}
		LinkedHashMap<String, Field> fieldsByName = new LinkedHashMap<String, Field>();
		for (Class<?> current : hierarchy) {
			for (Field field : current.getDeclaredFields()) {
				int modifiers = field.getModifiers();
				if (field.isSynthetic() || Modifier.isStatic(modifiers) || Modifier.isTransient(modifiers)) {
					continue;
				}
				if (field.isAnnotationPresent(NotMap.class)) {
					continue;
				}
				fieldsByName.put(field.getName(), field);
			}
		}
		List<Field> fields = List.copyOf(fieldsByName.values());
		String tableName = resolveTableName(clazz);

		List<String> propertyNames = new ArrayList<String>();
		List<String> propertyNamesWithoutPk = new ArrayList<String>();
		List<Field> insertableFields = new ArrayList<Field>();
		List<String> insertablePropertyNames = new ArrayList<String>();
		List<String> updateablePropertyNames = new ArrayList<String>();
		Field pkField = null;
		Field candidateIdField = null;
		String tableId = tableName + "_id";

		for (Field field : fields) {
			String column = resolveColumnName(field);
			// 与历史 ClassUtil.getPropertyName / getPropertyNameWithoutPk 语义一致
			if (!field.isAnnotationPresent(NotMap.class) && !field.isSynthetic()) {
				propertyNames.add(column);
				if (!field.isAnnotationPresent(PK.class)) {
					propertyNamesWithoutPk.add(column);
				}
			}
			// getInsertableFields：只受 @Column(insertable=false) 影响
			if (!(field.isAnnotationPresent(Column.class) && !field.getAnnotation(Column.class).insertable())) {
				insertableFields.add(field);
				insertablePropertyNames.add(column);
			}
			// getUpdateablePropertyNames：排除 @PK、@UpdateIgnore、@Column(updateable=false)
			boolean updateIgnored = field.isAnnotationPresent(PK.class) || field.isAnnotationPresent(UpdateIgnore.class)
					|| (field.isAnnotationPresent(Column.class) && !field.getAnnotation(Column.class).updateable());
			if (!updateIgnored) {
				updateablePropertyNames.add(column);
			}
			if (field.isAnnotationPresent(PK.class) && pkField == null) {
				pkField = field;
			}
			if (candidateIdField == null) {
				String fieldName = field.getName();
				if ("id".equalsIgnoreCase(fieldName) || tableId.equalsIgnoreCase(fieldName)
						|| "id".equalsIgnoreCase(column) || tableId.equalsIgnoreCase(column)) {
					candidateIdField = field;
				}
			}
		}
		Field primaryKeyField = pkField != null ? pkField : candidateIdField;
		return new EntityMetadata(clazz, inheritedFieldsEnabled, tableName, fields, List.copyOf(propertyNames),
				List.copyOf(propertyNamesWithoutPk), List.copyOf(insertableFields), List.copyOf(insertablePropertyNames),
				List.copyOf(updateablePropertyNames), primaryKeyField);
	}

	static String resolveColumnName(Field field) {
		Column column = field.getAnnotation(Column.class);
		return column != null && StrUtil.isNotBlank(column.name()) ? column.name() : field.getName();
	}

	private static String resolveTableName(Class<?> clazz) {
		if (!clazz.isAnnotationPresent(Table.class)) {
			return clazz.getSimpleName();
		}
		Table table = clazz.getAnnotation(Table.class);
		if (StrUtil.isNotBlank(table.value())) {
			return table.value();
		}
		if (StrUtil.isNotBlank(table.TableName())) {
			return table.TableName();
		}
		return clazz.getSimpleName();
	}

	public Class<?> getEntityClass() {
		return entityClass;
	}

	public boolean isInheritedFieldsEnabled() {
		return inheritedFieldsEnabled;
	}

	public String getTableName() {
		return tableName;
	}

	public List<Field> getFields() {
		return fields;
	}

	public List<String> getPropertyNames() {
		return propertyNames;
	}

	public List<String> getPropertyNamesWithoutPk() {
		return propertyNamesWithoutPk;
	}

	public List<Field> getInsertableFields() {
		return insertableFields;
	}

	public List<String> getInsertablePropertyNames() {
		return insertablePropertyNames;
	}

	public List<String> getUpdateablePropertyNames() {
		return updateablePropertyNames;
	}

	/**
	 * 返回已解析的主键字段：{@code @PK} 优先，其次 {@code id}/{@code <表名>_id} 候选；无法推断时返回 null。
	 */
	public Field getPrimaryKeyField() {
		return primaryKeyField;
	}

	/**
	 * 返回带指定注解的字段列表（按映射顺序）。
	 */
	public List<Field> getFieldsWithAnnotation(Class<? extends Annotation> annotationType) {
		List<Field> result = new ArrayList<Field>();
		for (Field field : fields) {
			if (field.isAnnotationPresent(annotationType)) {
				result.add(field);
			}
		}
		return List.copyOf(result);
	}

	/**
	 * 返回第一个带指定注解的字段；不存在时返回 null。
	 */
	public Field getFieldWithAnnotation(Class<? extends Annotation> annotationType) {
		for (Field field : fields) {
			if (field.isAnnotationPresent(annotationType)) {
				return field;
			}
		}
		return null;
	}
}
