package com.tmsps.ne4springboot.base;

import java.lang.reflect.Field;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tmsps.ne4springboot.exception.NEServiceException;
import com.tmsps.ne4springboot.orm.ClassUtil;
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

	@Override
	@Transactional
	public void saves(List<? extends DataModel> datas) {
		if (ChkUtil.listIsNull(datas)) {
			log.error("保存的对象集合不能为空");
			throw new NEServiceException("保存的对象集合不能为空");
		}
		datas.forEach(model -> {
			this.save(model);
		});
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
		String sql = MySQLUtil.getSelectSQL(clazz, false);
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
		List<Map<String, Object>> list = findList(sql);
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
		log.debug("SQL-:{}", sql);
		List<T> list = new ArrayList<T>();
		jdbcTemplate.query(sql, new RowMapper<Object>() {
			@Override
			public Object mapRow(ResultSet rs, int rowNum) throws SQLException {
				T t = ORMUtil.fillResultSetToBean(rs, clazz);
				list.add(t);
				return t;
			}
		});
		return list;
	}

	@Override
	public List<Map<String, Object>> findList(String sql, Object[] vals) {
		log.debug("SQL-:{}, parameterCount={}", sql, vals == null ? 0 : vals.length);
		return jdbcTemplate.queryForList(sql, vals);
	}

	@Override
	public <T> List<T> findList(Class<T> clazz, String sql, Object... vals) {
		List<Map<String, Object>> list = this.findList(sql, vals);
		return ORMUtil.fillMapToList(list, clazz);
	}

	@Override
	@SuppressWarnings("unchecked")
	public <T extends DataModel> T findObj(String sql, Object[] vals, Class<? extends DataModel> modelClass) {
		Map<String, Object> map = this.findObj(sql, vals);
		return (T) ORMUtil.fillMapToAnyBean(modelClass, map);
	}

	@Override
	public <T> T findObj(Class<T> clazz, String sql, Object... vals) {
		Map<String, Object> map = this.findObj(sql, vals);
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
		return this.findObj(clazz, endSql, params.getParamValues());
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
		String sql = MySQLUtil.getUpdateSQL(obj.getClass());
		final LinkedHashMap<Object, Object> clsky = ClassUtil.getClassKeyValWithoutPkAndUpdateable(obj);
		List<Object> vals = new ArrayList<Object>();
		clsky.entrySet().forEach(entry -> {
			vals.add(entry.getValue());
		});
		vals.add(pkVal);
		SqlLogger.debug("update", sql, vals.toArray());
		return jdbcTemplate.update(sql, vals.toArray());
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
		String sql = MySQLUtil.getChangeUpdateSQL(obj);
		final LinkedHashMap<Object, Object> clsky = ClassUtil.getClassKeyValNotNullWithoutPkAndUpdateable(obj);
		List<Object> vals = new ArrayList<Object>();
		clsky.forEach((key, value) -> vals.add(value));
		vals.add(pkVal);
		SqlLogger.debug("updateTemplate", sql, vals.toArray());
		return jdbcTemplate.update(sql, vals.toArray());
	}

	@Override
	public Page pageinate(int pageNumber, int pageSize, String select, String sqlExceptSelect, Object... paras) {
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

	@Override
	public Page pageinate(int pageNumber, int pageSize, String select, String sqlExceptSelect) {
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

	@Override
	public Page pageinate(Page page, String select, String sqlExceptSelect, NeParamList params) {
		return pageinate(page, select, NeParamTools.handleSql(sqlExceptSelect.toString(), params), params.getParamValues());
	}

	@Override
	public Page pageinate(Page page, String select, String sqlExceptSelect, Object... paras) {
		return pageinate(page.getPageNumber(), page.getPageSize(), select, sqlExceptSelect, paras);
	}

	@Override
	public Page pageinate(Page page, String select, String sqlExceptSelect) {
		return pageinate(page.getPageNumber(), page.getPageSize(), select, sqlExceptSelect);
	}

	@Override
	public List<Map<String, Object>> findList(String sql, NeParamList params) {
		String endSql = NeParamTools.handleSql(sql, params);
		SqlLogger.debug("findList", endSql, params.getParamValues());
		return jdbcTemplate.queryForList(endSql, params.getParamValues());
	}

	@Override
	public <T> List<T> findList(Class<T> clazz, String sql, NeParamList params) {
		List<Map<String, Object>> list = this.findList(sql, params);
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
