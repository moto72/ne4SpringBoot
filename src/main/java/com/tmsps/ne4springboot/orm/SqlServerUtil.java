package com.tmsps.ne4springboot.orm;

import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.sql.ResultSet;
import java.util.List;
import java.util.Map;

import com.tmsps.ne4springboot.annotation.PK;
import com.tmsps.ne4springboot.orm.model.DataModel;

import cn.hutool.core.util.StrUtil;
import lombok.extern.slf4j.Slf4j;

/**
 * SQL Server 方言 SQL 工具（历史遗留）。
 * <p>
 * 与 {@link MySQLUtil} 的差异：仅 {@link #getCntSql(String)} 与 {@link #fillPojoByResultSet} 已委托
 * MySQL 版统一实现；{@code getPageSQL(int, String, String, String)} 使用 SQL Server 的
 * {@code TOP}/{@code row_number()} 分页语法，与 MySQL 版 {@code LIMIT ?,?} 不同；
 * 其余 SQL 生成逻辑仍沿用 MySQL 语法（反引号引用标识符等），未针对 SQL Server 做完整适配，
 * 且框架的 {@code BaseMySQLService} 不会按数据源自动切换方言。新代码请直接使用 {@link MySQLUtil} 或按方言手写 SQL。
 *
 * @deprecated 仅保留兼容，请迁移到 {@link MySQLUtil} 或按实际数据源生成方言 SQL。
 */
@Deprecated(forRemoval = false, since = "4.2.0.1")
@Slf4j
public class SqlServerUtil {

	public static String getInsSQL(final Class<? extends DataModel> clazz) {
		int i = 0;
		StringBuilder sb = new StringBuilder("insert into ");
		// 获取表名称
		sb.append(ClassUtil.getTableName(clazz)).append("(");
		// 获取class中需要映射的属性名
		List<String> names = ClassUtil.getPropertyName(clazz);
		for (i = 0; i < names.size() - 1; i++) {
			// 生成映射的insert 语句
			sb.append('[').append(names.get(i)).append("],");
		}
		sb.append('[').append(names.get(names.size() - 1)).append(']');
		sb.append(") values (");
		for (i = 0; i < names.size() - 1; i++) {
			// 生成映射的占位符
			sb.append("? , ");
		}
		sb.append("?)");
		log.debug(sb.toString());
		return sb.toString();
	}
	
	public static String getTemplateInsSQL(final String tableName,final List<Object> propertys) {
		StringBuilder sb = new StringBuilder("insert into ").append(tableName).append("(");
		
		// 需要映射的属性名
		propertys.forEach(name -> {
			sb.append(name).append(",");
		});
		sb.deleteCharAt(sb.length() - 1);
		sb.append(") values (");
		for (int i = 0; i < propertys.size() - 1; i++) {
			sb.append("?").append(",");
		}
		sb.append("?)");

		log.debug(sb.toString());
		return sb.toString();
	}

	public static String getUpdateSQL(final Class<? extends DataModel> clazz) {
		StringBuilder sb = new StringBuilder("update ");
		// 获取表名称
		sb.append(ClassUtil.getTableName(clazz)).append(" set ");
		// 获取字段名称
		List<Field> names = ClassUtil.getClassFields(clazz);
		for (Field name : names) {
			if (name.isAnnotationPresent((Class<? extends Annotation>) PK.class)) {
				continue;
			}
			sb.append(name.getName() + "= ?,");
		}
		// 去掉 最后的逗号
		sb.deleteCharAt(sb.length() - 1);
		sb.append(" where ");
		sb.append(ClassUtil.getIdField(clazz).getName()).append(" = ?");
		log.debug(sb.toString());
		return sb.toString();
	}

	/**
	 * 生成变动的update SQL 语句，方便处理变动的字段，不变动的字段不处理，节省工作量
	 * Author: zhangwei 2015年10月12日 下午7:24:09
	 */
	public static String getChangeUpdateSQL(final DataModel obj) {
		StringBuilder sb = new StringBuilder("update ");
		String idFileld = ClassUtil.getIdField(obj.getClass()).getName();
		// 获取表名称
		sb.append(ClassUtil.getTableName(obj.getClass())).append(" set ");
		Map<Object, Object> beanKeyVals = ClassUtil.getClassKeyValNotNull(obj);
		for (Map.Entry<Object, Object> entry : beanKeyVals.entrySet()) {
			if (idFileld.equals(entry.getKey())) {
				continue;
			}
			sb.append(entry.getKey() + "= ?,");
		}
		// 去掉 最后的逗号
		sb.deleteCharAt(sb.length() - 1);
		sb.append(" where ");
		sb.append(ClassUtil.getIdField(obj.getClass()).getName()).append(" = ?");
		log.debug(sb.toString());
		return sb.toString();
	}

	public static String getDelRealSQL(final Class<? extends DataModel> clazz) {
		StringBuilder sb = new StringBuilder("delete from  ");
		// 获取表名称
		sb.append(ClassUtil.getTableName(clazz)).append(" where ");
		Field id = ClassUtil.getIdField(clazz);
		sb.append(id.getName()).append(" = ?");
		log.debug(sb.toString());
		return sb.toString();
	}

	public static String getDelRealSQL(final String tableName, final String pkColumn) {
		StringBuilder sb = new StringBuilder("delete from ");
		// 获取表名称
		sb.append(tableName).append(" where ");
		sb.append(pkColumn).append(" = ?");
		log.debug(sb.toString());
		return sb.toString();
	}

	public static String getSelectSQL(final Class<? extends DataModel> clazz, boolean status) {
		StringBuilder sb = new StringBuilder("select * from  ");
		// 获取表名
		sb.append(ClassUtil.getTableName(clazz)).append(" where ");
		Field id = ClassUtil.getIdField(clazz);
		sb.append(id.getName()).append(" = ?");
		if (status) {// 是否需要标识位 status
			sb.append(" and status = 0");
		}
		log.debug(sb.toString());
		return sb.toString();
	}

	public static String getSelectByIdSQL(String tableName, String pkName) {
		if (StrUtil.isBlank(pkName)) {// 主键为空则使用约定主键 _id
			return getSelectByIdSQL(tableName);
		} else if (StrUtil.isNotBlank(tableName)) {
			StringBuilder sb = new StringBuilder("select * from ").append(tableName).append(" t");
			sb.append(" where t.").append(pkName).append(" = ?");
			log.debug(sb.toString());
			return sb.toString();
		} else {
			log.error("tableName and pkName can not be null !!!");
		}
		return null;
	}

	public static String getSelectByIdSQL(String tableName) {
		if (StrUtil.isNotBlank(tableName)) {
			StringBuilder sb = new StringBuilder("select * from ").append(tableName).append(" t");
			sb.append(" where t._id = ?");
			log.debug(sb.toString());
			return sb.toString();
		} else {
			log.error("tableName can not be null !!!");
		}
		return null;
	}

	public static String getCntSql(String sql) {
		// 与 MySQL 版统一：定位顶层 FROM，避免子查询/字符串字面量误截取
		return MySQLUtil.getCntSql(sql);
	}

	public static <T extends DataModel> T fillPojoByResultSet(ResultSet rs, final Class<T> clazz) {
		// 与 MySQL 版统一：按列标签 + @Column(name) 映射并做类型转换
		return MySQLUtil.fillPojoByResultSet(rs, clazz);
	}
	
	public static String getPageSQL(int pageSize,String selectContent,String fromContent,String orderByContent) {
		StringBuilder sb = new StringBuilder();
		sb.append("select top ").append(pageSize).
		append("  * from (select row_number() over(order by ").append(orderByContent)
		.append(") as rownumber,").append(selectContent).append(" from ").append(fromContent)
		.append(" ) A where rownumber > ?");
		return sb.toString();
	}
}
