package com.tmsps.ne4springboot.orm;

import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.tmsps.ne4springboot.annotation.Column;
import com.tmsps.ne4springboot.annotation.NeStatus;
import com.tmsps.ne4springboot.annotation.NeVersion;
import com.tmsps.ne4springboot.annotation.PK;
import com.tmsps.ne4springboot.annotation.UpdateIgnore;
import com.tmsps.ne4springboot.orm.model.DataModel;

import cn.hutool.core.lang.Console;
import cn.hutool.core.util.StrUtil;

/**
 * @author zhangwei 396033084@qq.com
 */
public class MySQLUtil {

	public static String getInsSQL(final Class<? extends DataModel> clazz) {
		EntityMetadata metadata = EntityMetadataCache.get(clazz);
		String sql = metadata.getInsertSql();
		if (sql == null) {
			throw new IllegalArgumentException("没有可插入字段: " + metadata.getTableName());
		}
		return sql;
	}
	
	public static String getTemplateInsSQL(final String tableName,final List<Object> propertys) {
		if (propertys == null || propertys.isEmpty()) {
			throw new IllegalArgumentException("插入字段列表不能为空: " + tableName);
		}
		StringBuilder sb = new StringBuilder("insert into ").append(tableName).append("(");
		
		// 需要映射的属性名
		propertys.forEach(name -> {
			sb.append("`").append(name).append("`,");
		});
		sb.deleteCharAt(sb.length() - 1);
		sb.append(") values (");
		for (int i = 0; i < propertys.size() - 1; i++) {
			sb.append("?").append(",");
		}
		sb.append("?)");

		return sb.toString();
	}

	public static String getUpdateSQL(final Class<? extends DataModel> clazz) {
		EntityMetadata metadata = EntityMetadataCache.get(clazz);
		Field versionField = optimisticVersionField(clazz);
		if (metadata.getPrimaryKeyField() == null) {
			// 无主键候选时沿用旧路径（严格模式抛 NeMappingException，宽松模式回退首个字段）
			return buildUpdateSqlLegacy(clazz, versionField);
		}
		String sql = versionField != null ? metadata.getOptimisticUpdateSql() : metadata.getUpdateSql();
		if (sql == null) {
			throw new IllegalArgumentException("没有可更新字段（仅主键或字段均不可更新）: " + metadata.getTableName());
		}
		return sql;
	}

	private static String buildUpdateSqlLegacy(Class<? extends DataModel> clazz, Field versionField) {
		List<String> columns = new ArrayList<String>();
		for (Field field : ClassUtil.getClassFields(clazz)) {
			if (field.isAnnotationPresent((Class<? extends Annotation>) PK.class)
					|| field.isAnnotationPresent(UpdateIgnore.class)) {
				continue;
			}
			if (field.isAnnotationPresent(Column.class) && !field.getAnnotation(Column.class).updateable()) {
				continue;
			}
			if (versionField != null && field.equals(versionField)) {
				continue;
			}
			columns.add(ClassUtil.getColumnName(field));
		}
		if (columns.isEmpty() && versionField == null) {
			throw new IllegalArgumentException("没有可更新字段（仅主键或字段均不可更新）: " + ClassUtil.getTableName(clazz));
		}
		StringBuilder sb = new StringBuilder("update").append(StrUtil.SPACE);
		sb.append(ClassUtil.getTableName(clazz)).append(StrUtil.SPACE).append("set").append(StrUtil.SPACE);
		for (String column : columns) {
			sb.append('`').append(column).append("`= ?,");
		}
		if (versionField != null) {
			String versionColumn = ClassUtil.getColumnName(versionField);
			sb.append('`').append(versionColumn).append("`= `").append(versionColumn).append("` + 1,");
		}
		sb.deleteCharAt(sb.length() - 1);
		sb.append(StrUtil.SPACE).append("where").append(StrUtil.SPACE);
		sb.append(ClassUtil.getColumnName(ClassUtil.getIdField(clazz))).append(StrUtil.SPACE).append("= ?");
		if (versionField != null) {
			sb.append(" and `").append(ClassUtil.getColumnName(versionField)).append("` = ?");
		}
		return sb.toString();
	}

	/**
	 * 返回乐观锁版本字段：仅当 {@code ne4.orm.optimistic-lock-enabled=true} 且实体包含 {@code @NeVersion} 字段时返回。
	 */
	public static Field optimisticVersionField(Class<?> clazz) {
		if (!OrmMappingSupport.isOptimisticLockEnabled()) {
			return null;
		}
		return EntityMetadataCache.get(clazz).getFieldWithAnnotation(NeVersion.class);
	}

	/**
	 * 返回逻辑删除状态字段：仅当 {@code ne4.orm.logical-delete-enabled=true} 且实体包含 {@code @NeStatus} 字段时返回。
	 */
	public static Field logicalDeleteField(Class<?> clazz) {
		if (!OrmMappingSupport.isLogicalDeleteEnabled()) {
			return null;
		}
		return EntityMetadataCache.get(clazz).getFieldWithAnnotation(NeStatus.class);
	}

	/**
	 * 在查询 SQL 的顶层 WHERE 条件上追加逻辑删除过滤（{@code <状态列> <> -100}）。
	 * <p>
	 * 仅在 {@code ne4.orm.logical-delete-enabled=true} 且实体存在 {@code @NeStatus} 字段时改写；
	 * 开关关闭、实体无状态字段或 {@code sql}/{@code clazz} 为空时原样返回（保证关闭时 SQL 逐字节不变）。
	 * 过滤条件插入在顶层 {@code GROUP BY}/{@code HAVING}/{@code ORDER BY}/{@code LIMIT}/
	 * {@code FOR UPDATE}/{@code UNION}/语句结束分号之前；若顶层不存在 WHERE 则新增 WHERE。
	 *
	 * @param sql 原始查询 SQL
	 * @param clazz 实体类型（用于定位 {@code @NeStatus} 字段），可为 null
	 * @return 改写后的 SQL 或原始 SQL
	 */
	public static String appendLogicalDeleteFilter(String sql, Class<?> clazz) {
		if (sql == null || clazz == null) {
			return sql;
		}
		Field statusField = logicalDeleteField(clazz);
		if (statusField == null) {
			return sql;
		}
		String condition = "`" + ClassUtil.getColumnName(statusField) + "` <> -100";
		return appendTopLevelCondition(sql, condition);
	}

	/**
	 * 在 SQL 顶层 WHERE 条件上追加一个条件（若顶层不存在 WHERE 则新增 WHERE），
	 * 插入位置保持在顶层 {@code GROUP BY}/{@code HAVING}/{@code ORDER BY}/{@code LIMIT}/
	 * {@code FOR UPDATE}/{@code UNION}/语句结束分号之前。
	 *
	 * @param sql 原始 SQL
	 * @param condition 追加条件（不含前导 AND/WHERE）
	 * @return 改写后的 SQL
	 */
	public static String appendTopLevelCondition(String sql, String condition) {
		if (sql == null || condition == null || condition.isBlank()) {
			return sql;
		}
		int cut = findLogicalDeleteInsertIndex(sql);
		String head = sql.substring(0, cut);
		String tail = sql.substring(cut);
		boolean hasWhere = containsTopLevelWord(head, "where");
		StringBuilder sb = new StringBuilder(head.stripTrailing());
		sb.append(hasWhere ? " and " : " where ").append(condition);
		if (!tail.isEmpty()) {
			if (tail.charAt(0) == ';') {
				sb.append(tail);
			} else {
				sb.append(' ').append(tail.stripLeading());
			}
		}
		return sb.toString();
	}

	private static int findLogicalDeleteInsertIndex(String sql) {
		int depth = 0;
		int length = sql.length();
		for (int i = 0; i < length; i++) {
			char c = sql.charAt(i);
			char next = i + 1 < length ? sql.charAt(i + 1) : '\0';
			if (c == '\'' || c == '"' || c == '`') {
				i = skipQuoted(sql, i, c);
			} else if (c == '-' && next == '-') {
				int newline = sql.indexOf('\n', i + 2);
				i = newline < 0 ? length : newline;
			} else if (c == '#') {
				int newline = sql.indexOf('\n', i + 1);
				i = newline < 0 ? length : newline;
			} else if (c == '/' && next == '*') {
				int end = sql.indexOf("*/", i + 2);
				i = end < 0 ? length : end + 1;
			} else if (c == '(') {
				depth++;
			} else if (c == ')') {
				depth = Math.max(0, depth - 1);
			} else if (depth == 0) {
				if (c == ';') {
					return i;
				}
				if (i == 0 || !isIdentifierChar(sql.charAt(i - 1))) {
					if (matchesPhrase(sql, i, "group by") || matchesPhrase(sql, i, "order by")
							|| matchesPhrase(sql, i, "for update") || matchesWord(sql, i, "having")
							|| matchesWord(sql, i, "limit") || matchesWord(sql, i, "union")) {
						return i;
					}
				}
			}
		}
		return length;
	}

	private static boolean containsTopLevelWord(String sql, String word) {
		int depth = 0;
		int length = sql.length();
		for (int i = 0; i < length; i++) {
			char c = sql.charAt(i);
			char next = i + 1 < length ? sql.charAt(i + 1) : '\0';
			if (c == '\'' || c == '"' || c == '`') {
				i = skipQuoted(sql, i, c);
			} else if (c == '-' && next == '-') {
				int newline = sql.indexOf('\n', i + 2);
				i = newline < 0 ? length : newline;
			} else if (c == '#') {
				int newline = sql.indexOf('\n', i + 1);
				i = newline < 0 ? length : newline;
			} else if (c == '/' && next == '*') {
				int end = sql.indexOf("*/", i + 2);
				i = end < 0 ? length : end + 1;
			} else if (c == '(') {
				depth++;
			} else if (c == ')') {
				depth = Math.max(0, depth - 1);
			} else if (depth == 0 && matchesWord(sql, i, word)) {
				return true;
			}
		}
		return false;
	}

	private static boolean matchesWord(String sql, int index, String word) {
		int len = word.length();
		if (index + len > sql.length() || !sql.regionMatches(true, index, word, 0, len)) {
			return false;
		}
		boolean leftOk = index == 0 || !isIdentifierChar(sql.charAt(index - 1));
		boolean rightOk = index + len == sql.length() || !isIdentifierChar(sql.charAt(index + len));
		return leftOk && rightOk;
	}

	private static boolean matchesPhrase(String sql, int index, String phrase) {
		String[] parts = phrase.split(" ");
		int pos = index;
		for (int p = 0; p < parts.length; p++) {
			String part = parts[p];
			if (p > 0) {
				int spaces = 0;
				while (pos < sql.length() && Character.isWhitespace(sql.charAt(pos))) {
					pos++;
					spaces++;
				}
				if (spaces == 0) {
					return false;
				}
			}
			if (pos + part.length() > sql.length()
					|| !sql.regionMatches(true, pos, part, 0, part.length())) {
				return false;
			}
			if (p == 0 && index > 0 && isIdentifierChar(sql.charAt(index - 1))) {
				return false;
			}
			pos += part.length();
			if (p < parts.length - 1 && pos < sql.length() && isIdentifierChar(sql.charAt(pos))) {
				return false;
			}
		}
		return pos == sql.length() || !isIdentifierChar(sql.charAt(pos));
	}

	/**
	 * 生成变动的update SQL 语句，方便处理变动的字段，不变动的字段不处理，节省工作量
	 * Author: zhangwei 2015年10月12日 下午7:24:09
	 */
	public static String getChangeUpdateSQL(final DataModel obj) {
		StringBuilder sb = new StringBuilder("update ");
		Field idField = ClassUtil.getIdField(obj.getClass());
		Field versionField = optimisticVersionField(obj.getClass());
		// 获取表名称
		sb.append(ClassUtil.getTableName(obj.getClass())).append(" set ");
		Map<Object, Object> beanKeyVals = ClassUtil.getClassKeyValNotNullWithoutPkAndUpdateable(obj);
		if (beanKeyVals.isEmpty()) {
			throw new IllegalArgumentException("没有可更新的非空字段");
		}
		int appended = 0;
		for (Field field : ClassUtil.getClassFields(obj.getClass())) {
			if (!beanKeyVals.containsKey(field.getName())) {
				continue;
			}
			if (versionField != null && field.equals(versionField)) {
				continue;
			}
			sb.append('`').append(ClassUtil.getColumnName(field)).append("`= ?,");
			appended++;
		}
		if (appended == 0) {
			throw new IllegalArgumentException("没有可更新的非空字段");
		}
		if (versionField != null) {
			String versionColumn = ClassUtil.getColumnName(versionField);
			sb.append('`').append(versionColumn).append("`= `").append(versionColumn).append("` + 1,");
		}
		// 去掉 最后的逗号
		sb.deleteCharAt(sb.length() - 1);
		sb.append(" where ");
		sb.append(ClassUtil.getColumnName(idField)).append(" = ?");
		if (versionField != null) {
			sb.append(" and `").append(ClassUtil.getColumnName(versionField)).append("` = ?");
		}
		return sb.toString();
	}

	public static String getDelRealSQL(final Class<? extends DataModel> clazz) {
		EntityMetadata metadata = EntityMetadataCache.get(clazz);
		Field statusField = logicalDeleteField(clazz);
		if (metadata.getPrimaryKeyField() == null) {
			return buildDelRealSqlLegacy(clazz, statusField);
		}
		if (statusField != null) {
			// 逻辑删除：把删除转为状态更新（status = -100）
			return metadata.getLogicalDeleteSql();
		}
		return metadata.getDeleteSql();
	}

	private static String buildDelRealSqlLegacy(Class<? extends DataModel> clazz, Field statusField) {
		if (statusField != null) {
			StringBuilder logical = new StringBuilder("update ").append(ClassUtil.getTableName(clazz)).append(" set `")
					.append(ClassUtil.getColumnName(statusField)).append("` = -100 where ")
					.append(ClassUtil.getColumnName(ClassUtil.getIdField(clazz))).append(" = ?");
			return logical.toString();
		}
		StringBuilder sb = new StringBuilder("delete from").append(StrUtil.SPACE);
		sb.append(ClassUtil.getTableName(clazz)).append(" where ");
		Field id = ClassUtil.getIdField(clazz);
		sb.append(ClassUtil.getColumnName(id)).append(" = ?");
		return sb.toString();
	}

	public static String getDelRealSQL(final String tableName, final String pkColumn) {
		StringBuilder sb = new StringBuilder("delete from ");
		// 获取表名称
		sb.append(tableName).append(" where ");
		sb.append(pkColumn).append(" = ?");
		return sb.toString();
	}

	/**
	 * 生成按主键查询的显式列 SQL（列来自实体映射元数据，不再使用 {@code select *}），
	 * 逻辑删除开关开启且存在 {@code @NeStatus} 字段时附加过滤；语义与 {@link #getSelectSQL(Class, boolean)} 一致。
	 */
	public static String getSelectExplicitSQL(final Class<? extends DataModel> clazz, boolean status) {
		EntityMetadata metadata = EntityMetadataCache.get(clazz);
		if (metadata.getPrimaryKeyField() == null) {
			return getSelectSQL(clazz, status);
		}
		Field statusField = logicalDeleteField(clazz);
		return metadata.getExplicitSelectSql(status, statusField != null);
	}

	public static String getSelectSQL(final Class<? extends DataModel> clazz, boolean status) {
		EntityMetadata metadata = EntityMetadataCache.get(clazz);
		Field statusField = logicalDeleteField(clazz);
		if (metadata.getPrimaryKeyField() == null) {
			StringBuilder sb = new StringBuilder("select * from  ");
			sb.append(ClassUtil.getTableName(clazz)).append(" where ");
			Field id = ClassUtil.getIdField(clazz);
			sb.append(ClassUtil.getColumnName(id)).append(" = ?");
			if (status) {
				sb.append(" and status = 0");
			}
			if (statusField != null) {
				sb.append(" and `").append(ClassUtil.getColumnName(statusField)).append("` <> -100");
			}
			return sb.toString();
		}
		return metadata.getSelectSql(status, statusField != null);
	}

	public static String getSelectByIdSQL(String tableName, String pkName) {
		if (StrUtil.isBlank(pkName)) {// 主键为空则使用约定主键 _id
			return getSelectByIdSQL(tableName);
		} else if (StrUtil.isNotBlank(tableName)) {
			StringBuilder sb = new StringBuilder("select * from ").append(tableName).append(" t");
			sb.append(" where t.").append(pkName).append(" = ?");
			return sb.toString();
		} else {
			Console.error("TableName and PkName can not be null !!!");
		}
		return null;
	}

	public static String getSelectByIdSQL(String tableName) {
		if (StrUtil.isNotBlank(tableName)) {
			StringBuilder sb = new StringBuilder("select * from ").append(tableName).append(" t");
			sb.append(" where t._id = ?");
			return sb.toString();
		} else {
			Console.error("TableName can not be null !!!");
		}
		return null;
	}

	/**
	 * 生成 COUNT 查询：定位括号深度为 0、且不在引号/注释中的第一个 FROM 关键字并截取其后的部分。
	 * 不再使用 {@code lastIndexOf("FROM")}，避免子查询或字符串字面量中的 FROM 被误判。
	 *
	 * @param sql 原始查询 SQL，null 返回 null
	 * @return COUNT 语句
	 * @throws IllegalArgumentException SQL 中不存在顶层 FROM 子句时抛出
	 */
	public static String getCntSql(String sql) {
		if (sql == null) {
			return null;
		}
		int fromIndex = findTopLevelFrom(sql);
		if (fromIndex < 0) {
			throw new IllegalArgumentException("无法生成 COUNT 语句：SQL 中缺少顶层 FROM 子句");
		}
		return "SELECT COUNT(*) " + sql.substring(fromIndex);
	}

	private static int findTopLevelFrom(String sql) {
		int depth = 0;
		int length = sql.length();
		for (int i = 0; i < length; i++) {
			char c = sql.charAt(i);
			char next = i + 1 < length ? sql.charAt(i + 1) : '\0';
			if (c == '\'' || c == '"' || c == '`') {
				i = skipQuoted(sql, i, c);
			} else if (c == '-' && next == '-') {
				int newline = sql.indexOf('\n', i + 2);
				i = newline < 0 ? length : newline;
			} else if (c == '#') {
				int newline = sql.indexOf('\n', i + 1);
				i = newline < 0 ? length : newline;
			} else if (c == '/' && next == '*') {
				int end = sql.indexOf("*/", i + 2);
				i = end < 0 ? length : end + 1;
			} else if (c == '(') {
				depth++;
			} else if (c == ')') {
				depth = Math.max(0, depth - 1);
			} else if (depth == 0 && (c == 'f' || c == 'F') && matchesFromKeyword(sql, i)) {
				return i;
			}
		}
		return -1;
	}

	private static boolean matchesFromKeyword(String sql, int index) {
		if (index + 4 > sql.length() || !sql.regionMatches(true, index, "FROM", 0, 4)) {
			return false;
		}
		boolean leftOk = index == 0 || !isIdentifierChar(sql.charAt(index - 1));
		boolean rightOk = index + 4 == sql.length() || !isIdentifierChar(sql.charAt(index + 4));
		return leftOk && rightOk;
	}

	private static boolean isIdentifierChar(char c) {
		return Character.isLetterOrDigit(c) || c == '_' || c == '$';
	}

	private static int skipQuoted(String sql, int start, char quote) {
		for (int i = start + 1; i < sql.length(); i++) {
			char c = sql.charAt(i);
			if (c == '\\' && quote != '`') {
				i++;
				continue;
			}
			if (c == quote) {
				if (i + 1 < sql.length() && sql.charAt(i + 1) == quote) {
					i++;
					continue;
				}
				return i;
			}
		}
		return sql.length();
	}

	public static <T extends DataModel> T fillPojoByResultSet(ResultSet rs, final Class<T> clazz) {
		// 与 findList 共用直接映射路径，避免先整体转 Map 再映射的中间开销
		return new EntityRowMapper<T>(clazz).mapRow(rs, 0);
	}
	
	public static String getPageSQL(String select, String sqlExceptSelect) {
		StringBuilder sb = new StringBuilder(select);
		sb.append(StrUtil.SPACE).append(sqlExceptSelect);
		sb.append(StrUtil.SPACE).append("LIMIT ?,?");
		return sb.toString();
	}
	
	//======用于NamedParameterJdbcTemplate语句=====================
	
	/**
	 * @Description: 生成类似SQL语句：insert into
	 *               app_user(user_id,user_name,registration_time,sort,created,status)
	 *               values(:user_id,:user_name,:registration_time,:sort,:created,:status)
	 * @author: zhangwei(Mr.z).396033084@qq.com @date： 2023/05/20
	 */
	public static String getNamedParameterInsertSQL(final Class<? extends DataModel> clazz) {
		String sql = EntityMetadataCache.get(clazz).getNamedInsertSql();
		if (sql == null) {
			throw new IllegalArgumentException("没有可插入字段");
		}
		return sql;
	}
	
	/**
	 * @Description: 生成类似SQL语句：update app_user set
	 *               user_name=:user_name,registration_time=:registration_time,sort=:sort,created=:created,status=:status
	 *               where user_id=:user_id
	 * @author: zhangwei(Mr.z).396033084@qq.com @date： 2023/05/20
	 */
	public static String getNamedParameterUpdateSQL(final Class<? extends DataModel> clazz) {
		EntityMetadata metadata = EntityMetadataCache.get(clazz);
		if (metadata.getPrimaryKeyField() != null) {
			String sql = metadata.getNamedUpdateSql();
			if (sql == null) {
				throw new IllegalArgumentException("没有可更新字段");
			}
			return sql;
		}
		StringBuilder assignments = new StringBuilder();
		for (Field field : ClassUtil.getClassFields(clazz)) {
			if (field.isAnnotationPresent(PK.class) || field.isAnnotationPresent(UpdateIgnore.class)) {
				continue;
			}
			if (field.isAnnotationPresent(Column.class) && !field.getAnnotation(Column.class).updateable()) {
				continue;
			}
			assignments.append(ClassUtil.getColumnName(field)).append("=:").append(field.getName()).append(',');
		}
		if (assignments.isEmpty()) {
			throw new IllegalArgumentException("没有可更新字段");
		}
		assignments.deleteCharAt(assignments.length() - 1);
		Field idField = ClassUtil.getIdField(clazz);
		return "update " + ClassUtil.getTableName(clazz) + " set " + assignments
				+ " where " + ClassUtil.getColumnName(idField) + "=:" + idField.getName();
	}
	
	/**
	 * 	@Description: 通过表名，字段名称list生成 NamedParameter的insert语句
	 *	@author: zhangwei(Mr.z).396033084@qq.com
	 *	@date： 2023/05/20
	 */
	public static String generateNamedParameterInsertSQL(String tableName, List<String> propertys) {
		if (propertys == null || propertys.isEmpty()) {
			throw new IllegalArgumentException("插入字段列表不能为空: " + tableName);
		}
		// 开始生成insert语句
		StringBuilder sb = new StringBuilder("insert into").append(StrUtil.SPACE);
		sb.append(tableName);
		//		StringJoiner names = new StringJoiner("", "(", ")");
		//		names.add(String.join(",", propertys));
		//		sb.append(names);
		sb.append("(").append(String.join(",", propertys)).append(")");
		sb.append(StrUtil.SPACE).append("values").append("(");
		propertys.forEach(property -> {
			sb.append(":").append(property).append(",");
		});
		// 去掉 最后的逗号
		sb.deleteCharAt(sb.length() - 1);
		sb.append(")");
		return sb.toString();
	}
	
	/**
	 * 	@Description: 通过表名，主键名，字段名称list生成 NamedParameter的update语句
	 *	@author: zhangwei(Mr.z).396033084@qq.com
	 *	@date： 2023/05/20
	 */
	public static String generateNamedParameterUpdateSQL(String tableName, String pkName, List<String> propertys) {
		if (propertys == null || propertys.isEmpty()) {
			throw new IllegalArgumentException("更新字段列表不能为空: " + tableName);
		}
		// 开始生成update语句
		StringBuilder sb = new StringBuilder("update").append(StrUtil.SPACE);
		sb.append(tableName);
		sb.append(StrUtil.SPACE).append("set").append(StrUtil.SPACE);
		propertys.forEach(property -> {
			sb.append(property).append("=").append(":").append(property).append(",");
		});
		// 去掉 最后的逗号
		sb.deleteCharAt(sb.length() - 1);
		sb.append(StrUtil.SPACE).append("where").append(StrUtil.SPACE);
		sb.append(pkName).append("=").append(":").append(pkName);
		return sb.toString();
	}
	
	/**
	 * @Description: 生成select alias.字段]语句，用于替代select *;
	 * @author: zhangwei(Mr.z).396033084@qq.com @date： 2023/05/20
	 */
	public static String generateSelectSQLPrefix(final Class<? extends DataModel> clazz, String alias) {
		List<String> propertys = ClassUtil.getPropertyName(clazz);
		if (propertys.isEmpty()) {
			throw new IllegalArgumentException("没有可查询字段: " + ClassUtil.getTableName(clazz));
		}
		StringBuilder sb = new StringBuilder("select").append(StrUtil.SPACE);
		propertys.forEach(property -> {
			if (StrUtil.isNotBlank(alias)) {
				sb.append(alias).append(".");
			}
			sb.append(property).append(",");
		});
		// 去掉 最后的逗号
		sb.deleteCharAt(sb.length() - 1);
		return sb.toString();
	}
}
