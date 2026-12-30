package com.tmsps.ne4springboot.base;

import java.lang.reflect.Field;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.DataClassRowMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tmsps.ne4springboot.annotation.NeVersion;
import com.tmsps.ne4springboot.annotation.Uniqueness;
import com.tmsps.ne4springboot.exception.NEServiceException;
import com.tmsps.ne4springboot.orm.ClassUtil;
import com.tmsps.ne4springboot.orm.EntityMetadata;
import com.tmsps.ne4springboot.orm.EntityMetadataCache;
import com.tmsps.ne4springboot.orm.EntityRowMapper;
import com.tmsps.ne4springboot.orm.MySQLUtil;
import com.tmsps.ne4springboot.orm.ORMUtil;
import com.tmsps.ne4springboot.orm.OrmMappingSupport;
import com.tmsps.ne4springboot.orm.SqlLogger;
import com.tmsps.ne4springboot.orm.model.DataModel;
import com.tmsps.ne4springboot.orm.page.Page;
import com.tmsps.ne4springboot.orm.param.NeParamList;
import com.tmsps.ne4springboot.orm.param.NeParamTools;
import com.tmsps.ne4springboot.orm.param.ParameterBean;
import com.tmsps.ne4springboot.util.ChkUtil;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import lombok.extern.slf4j.Slf4j;

/**
 *	@ClassName: BaseMySQLService
 *	@Description: 
 *	@author: zhangwei(Mr.z).396033084@qq.com
 *	@date： 2023/05/22
 *	@Copyright: 行歌信息	
 */
@Slf4j
@Service
public class BaseMySQLService implements IBaseService {
	private JdbcTemplate jdbcTemplate;
	private NamedParameterJdbcTemplate namedParameterJdbcTemplate;

	/**
	 * 仅为兼容历史上直接 new BaseMySQLService() 的代码；Spring 管理的实例使用构造器注入。
	 */
	@Deprecated(forRemoval = false)
	public BaseMySQLService() {
	}

	/**
	 * 手工构造入口（兼容非 Spring 环境与测试）；此时开关取系统属性/环境变量/默认值。
	 */
	public BaseMySQLService(JdbcTemplate jdbcTemplate, NamedParameterJdbcTemplate namedParameterJdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
		this.namedParameterJdbcTemplate = namedParameterJdbcTemplate;
	}

	/**
	 * Spring 注入入口：构造时从 {@link Environment} 读取 {@code ne4.orm.*} 与 {@code ne4.sql.*} 开关。
	 */
	@Autowired
	public BaseMySQLService(JdbcTemplate jdbcTemplate, NamedParameterJdbcTemplate namedParameterJdbcTemplate,
			Environment environment) {
		this(jdbcTemplate, namedParameterJdbcTemplate);
		OrmMappingSupport.configure(environment);
		SqlLogger.configure(environment);
	}

	public JdbcTemplate getJdbcTemplate() {
		return this.jdbcTemplate;
	}

	public NamedParameterJdbcTemplate getNamedParameterJdbcTemplate() {
		return this.namedParameterJdbcTemplate;
	}

	@Override
	public int save(DataModel model) {
		if (ChkUtil.isNull(model)) {
			log.error("保存的对象不能为空");
			throw new NEServiceException("保存的对象不能为空");
		}
		log.debug("save model: type={}", model.getClass().getName());
		assignIdIfNeeded(model);
		// @Uniqueness：开启唯一性校验时在写入前查重
		checkUniqueness(model, false);
		// 获取Bean中的属性值
		final List<Object> vals = ClassUtil.getInsertableValues(model);
		// 根据Bean生成插入语句
		String sql = MySQLUtil.getInsSQL(model.getClass());
		SqlLogger.debug("save", sql, vals.toArray());
		return jdbcTemplate.update(sql, vals.toArray());
	}

	@Override
	public DataModel save(DataModel model, boolean sync) {
		this.save(model);
		if (sync) {
			model = findById(model.getPK(), model.getClass());
		}
		return model;
	}

	@Override
	public int saveTemplate(DataModel model) {
		if (ChkUtil.isNull(model)) {
			log.error("保存的对象不能为空");
			throw new NEServiceException("保存的对象不能为空");
		}
		log.debug("save model by template: type={}", model.getClass().getName());
		assignIdIfNeeded(model);

		// @Uniqueness：开启唯一性校验时在写入前查重
		checkUniqueness(model, false);
		// 复用 getInsertableFields 与 @Column(name)，遵守 insertable=false，仅写入非空字段
		final List<Object> propertys = new ArrayList<Object>();
		final List<Object> vals = new ArrayList<Object>();
		for (Field field : ClassUtil.getInsertableFields(model.getClass())) {
			Object value = ClassUtil.getClassVal(field, model);
			if (value == null) {
				continue;
			}
			propertys.add(ClassUtil.getColumnName(field));
			vals.add(value);
		}
		if (propertys.isEmpty()) {
			throw new IllegalArgumentException("没有可插入的非空字段: " + ClassUtil.getTableName(model.getClass()));
		}
		// 根据Bean生成插入语句
		String sql = MySQLUtil.getTemplateInsSQL(ClassUtil.getTableName(model.getClass()), propertys);
		SqlLogger.debug("saveTemplate", sql, vals.toArray());
		return jdbcTemplate.update(sql, vals.toArray());
	}

	@Override
	public DataModel saveTemplate(DataModel model, boolean sync) {
		this.saveTemplate(model);
		if (sync) {
			model = this.findById(model.getPK(), model.getClass());
		}
		return model;
	}

	private static void assignIdIfNeeded(DataModel model) {
		// 获取对象中ID属性字段
		Field idField = ClassUtil.getIdField(model.getClass());
		// 获取ID的值
		Object idVal = ClassUtil.getClassVal(idField, model);
		// 如果ID字段为空，则生成一个主键
		if (ChkUtil.isNull(idVal)) {
			if (idField.getType() == String.class) {
				idVal = IdUtil.getSnowflakeNextIdStr();
				ClassUtil.setClassVal(idField, model, idVal);
			} else if (idField.getType() == long.class || idField.getType() == Long.class) {
				idVal = IdUtil.getSnowflakeNextId();
				ClassUtil.setClassVal(idField, model, idVal);
			}
		}
	}

	/**
	 * 批量保存：按实体类型分组生成 INSERT SQL 与参数，按 {@code ne4.orm.batch-size}（默认 500）
	 * 分批调用 {@link JdbcTemplate#batchUpdate(String, List)}；整批在同一事务内，任一批失败抛异常并回滚。
	 * 主键生成与 {@code @Uniqueness} 查重规则与逐条 {@link #save(DataModel)} 一致。
	 */
	@Override
	@Transactional
	public void saves(List<? extends DataModel> datas) {
		if (ChkUtil.listIsNull(datas)) {
			log.error("保存的对象集合不能为空");
			throw new NEServiceException("保存的对象集合不能为空");
		}
		LinkedHashMap<Class<?>, List<Object[]>> grouped = new LinkedHashMap<Class<?>, List<Object[]>>();
		for (DataModel model : datas) {
			if (ChkUtil.isNull(model)) {
				log.error("保存的对象不能为空");
				throw new NEServiceException("保存的对象不能为空");
			}
			assignIdIfNeeded(model);
			checkUniqueness(model, false);
			grouped.computeIfAbsent(model.getClass(), key -> new ArrayList<Object[]>())
					.add(ClassUtil.getInsertableValues(model).toArray());
		}
		int batchSize = OrmMappingSupport.getBatchSize();
		for (Map.Entry<Class<?>, List<Object[]>> entry : grouped.entrySet()) {
			@SuppressWarnings("unchecked")
			Class<? extends DataModel> modelClass = (Class<? extends DataModel>) entry.getKey();
			String sql = MySQLUtil.getInsSQL(modelClass);
			List<Object[]> batchArgs = entry.getValue();
			for (int from = 0; from < batchArgs.size(); from += batchSize) {
				List<Object[]> chunk = batchArgs.subList(from, Math.min(batchArgs.size(), from + batchSize));
				SqlLogger.debug("saves", sql, chunk.get(0));
				jdbcTemplate.batchUpdate(sql, chunk);
			}
		}
	}

	/**
	 * 按主键批量删除：开启 {@code ne4.orm.logical-delete-enabled=true} 且实体存在 {@code @NeStatus}
	 * 字段时转为 {@code update ... set <状态列> = -100 where <主键> in (...)}，否则执行物理
	 * {@code delete from ... where <主键> in (...)}；按 {@code ne4.orm.batch-size} 分批，
	 * 返回总影响行数。
	 */
	@Override
	public int deleteByIds(Collection<?> ids, Class<? extends DataModel> clazz) {
		if (ids == null || ids.isEmpty()) {
			throw new IllegalArgumentException("主键集合不能为空");
		}
		if (clazz == null) {
			throw new IllegalArgumentException("实体类型不能为空");
		}
		List<Object> idList = new ArrayList<Object>(ids.size());
		for (Object id : ids) {
			if (ChkUtil.isNull(id)) {
				return rejectIllegalArgument("主键不能为空，无法删除", -1);
			}
			idList.add(id);
		}
		Field statusField = MySQLUtil.logicalDeleteField(clazz);
		String tableName = ClassUtil.getTableName(clazz);
		String pkColumn = ClassUtil.getColumnName(ClassUtil.getIdField(clazz));
		int batchSize = OrmMappingSupport.getBatchSize();
		int total = 0;
		for (int from = 0; from < idList.size(); from += batchSize) {
			List<Object> chunk = idList.subList(from, Math.min(idList.size(), from + batchSize));
			String placeholders = String.join(",", Collections.nCopies(chunk.size(), "?"));
			String sql;
			if (statusField != null) {
				sql = "update " + tableName + " set `" + ClassUtil.getColumnName(statusField)
						+ "` = -100 where " + pkColumn + " in (" + placeholders + ")";
			} else {
				sql = "delete from " + tableName + " where " + pkColumn + " in (" + placeholders + ")";
			}
			SqlLogger.debug("deleteByIds", sql, chunk.toArray());
			total += jdbcTemplate.update(sql, chunk.toArray());
		}
		return total;
	}

	/**
	 * 按主键查询对象。与写操作（{@code update}/{@code updateTemplate}/{@code deleteById}）不同，
	 * 主键为空时保持旧行为：记录错误日志并返回 {@code null}，不抛 {@link IllegalArgumentException}
	 * （查询无副作用，避免破坏既有调用）。
	 */
	@Override
	public <T extends DataModel> T findById(Object idVal, Class<? extends DataModel> clazz) {
		// 主键为空，无法查询，返回null
		if (ChkUtil.isNull(idVal)) {
			log.error("主键为null,无法查询");
			return null;
		}
		String sql = MySQLUtil.getSelectExplicitSQL(clazz, false);
		SqlLogger.debug("findById", sql, new Object[] { idVal });
		return jdbcTemplate.query(sql, new ResultSetExtractor<T>() {
			public T extractData(ResultSet rs) throws SQLException, DataAccessException {
				while (rs.next()) {
					@SuppressWarnings("unchecked")
					T obj = ((T) MySQLUtil.fillPojoByResultSet(rs, clazz));
					// 只取第一个
					return (T) obj;
				}
				return null;
			}
		}, new Object[] { idVal });
	}

	@Override
	public Map<String, Object> findObj(String sql) {
		List<Map<String, Object>> list = findList(sql);
		if (ChkUtil.listIsNotNull(list)) {
			return list.get(0);
		} else {
			return null;
		}
	}

	@Override
	public Map<String, Object> findObj(String sql, Object[] vals) {
		log.debug("SQL-:{}, parameterCount={}", sql, vals == null ? 0 : vals.length);
		List<Map<String, Object>> list = this.findList(sql, vals);
		if (ChkUtil.listIsNotNull(list)) {
			return list.get(0);
		} else {
			return null;
		}
	}

	@Override
	@SuppressWarnings("unchecked")
	public <T extends DataModel> T findObj(String sql, Class<? extends DataModel> clazz) {
		List<Map<String, Object>> list = findList(MySQLUtil.appendLogicalDeleteFilter(sql, clazz));
		if (ChkUtil.listIsNotNull(list)) {
			return (T) ORMUtil.fillMapToBean(clazz, list.get(0));
		} else {
			return null;
		}
	}

	@Override
	public List<Map<String, Object>> findList(String sql) {
		log.debug("SQL-:{}", sql);
		return jdbcTemplate.queryForList(sql);
	}

	@Override
	public <T> List<T> findList(String sql, Class<T> clazz) {
		String effectiveSql = MySQLUtil.appendLogicalDeleteFilter(sql, clazz);
		log.debug("SQL-:{}", effectiveSql);
		return jdbcTemplate.query(effectiveSql, rowMapperFor(clazz));
	}

	/**
	 * 实体（{@link DataModel} 子类）与有无参构造器的普通 POJO 使用带列索引缓存的 {@link EntityRowMapper}；
	 * 非实体且无无参构造器的 DTO / {@code record} 复用 Spring {@link DataClassRowMapper}
	 * （按列标签绑定构造器参数）。
	 */
	private static <T> RowMapper<T> rowMapperFor(Class<T> clazz) {
		if (!DataModel.class.isAssignableFrom(clazz) && !hasNoArgConstructor(clazz)) {
			return new DataClassRowMapper<T>(clazz);
		}
		return new EntityRowMapper<T>(clazz);
	}

	private static boolean useDataClassRowMapper(Class<?> clazz) {
		return !DataModel.class.isAssignableFrom(clazz) && !hasNoArgConstructor(clazz);
	}

	private static boolean hasNoArgConstructor(Class<?> clazz) {
		try {
			clazz.getDeclaredConstructor();
			return true;
		} catch (NoSuchMethodException e) {
			return false;
		}
	}

	@Override
	public List<Map<String, Object>> findList(String sql, Object[] vals) {
		log.debug("SQL-:{}, parameterCount={}", sql, vals == null ? 0 : vals.length);
		return jdbcTemplate.queryForList(sql, vals);
	}

	@Override
	public <T> List<T> findList(Class<T> clazz, String sql, Object... vals) {
		String effectiveSql = MySQLUtil.appendLogicalDeleteFilter(sql, clazz);
		if (useDataClassRowMapper(clazz)) {
			log.debug("SQL-:{}", effectiveSql);
			return jdbcTemplate.query(effectiveSql, new DataClassRowMapper<T>(clazz), vals);
		}
		List<Map<String, Object>> list = this.findList(effectiveSql, vals);
		return ORMUtil.fillMapToList(list, clazz);
	}

	@Override
	@SuppressWarnings("unchecked")
	public <T extends DataModel> T findObj(String sql, Object[] vals, Class<? extends DataModel> modelClass) {
		Map<String, Object> map = this.findObj(MySQLUtil.appendLogicalDeleteFilter(sql, modelClass), vals);
		return (T) ORMUtil.fillMapToAnyBean(modelClass, map);
	}

	@Override
	public <T> T findObj(Class<T> clazz, String sql, Object... vals) {
		String effectiveSql = MySQLUtil.appendLogicalDeleteFilter(sql, clazz);
		if (useDataClassRowMapper(clazz)) {
			log.debug("SQL-:{}", effectiveSql);
			List<T> list = jdbcTemplate.query(effectiveSql, new DataClassRowMapper<T>(clazz), vals);
			return list.isEmpty() ? null : list.get(0);
		}
		Map<String, Object> map = this.findObj(effectiveSql, vals);
		return ORMUtil.fillMapToAnyBean(clazz, map);
	}

	/**
	 * 使用链式查询构造器查询首个对象，日志不记录实际参数值。
	 *
	 * @param clazz 结果类型
	 * @param query 已完成的查询构造器
	 * @param <T> 结果类型
	 * @return 首个结果，无记录时返回 null
	 */
	@Override
	public <T> T findObj(Class<T> clazz, ParameterBean query) {
		Objects.requireNonNull(query, "query must not be null");
		return findObj(clazz, query.getSQL(), query.getParameterValues());
	}

	/**
	 * 使用链式查询构造器查询 Map 列表，日志不记录实际参数值。
	 *
	 * @param query 已完成的查询构造器
	 * @return 查询结果
	 */
	@Override
	public List<Map<String, Object>> findList(ParameterBean query) {
		Objects.requireNonNull(query, "query must not be null");
		return findList(query.getSQL(), query.getParameterValues());
	}

	/**
	 * 使用链式查询构造器查询并映射对象列表，日志不记录实际参数值。
	 *
	 * @param clazz 结果类型
	 * @param query 已完成的查询构造器
	 * @param <T> 结果类型
	 * @return 查询结果
	 */
	@Override
	public <T> List<T> findList(Class<T> clazz, ParameterBean query) {
		Objects.requireNonNull(query, "query must not be null");
		return findList(clazz, query.getSQL(), query.getParameterValues());
	}

	@Override
	public <T> T findObj(Class<T> clazz, String sql, NeParamList params) {
		// 与 findList(sql, NeParamList) 一致：先应用动态条件处理再执行查询
		String endSql = NeParamTools.handleSql(sql, params);
		endSql = MySQLUtil.appendLogicalDeleteFilter(endSql, clazz);
		if (useDataClassRowMapper(clazz)) {
			log.debug("SQL-:{}", endSql);
			List<T> list = jdbcTemplate.query(endSql, new DataClassRowMapper<T>(clazz), params.getParamValues());
			return list.isEmpty() ? null : list.get(0);
		}
		Map<String, Object> map = this.findObj(endSql, params.getParamValues());
		return ORMUtil.fillMapToAnyBean(clazz, map);
	}

	@Override
	public int deleteById(Object id, Class<? extends DataModel> clazz) {
		// 主键为空属于非法参数：严格模式抛异常，宽松模式退回旧返回值并 WARN
		if (ChkUtil.isNull(id)) {
			return rejectIllegalArgument("主键不能为空，无法删除", -1);
		}
		String sql = MySQLUtil.getDelRealSQL(clazz);
		SqlLogger.debug("deleteById", sql, new Object[] { id });
		return jdbcTemplate.update(sql, id);
	}

	@Override
	public int update(DataModel obj) {
		if (ChkUtil.isNull(obj)) {
			return rejectIllegalArgument("更新对象不能为空", 0);
		}
		Object pkVal = ClassUtil.getClassVal(ClassUtil.getIdField(obj.getClass()), obj);
		if (ChkUtil.isNull(pkVal)) {
			if (OrmMappingSupport.isStrictArguments()) {
				throw new IllegalArgumentException("更新对象主键不能为空: " + obj.getClass().getName());
			}
			log.warn("更新对象主键为空，按旧行为继续执行（ne4.orm.strict-arguments=false）: {}",
					obj.getClass().getName());
		}
		checkUniqueness(obj, true);
		Field versionField = MySQLUtil.optimisticVersionField(obj.getClass());
		Object versionVal = versionField == null ? null : requireVersionValue(obj, versionField);
		String sql = MySQLUtil.getUpdateSQL(obj.getClass());
		final LinkedHashMap<Object, Object> clsky = ClassUtil.getClassKeyValWithoutPkAndUpdateable(obj);
		List<Object> vals = new ArrayList<Object>();
		clsky.entrySet().forEach(entry -> {
			if (versionField != null && versionField.getName().equals(entry.getKey())) {
				return;
			}
			vals.add(entry.getValue());
		});
		vals.add(pkVal);
		if (versionField != null) {
			vals.add(versionVal);
		}
		SqlLogger.debug("update", sql, vals.toArray());
		int rows = jdbcTemplate.update(sql, vals.toArray());
		if (versionField != null) {
			if (rows != 1) {
				throw new NEServiceException("乐观锁更新失败：受影响行数为 " + rows);
			}
			ClassUtil.trySetClassVal(versionField, obj, nextVersion(versionVal));
		}
		return rows;
	}

	@Override
	public int updateTemplate(DataModel obj) {
		if (ChkUtil.isNull(obj)) {
			return rejectIllegalArgument("更新对象不能为空", -1);
		}
		Object pkVal = ClassUtil.getClassVal(ClassUtil.getIdField(obj.getClass()), obj);
		if (ChkUtil.isNull(pkVal)) {
			if (OrmMappingSupport.isStrictArguments()) {
				throw new IllegalArgumentException("更新对象主键不能为空: " + obj.getClass().getName());
			}
			log.warn("更新对象主键为空，按旧行为继续执行（ne4.orm.strict-arguments=false）: {}",
					obj.getClass().getName());
		}
		checkUniqueness(obj, true);
		Field versionField = MySQLUtil.optimisticVersionField(obj.getClass());
		Object versionVal = versionField == null ? null : requireVersionValue(obj, versionField);
		String sql = MySQLUtil.getChangeUpdateSQL(obj);
		final LinkedHashMap<Object, Object> clsky = ClassUtil.getClassKeyValNotNullWithoutPkAndUpdateable(obj);
		List<Object> vals = new ArrayList<Object>();
		clsky.forEach((key, value) -> {
			if (versionField != null && versionField.getName().equals(key)) {
				return;
			}
			vals.add(value);
		});
		vals.add(pkVal);
		if (versionField != null) {
			vals.add(versionVal);
		}
		SqlLogger.debug("updateTemplate", sql, vals.toArray());
		int rows = jdbcTemplate.update(sql, vals.toArray());
		if (versionField != null) {
			if (rows != 1) {
				throw new NEServiceException("乐观锁更新失败：受影响行数为 " + rows);
			}
			ClassUtil.trySetClassVal(versionField, obj, nextVersion(versionVal));
		}
		return rows;
	}

	private static Object requireVersionValue(DataModel obj, Field versionField) {
		Object value = ClassUtil.getClassVal(versionField, obj);
		if (ChkUtil.isNull(value)) {
			throw new IllegalArgumentException("乐观锁版本字段不能为空: " + obj.getClass().getName());
		}
		return value;
	}

	private static Object nextVersion(Object current) {
		if (current instanceof Long value) {
			return value + 1L;
		}
		if (current instanceof Integer value) {
			return value + 1;
		}
		if (current instanceof Short value) {
			return (short) (value + 1);
		}
		if (current instanceof Byte value) {
			return (byte) (value + 1);
		}
		if (current instanceof java.math.BigInteger value) {
			return value.add(java.math.BigInteger.ONE);
		}
		if (current instanceof java.math.BigDecimal value) {
			return value.add(java.math.BigDecimal.ONE);
		}
		throw new IllegalArgumentException("乐观锁版本字段类型不支持: " + current.getClass().getName());
	}

	/**
	 * {@code @Uniqueness}：开关开启时在写入前按非空唯一字段查重；命中抛 {@link NEServiceException}，不泄露字段值。
	 */
	private void checkUniqueness(DataModel model, boolean forUpdate) {
		if (!OrmMappingSupport.isUniquenessEnabled()) {
			return;
		}
		EntityMetadata metadata = EntityMetadataCache.get(model.getClass());
		List<Field> uniqueFields = metadata.getFieldsWithAnnotation(Uniqueness.class);
		if (uniqueFields.isEmpty()) {
			return;
		}
		String tableName = ClassUtil.getTableName(model.getClass());
		Field idField = ClassUtil.getIdField(model.getClass());
		String pkColumn = idField == null ? null : ClassUtil.getColumnName(idField);
		Object pkVal = forUpdate && idField != null ? ClassUtil.getClassVal(idField, model) : null;
		for (Field field : uniqueFields) {
			Object value = ClassUtil.getClassVal(field, model);
			if (value == null) {
				continue;
			}
			String column = ClassUtil.getColumnName(field);
			StringBuilder sql = new StringBuilder("select count(*) from ").append(tableName)
					.append(" where `").append(column).append("` = ?");
			Long count;
			if (forUpdate && pkVal != null) {
				sql.append(" and `").append(pkColumn).append("` <> ?");
				count = jdbcTemplate.queryForObject(sql.toString(), Long.class, value, pkVal);
			} else {
				count = jdbcTemplate.queryForObject(sql.toString(), Long.class, value);
			}
			if (count != null && count > 0) {
				throw new NEServiceException("唯一性校验失败: " + column);
			}
		}
	}

	/**
	 * 批量全量更新：基于 {@link JdbcTemplate#batchUpdate(String, List)}，整批放在同一事务内，
	 * 任一条失败即抛出异常并回滚，不返回「部分成功」的结果。参数非法（空集合、空对象、类型不一致、
	 * 严格模式下空主键）抛 {@link IllegalArgumentException}。
	 */
	@Override
	@Transactional
	public int[] batchUpdate(List<? extends DataModel> datas) {
		if (datas == null || datas.isEmpty()) {
			throw new IllegalArgumentException("批量更新对象集合不能为空");
		}
		DataModel first = datas.get(0);
		if (ChkUtil.isNull(first)) {
			throw new IllegalArgumentException("批量更新对象不能为空");
		}
		Class<? extends DataModel> modelClass = first.getClass();
		List<Object[]> batchArgs = new ArrayList<Object[]>(datas.size());
		for (DataModel obj : datas) {
			if (ChkUtil.isNull(obj)) {
				throw new IllegalArgumentException("批量更新对象不能为空");
			}
			if (!modelClass.equals(obj.getClass())) {
				throw new IllegalArgumentException("批量更新对象类型不一致: " + obj.getClass().getName());
			}
			Object pkVal = ClassUtil.getClassVal(ClassUtil.getIdField(obj.getClass()), obj);
			if (ChkUtil.isNull(pkVal)) {
				if (OrmMappingSupport.isStrictArguments()) {
					throw new IllegalArgumentException("更新对象主键不能为空: " + obj.getClass().getName());
				}
				log.warn("批量更新对象主键为空，按旧行为继续执行（ne4.orm.strict-arguments=false）: {}",
						obj.getClass().getName());
			}
			final LinkedHashMap<Object, Object> clsky = ClassUtil.getClassKeyValWithoutPkAndUpdateable(obj);
			List<Object> vals = new ArrayList<Object>(clsky.size() + 1);
			clsky.entrySet().forEach(entry -> vals.add(entry.getValue()));
			vals.add(pkVal);
			batchArgs.add(vals.toArray());
		}
		String sql = MySQLUtil.getUpdateSQL(modelClass);
		SqlLogger.debug("batchUpdate", sql, batchArgs.get(0));
		int[] rows = jdbcTemplate.batchUpdate(sql, batchArgs);
		if (rows == null || rows.length != batchArgs.size()) {
			throw new NEServiceException("批量更新失败：返回行数数量与提交对象数量不一致");
		}
		return rows;
	}

	/**
	 * 分页查询（自动 COUNT）。
	 * <p>
	 * 默认（{@code ne4.orm.safe-paging=false}）保持历史行为，生成的 SQL 与参数逐字节不变。
	 * 开启安全分页（{@code ne4.orm.safe-paging=true}）后：
	 * <ul>
	 * <li>COUNT 改为 {@code SELECT COUNT(*) FROM (select ... sqlExceptSelect 去掉顶层 ORDER BY) ne4_count}
	 * 的子查询包装（正确处理 GROUP BY）；可通过覆写 {@link #countSql(String, String)} 自定义；</li>
	 * <li>{@code sqlExceptSelect} 含顶层 {@code LIMIT} 时抛 {@link IllegalArgumentException}，不再生成双 LIMIT；</li>
	 * <li>{@code pageSize} 超过 {@code ne4.orm.max-page-size}（默认 1000）时抛 {@link IllegalArgumentException}；</li>
	 * <li>{@link Page#getTotal()} 以 long 返回精确总行数，{@link Page#getTotalRow()} 按 int 范围饱和保留兼容。</li>
	 * </ul>
	 */
	@Override
	public Page pageinate(int pageNumber, int pageSize, String select, String sqlExceptSelect, Object... paras) {
		if (OrmMappingSupport.isSafePaging()) {
			return safePageinate(pageNumber, pageSize, select, sqlExceptSelect, paras);
		}
		if (pageNumber < 1 || pageSize < 1) {
			log.error("当前页面页数和页面记录展示条数不能小于1");
			return new Page(pageNumber, pageSize);
		}
		long totalRow = 0;
		int totalPage = 0;
		if (ObjectUtil.isAllEmpty(paras)) {
			return pageinate(pageNumber, pageSize, select, sqlExceptSelect);
		}
		totalRow = jdbcTemplate.queryForObject(String.join(StrUtil.SPACE, "SELECT COUNT(*)", sqlExceptSelect), Long.class, paras);
		if (totalRow % pageSize == 0) {
			totalPage = (int) (totalRow / pageSize);
		} else {
			totalPage = (int) (totalRow / pageSize) + 1;
		}
		log.debug("The TotalPage is : {}", totalPage);
		String sql = MySQLUtil.getPageSQL(select, sqlExceptSelect);
		// 判断当前页面是否大于最大页面
		pageNumber = totalPage == 0 ? 1 : Math.min(pageNumber, totalPage);
		List<Object> objs = new ArrayList<Object>(Arrays.asList(paras));
		objs.add((pageNumber - 1) * pageSize < 0 ? 0 : (pageNumber - 1) * pageSize);
		objs.add(pageSize);
		SqlLogger.debug("pageinate", sql, objs.toArray());
		List<Map<String, Object>> result = jdbcTemplate.queryForList(sql, objs.toArray());
		return new Page(result, pageNumber, pageSize, totalPage, ((Number) totalRow).intValue());
	}

	/**
	 * 无参数分页查询；安全分页开关语义见
	 * {@link #pageinate(int, int, String, String, Object...)}。
	 */
	@Override
	public Page pageinate(int pageNumber, int pageSize, String select, String sqlExceptSelect) {
		if (OrmMappingSupport.isSafePaging()) {
			return safePageinate(pageNumber, pageSize, select, sqlExceptSelect, new Object[0]);
		}
		if (pageNumber < 1 || pageSize < 1) {
			log.error("当前页面页数和页面记录展示条数不能小于1");
			return new Page(pageNumber, pageSize);
		}
		long totalRow = 0;
		int totalPage = 0;
		totalRow = jdbcTemplate.queryForObject("SELECT COUNT(*) " + sqlExceptSelect, Long.class);
		if (totalRow % pageSize == 0) {
			totalPage = (int) (totalRow / pageSize);
		} else {
			totalPage = (int) (totalRow / pageSize) + 1;
		}
		log.debug("The TotalPage is : {}", totalPage);
		String sql = MySQLUtil.getPageSQL(select, sqlExceptSelect);

		// 判断当前页面是否大于最大页面
		pageNumber = totalPage == 0 ? 1 : Math.min(pageNumber, totalPage);
		log.debug("SQL-:{}", sql);
		List<Map<String, Object>> result = jdbcTemplate.queryForList(sql, (pageNumber - 1) * pageSize < 0 ? 0 : (pageNumber - 1) * pageSize, pageSize);
		return new Page(result, pageNumber, pageSize, totalPage, ((Number) totalRow).intValue());
	}

	/**
	 * 安全分页的 COUNT 语句入口（可覆写）：默认把完整查询包装为子查询并剥离顶层 ORDER BY，
	 * 兼容 GROUP BY / DISTINCT 等场景。
	 *
	 * @param select 查询列部分
	 * @param sqlExceptSelect FROM 及其后部分
	 * @return COUNT 语句
	 */
	protected String countSql(String select, String sqlExceptSelect) {
		return "SELECT COUNT(*) FROM (" + select + " " + stripTopLevelOrderBy(sqlExceptSelect) + ") ne4_count";
	}

	private Page safePageinate(int pageNumber, int pageSize, String select, String sqlExceptSelect, Object[] paras) {
		if (pageNumber < 1 || pageSize < 1) {
			log.error("当前页面页数和页面记录展示条数不能小于1");
			return new Page(pageNumber, pageSize);
		}
		int maxPageSize = OrmMappingSupport.getMaxPageSize();
		if (pageSize > maxPageSize) {
			throw new IllegalArgumentException("pageSize 超过安全分页上限: " + maxPageSize);
		}
		if (findTopLevelKeyword(sqlExceptSelect, "limit") >= 0) {
			throw new IllegalArgumentException("sqlExceptSelect 已包含 LIMIT，安全分页不支持重复分页子句");
		}
		String countStatement = countSql(select, sqlExceptSelect);
		Object[] countArgs = paras == null ? new Object[0] : paras;
		Long totalRowValue = countArgs.length == 0
				? jdbcTemplate.queryForObject(countStatement, Long.class)
				: jdbcTemplate.queryForObject(countStatement, Long.class, countArgs);
		long totalRow = totalRowValue == null ? 0L : totalRowValue.longValue();
		long totalPageLong = totalRow / pageSize + (totalRow % pageSize == 0 ? 0 : 1);
		int totalPage = (int) Math.min(Integer.MAX_VALUE, totalPageLong);
		log.debug("The TotalPage is : {}", totalPage);
		String sql = MySQLUtil.getPageSQL(select, sqlExceptSelect);
		pageNumber = totalPage == 0 ? 1 : Math.min(pageNumber, totalPage);
		List<Object> objs = new ArrayList<Object>();
		if (countArgs.length > 0) {
			objs.addAll(Arrays.asList(countArgs));
		}
		long offset = (long) (pageNumber - 1) * pageSize;
		objs.add(offset < 0 ? 0L : offset);
		objs.add(pageSize);
		SqlLogger.debug("pageinate", sql, objs.toArray());
		List<Map<String, Object>> result = jdbcTemplate.queryForList(sql, objs.toArray());
		return new Page(result, pageNumber, pageSize, totalPage, totalRow);
	}

	private static String stripTopLevelOrderBy(String sql) {
		String trimmed = sql == null ? "" : sql.trim();
		while (trimmed.endsWith(";")) {
			trimmed = trimmed.substring(0, trimmed.length() - 1).trim();
		}
		int orderIndex = findTopLevelKeyword(trimmed, "order by");
		if (orderIndex >= 0) {
			trimmed = trimmed.substring(0, orderIndex).trim();
		}
		return trimmed;
	}

	/**
	 * 在括号深度为 0 且不在引号/注释中的代码区段查找关键字（{@code "order by"} 或 {@code "limit"}）。
	 */
	private static int findTopLevelKeyword(String sql, String keyword) {
		if (sql == null) {
			return -1;
		}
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
				if ("order by".equals(keyword)) {
					if (matchesOrderBy(sql, i) && (i == 0 || !isSqlWordChar(sql.charAt(i - 1)))) {
						return i;
					}
				} else if ("limit".equals(keyword)) {
					if (sql.regionMatches(true, i, "limit", 0, 5)
							&& (i == 0 || !isSqlWordChar(sql.charAt(i - 1)))
							&& (i + 5 == length || !isSqlWordChar(sql.charAt(i + 5)))) {
						return i;
					}
				}
			}
		}
		return -1;
	}

	private static boolean matchesOrderBy(String sql, int index) {
		int length = sql.length();
		if (index + 5 > length || !sql.regionMatches(true, index, "ORDER", 0, 5)) {
			return false;
		}
		int pos = index + 5;
		if (pos < length && isSqlWordChar(sql.charAt(pos))) {
			return false;
		}
		int spaces = 0;
		while (pos < length && Character.isWhitespace(sql.charAt(pos))) {
			pos++;
			spaces++;
		}
		if (spaces == 0 || pos + 2 > length || !sql.regionMatches(true, pos, "BY", 0, 2)) {
			return false;
		}
		return pos + 2 == length || !isSqlWordChar(sql.charAt(pos + 2));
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

	private static boolean isSqlWordChar(char c) {
		return Character.isLetterOrDigit(c) || c == '_' || c == '$';
	}

	@Override
	public Page pageinate(Page page, String select, String sqlExceptSelect, NeParamList params) {
		String endSql = NeParamTools.handleSql(sqlExceptSelect.toString(), params);
		if (!page.isSearchCount()) {
			return pageinateWithoutCount(page, select, endSql, params.getParamValues());
		}
		return pageinate(page, select, endSql, params.getParamValues());
	}

	@Override
	public Page pageinate(Page page, String select, String sqlExceptSelect, Object... paras) {
		if (!page.isSearchCount()) {
			return pageinateWithoutCount(page, select, sqlExceptSelect, paras == null ? new Object[0] : paras);
		}
		return pageinate(page.getPageNumber(), page.getPageSize(), select, sqlExceptSelect, paras);
	}

	@Override
	public Page pageinate(Page page, String select, String sqlExceptSelect) {
		return pageinate(page, select, sqlExceptSelect, new Object[0]);
	}

	/**
	 * {@link Page#setSearchCount(boolean)} 为 {@code false} 时跳过 COUNT：直接按页码/页大小查询，
	 * 返回 {@code total}=0、{@code totalRow}=0、{@code totalPage}=0，并按结果是否满页设置
	 * {@code haveNext}/{@code last}。
	 */
	private Page pageinateWithoutCount(Page page, String select, String sqlExceptSelect, Object[] paras) {
		int pageNumber = page.getPageNumber();
		int pageSize = page.getPageSize();
		if (pageNumber < 1 || pageSize < 1) {
			log.error("当前页面页数和页面记录展示条数不能小于1");
			Page empty = new Page(pageNumber, pageSize);
			empty.setSearchCount(false);
			return empty;
		}
		if (OrmMappingSupport.isSafePaging()) {
			int maxPageSize = OrmMappingSupport.getMaxPageSize();
			if (pageSize > maxPageSize) {
				throw new IllegalArgumentException("pageSize 超过安全分页上限: " + maxPageSize);
			}
			if (findTopLevelKeyword(sqlExceptSelect, "limit") >= 0) {
				throw new IllegalArgumentException("sqlExceptSelect 已包含 LIMIT，安全分页不支持重复分页子句");
			}
		}
		String sql = MySQLUtil.getPageSQL(select, sqlExceptSelect);
		Object[] args = paras == null ? new Object[0] : paras;
		List<Object> objs = new ArrayList<Object>(Arrays.asList(args));
		long offset = (long) (pageNumber - 1) * pageSize;
		objs.add(offset < 0 ? 0L : offset);
		objs.add(pageSize);
		SqlLogger.debug("pageinate", sql, objs.toArray());
		List<Map<String, Object>> result = jdbcTemplate.queryForList(sql, objs.toArray());
		Page out = new Page(result, pageNumber, pageSize, 0, 0L);
		out.setSearchCount(false);
		boolean hasNext = result.size() == pageSize;
		out.setFrist(pageNumber == 1);
		out.setHavePrevious(pageNumber > 1);
		out.setHaveNext(hasNext);
		out.setLast(!hasNext);
		return out;
	}

	@Override
	public List<Map<String, Object>> findList(String sql, NeParamList params) {
		String endSql = NeParamTools.handleSql(sql, params);
		SqlLogger.debug("findList", endSql, params.getParamValues());
		return jdbcTemplate.queryForList(endSql, params.getParamValues());
	}

	@Override
	public <T> List<T> findList(Class<T> clazz, String sql, NeParamList params) {
		String endSql = NeParamTools.handleSql(sql, params);
		endSql = MySQLUtil.appendLogicalDeleteFilter(endSql, clazz);
		if (useDataClassRowMapper(clazz)) {
			log.debug("SQL-:{}", endSql);
			return jdbcTemplate.query(endSql, new DataClassRowMapper<T>(clazz), params.getParamValues());
		}
		List<Map<String, Object>> list = this.findList(endSql, params.getParamValues());
		return ORMUtil.fillMapToList(list, clazz);
	}

	private int rejectIllegalArgument(String message, int legacyResult) {
		if (OrmMappingSupport.isStrictArguments()) {
			throw new IllegalArgumentException(message);
		}
		log.warn("{}（ne4.orm.strict-arguments=false，按旧行为返回 {}）", message, legacyResult);
		return legacyResult;
	}

	@Override
	public <T> T queryForObject(String sql, NeParamList params, Class<T> requiredType) {
		String endSql = NeParamTools.handleSql(sql, params);
		SqlLogger.debug("queryForObject", endSql, params.getParamValues());
		return getJdbcTemplate().queryForObject(endSql, requiredType, params.getParamValues());
	}
}
