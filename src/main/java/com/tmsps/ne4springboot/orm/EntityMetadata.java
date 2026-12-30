package com.tmsps.ne4springboot.orm;

import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;

import com.tmsps.ne4springboot.annotation.Column;
import com.tmsps.ne4springboot.annotation.NeStatus;
import com.tmsps.ne4springboot.annotation.NeVersion;
import com.tmsps.ne4springboot.annotation.NotMap;
import com.tmsps.ne4springboot.annotation.PK;
import com.tmsps.ne4springboot.annotation.Table;
import com.tmsps.ne4springboot.annotation.UpdateIgnore;

import cn.hutool.core.util.StrUtil;

/**
 * 实体映射元数据（不可变）：缓存表名、字段列表、主键字段、可插入/可更新字段、字段-列名映射
 * 以及按类固定的预生成 SQL（插入、更新、乐观锁更新、查询、删除、逻辑删除、NamedParameter 等）。
 * <p>
 * 元数据按「实体类 + 当前 {@code ne4.orm.inherited-fields} 开关状态」缓存，返回的集合均为不可变视图。
 * 继承链上子类同名（遮蔽）字段沿用既有映射结果（子类字段覆盖父类字段并保留父类声明位置），
 * 同时通过 {@link #getShadowedFields()} 暴露遮蔽信息，便于排查。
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
	private final List<ShadowedField> shadowedFields;
	private final SqlBundle sql;

	private EntityMetadata(Class<?> entityClass, boolean inheritedFieldsEnabled, String tableName, List<Field> fields,
			List<String> propertyNames, List<String> propertyNamesWithoutPk, List<Field> insertableFields,
			List<String> insertablePropertyNames, List<String> updateablePropertyNames, Field primaryKeyField,
			List<ShadowedField> shadowedFields, SqlBundle sql) {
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
		this.shadowedFields = shadowedFields;
		this.sql = sql;
	}

	/**
	 * 继承链遮蔽字段记录：子类字段与父类同名字段同时存在时，映射沿用子类字段并保留父类字段声明位置。
	 *
	 * @param fieldName 字段名
	 * @param parentField 被遮蔽的父类字段
	 * @param childField 遮蔽父类字段的子类字段
	 */
	public record ShadowedField(String fieldName, Field parentField, Field childField) {
	}

	private record SqlBundle(String insertSql, String updateSql, String optimisticUpdateSql, String selectSql,
			String selectSqlWithStatus, String selectSqlWithLogical, String selectSqlWithStatusAndLogical,
			String explicitSelectSql, String explicitSelectSqlWithStatus, String explicitSelectSqlWithLogical,
			String explicitSelectSqlWithStatusAndLogical, String deleteSql, String logicalDeleteSql,
			String namedInsertSql, String namedUpdateSql) {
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
		List<ShadowedField> shadowedFields = new ArrayList<ShadowedField>();
		for (Class<?> current : hierarchy) {
			for (Field field : EntityMetadataCache.declaredFields(current)) {
				int modifiers = field.getModifiers();
				if (field.isSynthetic() || Modifier.isStatic(modifiers) || Modifier.isTransient(modifiers)) {
					continue;
				}
				if (field.isAnnotationPresent(NotMap.class)) {
					continue;
				}
				Field previous = fieldsByName.put(field.getName(), field);
				if (previous != null && !previous.equals(field)) {
					shadowedFields.add(new ShadowedField(field.getName(), previous, field));
				}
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
			if (!isUpdateIgnored(field)) {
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
		SqlBundle sql = buildSqlBundle(tableName, fields, insertableFields, insertablePropertyNames, primaryKeyField);
		return new EntityMetadata(clazz, inheritedFieldsEnabled, tableName, fields, List.copyOf(propertyNames),
				List.copyOf(propertyNamesWithoutPk), List.copyOf(insertableFields), List.copyOf(insertablePropertyNames),
				List.copyOf(updateablePropertyNames), primaryKeyField, List.copyOf(shadowedFields), sql);
	}

	private static boolean isUpdateIgnored(Field field) {
		return field.isAnnotationPresent(PK.class) || field.isAnnotationPresent(UpdateIgnore.class)
				|| (field.isAnnotationPresent(Column.class) && !field.getAnnotation(Column.class).updateable());
	}

	private static SqlBundle buildSqlBundle(String tableName, List<Field> fields, List<Field> insertableFields,
			List<String> insertablePropertyNames, Field primaryKeyField) {
		String insertSql = insertablePropertyNames.isEmpty() ? null : buildInsertSql(tableName, insertablePropertyNames);

		Field versionField = null;
		Field statusField = null;
		for (Field field : fields) {
			if (versionField == null && field.isAnnotationPresent(NeVersion.class)) {
				versionField = field;
			}
			if (statusField == null && field.isAnnotationPresent(NeStatus.class)) {
				statusField = field;
			}
		}

		List<String> updateColumns = new ArrayList<String>();
		List<String> optimisticColumns = new ArrayList<String>();
		for (Field field : fields) {
			if (isUpdateIgnored(field)) {
				continue;
			}
			String column = resolveColumnName(field);
			updateColumns.add(column);
			if (!field.equals(versionField)) {
				optimisticColumns.add(column);
			}
		}

		String updateSql = buildUpdateSql(tableName, updateColumns, primaryKeyField, null);
		String optimisticUpdateSql = versionField == null ? updateSql
				: buildUpdateSql(tableName, optimisticColumns, primaryKeyField, versionField);

		String selectSql = null;
		String selectSqlWithStatus = null;
		String selectSqlWithLogical = null;
		String selectSqlWithStatusAndLogical = null;
		String explicitSelectSql = null;
		String explicitSelectSqlWithStatus = null;
		String explicitSelectSqlWithLogical = null;
		String explicitSelectSqlWithStatusAndLogical = null;
		String deleteSql = null;
		String logicalDeleteSql = null;
		String namedUpdateSql = null;
		if (primaryKeyField != null) {
			String pkColumn = resolveColumnName(primaryKeyField);
			String base = "select * from  " + tableName + " where " + pkColumn + " = ?";
			selectSql = base;
			selectSqlWithStatus = base + " and status = 0";
			StringBuilder explicitColumns = new StringBuilder();
			for (Field field : fields) {
				if (explicitColumns.length() > 0) {
					explicitColumns.append(',');
				}
				explicitColumns.append(resolveColumnName(field));
			}
			String explicitBase = "select " + (explicitColumns.length() == 0 ? "*" : explicitColumns)
					+ " from  " + tableName + " where " + pkColumn + " = ?";
			explicitSelectSql = explicitBase;
			explicitSelectSqlWithStatus = explicitBase + " and status = 0";
			if (statusField != null) {
				String statusColumn = resolveColumnName(statusField);
				selectSqlWithLogical = base + " and `" + statusColumn + "` <> -100";
				selectSqlWithStatusAndLogical = selectSqlWithStatus + " and `" + statusColumn + "` <> -100";
				explicitSelectSqlWithLogical = explicitBase + " and `" + statusColumn + "` <> -100";
				explicitSelectSqlWithStatusAndLogical = explicitSelectSqlWithStatus + " and `" + statusColumn + "` <> -100";
				logicalDeleteSql = "update " + tableName + " set `" + statusColumn + "` = -100 where "
						+ pkColumn + " = ?";
			}
			deleteSql = "delete from " + tableName + " where " + pkColumn + " = ?";
			namedUpdateSql = buildNamedUpdateSql(tableName, fields, primaryKeyField);
		}
		String namedInsertSql = buildNamedInsertSql(tableName, insertableFields);
		return new SqlBundle(insertSql, updateSql, optimisticUpdateSql, selectSql, selectSqlWithStatus,
				selectSqlWithLogical, selectSqlWithStatusAndLogical, explicitSelectSql, explicitSelectSqlWithStatus,
				explicitSelectSqlWithLogical, explicitSelectSqlWithStatusAndLogical, deleteSql, logicalDeleteSql,
				namedInsertSql, namedUpdateSql);
	}

	private static String buildInsertSql(String tableName, List<String> names) {
		StringBuilder sb = new StringBuilder("insert into").append(StrUtil.SPACE);
		sb.append(tableName).append("(");
		for (int i = 0; i < names.size() - 1; i++) {
			sb.append('`').append(names.get(i)).append("`,");
		}
		sb.append('`').append(names.get(names.size() - 1)).append('`');
		sb.append(") values (");
		for (int i = 0; i < names.size() - 1; i++) {
			sb.append("?, ");
		}
		sb.append("?)");
		return sb.toString();
	}

	private static String buildUpdateSql(String tableName, List<String> columns, Field primaryKeyField,
			Field versionField) {
		if ((columns.isEmpty() && versionField == null) || primaryKeyField == null) {
			return null;
		}
		StringBuilder sb = new StringBuilder("update").append(StrUtil.SPACE);
		sb.append(tableName).append(StrUtil.SPACE).append("set").append(StrUtil.SPACE);
		for (String column : columns) {
			sb.append('`').append(column).append("`= ?,");
		}
		if (versionField != null) {
			String versionColumn = resolveColumnName(versionField);
			sb.append('`').append(versionColumn).append("`= `").append(versionColumn).append("` + 1,");
		}
		sb.deleteCharAt(sb.length() - 1);
		sb.append(StrUtil.SPACE).append("where").append(StrUtil.SPACE);
		sb.append(resolveColumnName(primaryKeyField)).append(StrUtil.SPACE).append("= ?");
		if (versionField != null) {
			sb.append(" and `").append(resolveColumnName(versionField)).append("` = ?");
		}
		return sb.toString();
	}

	private static String buildNamedInsertSql(String tableName, List<Field> insertableFields) {
		if (insertableFields.isEmpty()) {
			return null;
		}
		StringBuilder columns = new StringBuilder();
		StringBuilder values = new StringBuilder();
		for (Field field : insertableFields) {
			columns.append(resolveColumnName(field)).append(',');
			values.append(':').append(field.getName()).append(',');
		}
		columns.deleteCharAt(columns.length() - 1);
		values.deleteCharAt(values.length() - 1);
		return "insert into " + tableName + "(" + columns + ") values(" + values + ")";
	}

	private static String buildNamedUpdateSql(String tableName, List<Field> fields, Field primaryKeyField) {
		StringBuilder assignments = new StringBuilder();
		for (Field field : fields) {
			if (isUpdateIgnored(field)) {
				continue;
			}
			assignments.append(resolveColumnName(field)).append("=:").append(field.getName()).append(',');
		}
		if (assignments.isEmpty()) {
			return null;
		}
		assignments.deleteCharAt(assignments.length() - 1);
		return "update " + tableName + " set " + assignments + " where " + resolveColumnName(primaryKeyField)
				+ "=:" + primaryKeyField.getName();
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
	 * 返回继承链上的遮蔽字段记录（子类字段遮蔽父类同名字段）；无遮蔽时返回空列表。
	 */
	public List<ShadowedField> getShadowedFields() {
		return shadowedFields;
	}

	/**
	 * 预生成的 INSERT SQL；没有可插入字段时返回 null。
	 */
	public String getInsertSql() {
		return sql.insertSql();
	}

	/**
	 * 预生成的普通全量 UPDATE SQL（未启用或未包含乐观锁版本字段）；没有可更新字段或主键时返回 null。
	 */
	public String getUpdateSql() {
		return sql.updateSql();
	}

	/**
	 * 预生成的乐观锁全量 UPDATE SQL；实体无 {@code @NeVersion} 字段时等同于普通 UPDATE SQL。
	 */
	public String getOptimisticUpdateSql() {
		return sql.optimisticUpdateSql();
	}

	/**
	 * 预生成的按主键查询 SQL（{@code status} 为历史状态过滤参数，{@code withLogicalFilter} 表示附加逻辑删除过滤）。
	 */
	public String getSelectSql(boolean status, boolean withLogicalFilter) {
		if (withLogicalFilter && sql.selectSqlWithLogical() != null) {
			return status ? sql.selectSqlWithStatusAndLogical() : sql.selectSqlWithLogical();
		}
		return status ? sql.selectSqlWithStatus() : sql.selectSql();
	}

	/**
	 * 预生成的显式列按主键查询 SQL（列取实体映射列，避免 select *）；无主键时返回 null。
	 */
	public String getExplicitSelectSql(boolean status, boolean withLogicalFilter) {
		if (withLogicalFilter && sql.explicitSelectSqlWithLogical() != null) {
			return status ? sql.explicitSelectSqlWithStatusAndLogical() : sql.explicitSelectSqlWithLogical();
		}
		return status ? sql.explicitSelectSqlWithStatus() : sql.explicitSelectSql();
	}

	/**
	 * 预生成的物理删除 SQL。
	 */
	public String getDeleteSql() {
		return sql.deleteSql();
	}

	/**
	 * 预生成的逻辑删除 SQL（{@code update ... set <状态列> = -100 ...}）；实体无 {@code @NeStatus} 或主键时返回 null。
	 */
	public String getLogicalDeleteSql() {
		return sql.logicalDeleteSql();
	}

	/**
	 * 预生成的 NamedParameter INSERT SQL；没有可插入字段时返回 null。
	 */
	public String getNamedInsertSql() {
		return sql.namedInsertSql();
	}

	/**
	 * 预生成的 NamedParameter UPDATE SQL；没有可更新字段或主键时返回 null。
	 */
	public String getNamedUpdateSql() {
		return sql.namedUpdateSql();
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
