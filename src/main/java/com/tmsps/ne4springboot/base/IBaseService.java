package com.tmsps.ne4springboot.base;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import com.tmsps.ne4springboot.exception.NEServiceException;
import com.tmsps.ne4springboot.orm.MySQLUtil;
import com.tmsps.ne4springboot.orm.model.DataModel;
import com.tmsps.ne4springboot.orm.param.NeParamList;
import com.tmsps.ne4springboot.orm.param.NeParamTools;
import com.tmsps.ne4springboot.orm.param.ParameterBean;
import com.tmsps.ne4springboot.orm.page.Page;
import com.tmsps.ne4springboot.orm.page.PageResult;
import com.tmsps.ne4springboot.orm.page.SeekSupport;

/**
 *======================================================
 * @author zhangwei 396033084@qq.com 
 *------------------------------------------------------
 * IBaseService base service interface
 *======================================================
 */
public interface IBaseService {

	//获取对象JdbcTemplate，便于使用JdbcTemplate提供的封装方法
	public JdbcTemplate getJdbcTemplate();

	//获取NamedParameterJdbcTemplate
	public NamedParameterJdbcTemplate getNamedParameterJdbcTemplate();

	//与数据库表的信息对应,保存进入数据库,sync 为是否需要同步一次Model,用于数据库中默认属性的回填
	public int save(DataModel model);

	public DataModel save(DataModel model, boolean sync);

	public int saveTemplate(DataModel model);

	public DataModel saveTemplate(DataModel model, boolean sync);

	//批量保存数据
	public void saves(List<? extends DataModel> datas);

	@Nullable
	public <T extends DataModel> T findById(Object idVal, final Class<T> clazz);

	/**
	 * 按主键查询并返回 {@link Optional}：不存在或主键为空时返回 {@link Optional#empty()}。
	 *
	 * @param idVal 主键值
	 * @param clazz 实体类型
	 * @param <T> 实体类型
	 * @return 查询结果
	 */
	default <T extends DataModel> Optional<T> findOptionalById(Object idVal, Class<T> clazz) {
		return Optional.ofNullable(findById(idVal, clazz));
	}

	/**
	 * 按主键查询，找不到记录时抛出 {@link NEServiceException}（不返回 null）。
	 *
	 * @param idVal 主键值
	 * @param clazz 实体类型
	 * @param <T> 实体类型
	 * @return 查询结果（非 null）
	 * @throws NEServiceException 记录不存在时抛出
	 */
	default <T extends DataModel> T getById(Object idVal, Class<T> clazz) {
		T result = findById(idVal, clazz);
		if (result == null) {
			throw new NEServiceException("记录不存在: " + clazz.getName());
		}
		return result;
	}

	@Nullable
	public Map<String, Object> findObj(String sql);

	@Nullable
	public Map<String, Object> findObj(String sql, Object[] vals);

	@Nullable
	public <T extends DataModel> T findObj(String sql, Class<T> clazz);

	public List<Map<String, Object>> findList(String sql);

	public <T> List<T> findList(String sql, Class<T> clazz);

	public List<Map<String, Object>> findList(String sql, Object[] vals);

	//1.6.5新增
	public <T> List<T> findList(Class<T> clazz, String sql, Object... vals);

	//查询结果集封装成BEAN
	@Nullable
	public <T extends DataModel> T findObj(String sql, Object[] vals, Class<T> modelClass);

	//1.6.5新增
	@Nullable
	public <T> T findObj(Class<T> clazz, String sql, Object... vals);

	/**
	 * 执行链式查询并返回首个映射对象。
	 * <p>
	 * 本方法为保持对下游自定义 {@link IBaseService} 实现类的二进制兼容而提供的默认实现：
	 * 自定义实现类若需使用此能力应覆写本方法；{@code BaseMySQLService} 已提供实现。
	 * 未覆写时调用将抛出 {@link UnsupportedOperationException}。
	 *
	 * @param clazz 结果类型
	 * @param query 已完成的查询构造器
	 * @param <T> 结果类型
	 * @return 首个结果，无记录时返回 null
	 * @throws NullPointerException query 为空时抛出（由覆写实现约定）
	 * @throws UnsupportedOperationException 自定义实现未覆写本方法时抛出
	 */
	@Nullable
	default <T> T findObj(Class<T> clazz, ParameterBean query) {
		throw unsupportedDefaultMethod();
	}

	/**
	 * 执行链式查询并返回 Map 列表。
	 * <p>
	 * 本方法为保持对下游自定义 {@link IBaseService} 实现类的二进制兼容而提供的默认实现：
	 * 自定义实现类若需使用此能力应覆写本方法；{@code BaseMySQLService} 已提供实现。
	 * 未覆写时调用将抛出 {@link UnsupportedOperationException}。
	 *
	 * @param query 已完成的查询构造器
	 * @return 查询结果
	 * @throws NullPointerException query 为空时抛出（由覆写实现约定）
	 * @throws UnsupportedOperationException 自定义实现未覆写本方法时抛出
	 */
	default List<Map<String, Object>> findList(ParameterBean query) {
		throw unsupportedDefaultMethod();
	}

	/**
	 * 执行链式查询并映射为指定类型列表。
	 * <p>
	 * 本方法为保持对下游自定义 {@link IBaseService} 实现类的二进制兼容而提供的默认实现：
	 * 自定义实现类若需使用此能力应覆写本方法；{@code BaseMySQLService} 已提供实现。
	 * 未覆写时调用将抛出 {@link UnsupportedOperationException}。
	 *
	 * @param clazz 结果类型
	 * @param query 已完成的查询构造器
	 * @param <T> 结果类型
	 * @return 查询结果
	 * @throws NullPointerException query 为空时抛出（由覆写实现约定）
	 * @throws UnsupportedOperationException 自定义实现未覆写本方法时抛出
	 */
	default <T> List<T> findList(Class<T> clazz, ParameterBean query) {
		throw unsupportedDefaultMethod();
	}

	private static UnsupportedOperationException unsupportedDefaultMethod() {
		return new UnsupportedOperationException(
				"该方法为兼容性默认实现，自定义 IBaseService 实现类需覆写；BaseMySQLService 已提供实现");
	}

	/**
	 * @Description: 新增查询参数为 NeParamList
	 * @author: zhangwei(Mr.z).396033084@qq.com @date： 2023/03/02
	 */
	@Nullable
	public <T> T findObj(Class<T> clazz, String sql, NeParamList params);

	/**
	 * 修改Id类型为Object
	 */
	public int deleteById(Object id, Class<? extends DataModel> clazz);
	/**
	 * 	@Description: 所有字段更新
	 *	@author: zhangwei(Mr.z).396033084@qq.com
	 *	@date： 2023/05/20
	 */
	public int update(DataModel obj);
	/**
	 * 	@Description: 仅更新非NULL的变更字段
	 *	@author: zhangwei(Mr.z).396033084@qq.com
	 *	@date： 2023/05/20
	 */
	public int updateTemplate(DataModel obj);

	/**
	 * 批量全量更新（默认实现逐条调用 {@link #update(DataModel)}；{@code BaseMySQLService} 覆写为
	 * {@code JdbcTemplate.batchUpdate}）。整批失败时抛出异常，不返回「部分成功」的结果。
	 *
	 * @param datas 待更新对象集合，必须为同一实体类型
	 * @return 每条更新的影响行数
	 * @throws IllegalArgumentException 集合为空或包含非法对象时抛出
	 */
	default int[] batchUpdate(List<? extends DataModel> datas) {
		if (datas == null || datas.isEmpty()) {
			throw new IllegalArgumentException("批量更新对象集合不能为空");
		}
		int[] rows = new int[datas.size()];
		for (int i = 0; i < datas.size(); i++) {
			rows[i] = update(datas.get(i));
		}
		return rows;
	}

	/**
	 * 批量更新入口的规范命名别名，等价于 {@link #batchUpdate(List)}。
	 *
	 * @param datas 待更新对象集合
	 * @return 每条更新的影响行数
	 */
	default int[] updateBatch(List<? extends DataModel> datas) {
		return batchUpdate(datas);
	}

	/**
	 * 按主键批量删除（默认实现逐条调用 {@link #deleteById(Object, Class)}；
	 * {@code BaseMySQLService} 覆写为按 {@code ne4.orm.batch-size} 分批的 {@code IN} 语句，
	 * 开启逻辑删除且实体存在 {@code @NeStatus} 时转为状态更新）。
	 *
	 * @param ids 主键集合
	 * @param clazz 实体类型
	 * @return 总影响行数
	 * @throws IllegalArgumentException 主键集合为空或包含空主键时抛出
	 */
	default int deleteByIds(Collection<?> ids, Class<? extends DataModel> clazz) {
		if (ids == null || ids.isEmpty()) {
			throw new IllegalArgumentException("主键集合不能为空");
		}
		int total = 0;
		for (Object id : ids) {
			if (id == null) {
				throw new IllegalArgumentException("主键不能为空，无法删除");
			}
			total += deleteById(id, clazz);
		}
		return total;
	}

	/**
	 * {@link #deleteByIds(Collection, Class)} 的 {@code List} 便捷重载。
	 */
	default int deleteByIds(List<?> ids, Class<? extends DataModel> clazz) {
		return deleteByIds((Collection<?>) ids, clazz);
	}

	/**
	 * {@link #deleteByIds(Collection, Class)} 的 Class 在前的便捷重载。
	 */
	default int deleteByIds(Class<? extends DataModel> clazz, Collection<?> ids) {
		return deleteByIds(ids, clazz);
	}

	/**
	 * {@link #deleteByIds(Collection, Class)} 的 Class 在前且参数为 {@code List} 的便捷重载。
	 */
	default int deleteByIds(Class<? extends DataModel> clazz, List<?> ids) {
		return deleteByIds((Collection<?>) ids, clazz);
	}

	/**
	 * 带实体类型与排序键的 keyset（游标）分页：按 {@code sortKeys}（如 {@code "id asc"}、
	 * {@code "created desc"}）与上一页最后一行的值 {@code lastValues} 构造稳定键集条件，
	 * 多取一条判断是否还有下一页（返回 {@link Page} 的 {@code haveNext} 标记，跳过 COUNT）。
	 * 开关 {@code ne4.orm.logical-delete-enabled=true} 且实体存在 {@code @NeStatus} 时同时追加逻辑删除过滤。
	 *
	 * @param clazz 实体类型（可为 null，仅用于逻辑删除过滤）
	 * @param select 查询列部分
	 * @param sqlExceptSelect FROM 及其后部分（不能包含顶层 LIMIT 与 ORDER BY，排序由 sortKeys 生成）
	 * @param sortKeys 排序键列表，每项为 {@code "列名 [asc|desc]"}
	 * @param lastValues 上一页最后一行的排序键值；首页传 null 或空集合
	 * @param size 每页条数
	 * @param params 原查询参数
	 * @return 游标分页结果
	 */
	default Page seek(Class<? extends DataModel> clazz, String select, String sqlExceptSelect,
			List<String> sortKeys, List<Object> lastValues, int size, Object... params) {
		return SeekSupport.seek(getJdbcTemplate(), clazz, select, sqlExceptSelect, sortKeys, lastValues, size,
				params);
	}

	/**
	 * {@link #seek(Class, String, String, List, List, int, Object...)} 的无参便捷重载。
	 */
	default Page seek(Class<? extends DataModel> clazz, String select, String sqlExceptSelect,
			List<String> sortKeys, List<Object> lastValues, int size) {
		return seek(clazz, select, sqlExceptSelect, sortKeys, lastValues, size, new Object[0]);
	}

	/**
	 * 无实体类型的 keyset 分页重载。
	 */
	default Page seek(String select, String sqlExceptSelect, List<String> sortKeys, List<Object> lastValues,
			int size, Object... params) {
		return SeekSupport.seek(getJdbcTemplate(), null, select, sqlExceptSelect, sortKeys, lastValues, size, params);
	}

	/**
	 * 使用链式查询构造器的 keyset 分页重载。
	 */
	default Page seek(ParameterBean query, List<String> sortKeys, List<Object> lastValues, int size) {
		return SeekSupport.seek(getJdbcTemplate(), query, sortKeys, lastValues, size);
	}

	/**
	 * {@link #seek(String, String, List, List, int, Object...)} 的数组参数便捷重载。
	 */
	default Page seek(String select, String sqlExceptSelect, String[] sortKeys, Object[] lastValues, int size,
			Object... params) {
		return SeekSupport.seek(getJdbcTemplate(), null, select, sqlExceptSelect,
				sortKeys == null ? null : List.of(sortKeys),
				lastValues == null ? null : java.util.Arrays.asList(lastValues), size, params);
	}

	/**
	 * {@link #seek(Class, String, String, List, List, int, Object...)} 的数组参数便捷重载。
	 */
	default Page seek(Class<? extends DataModel> clazz, String select, String sqlExceptSelect, String[] sortKeys,
			Object[] lastValues, int size, Object... params) {
		return SeekSupport.seek(getJdbcTemplate(), clazz, select, sqlExceptSelect,
				sortKeys == null ? null : List.of(sortKeys),
				lastValues == null ? null : java.util.Arrays.asList(lastValues), size, params);
	}

	/**
	 * 执行全量更新，并在受影响行数不为 1 时抛出异常。
	 *
	 * @param obj 待更新对象
	 * @return 受影响行数（恒为 1）
	 * @throws IllegalArgumentException obj 为空或主键为空时抛出
	 * @throws com.tmsps.ne4springboot.exception.NEServiceException 受影响行数不为 1 时抛出
	 */
	default int updateOrThrow(DataModel obj) {
		int rows = update(obj);
		if (rows != 1) {
			throw new com.tmsps.ne4springboot.exception.NEServiceException(
					"更新失败：预期影响 1 行，实际 " + rows + " 行");
		}
		return rows;
	}

	/**
	 * 规范命名的分页查询。
	 */
	default Page paginate(int pageNumber, int pageSize, String select, String sqlExceptSelect, Object... paras) {
		return pageinate(pageNumber, pageSize, select, sqlExceptSelect, paras);
	}

	/**
	 * 规范命名的分页查询。
	 */
	default Page paginate(int pageNumber, int pageSize, String select, String sqlExceptSelect) {
		return pageinate(pageNumber, pageSize, select, sqlExceptSelect);
	}

	/**
	 * 规范命名的分页查询（带 {@link NeParamList}）。
	 */
	default Page paginate(Page page, String select, String sqlExceptSelect, NeParamList params) {
		return pageinate(page, select, sqlExceptSelect, params);
	}

	/**
	 * 规范命名的分页查询（带参数）。
	 */
	default Page paginate(Page page, String select, String sqlExceptSelect, Object... paras) {
		return pageinate(page, select, sqlExceptSelect, paras);
	}

	/**
	 * 规范命名的分页查询。
	 */
	default Page paginate(Page page, String select, String sqlExceptSelect) {
		return pageinate(page, select, sqlExceptSelect);
	}

	/**
	 * {@link #paginate(int, int, String, String, Object...)} 的旧拼写重载，已弃用。
	 *
	 * @deprecated 使用 {@link #paginate(int, int, String, String, Object...)}
	 */
	@Deprecated(forRemoval = false, since = "4.2.1.1")
	default Page pageinate(int pageNumber, int pageSize, String select, String sqlExceptSelect, Object... paras) {
		return paginate(pageNumber, pageSize, select, sqlExceptSelect, paras);
	}

	/**
	 * {@link #paginate(int, int, String, String)} 的旧拼写重载，已弃用。
	 *
	 * @deprecated 使用 {@link #paginate(int, int, String, String)}
	 */
	@Deprecated(forRemoval = false, since = "4.2.1.1")
	default Page pageinate(int pageNumber, int pageSize, String select, String sqlExceptSelect) {
		return paginate(pageNumber, pageSize, select, sqlExceptSelect);
	}

	/**
	 * 旧拼写重载，已弃用。
	 *
	 * @deprecated 使用 {@link #paginate(Page, String, String, NeParamList)}
	 */
	@Deprecated(forRemoval = false, since = "4.2.1.1")
	default Page pageinate(Page page, String select, String sqlExceptSelect, NeParamList params) {
		return paginate(page, select, sqlExceptSelect, params);
	}

	/**
	 * 旧拼写重载，已弃用。
	 *
	 * @deprecated 使用 {@link #paginate(Page, String, String, Object...)}
	 */
	@Deprecated(forRemoval = false, since = "4.2.1.1")
	default Page pageinate(Page page, String select, String sqlExceptSelect, Object... paras) {
		return paginate(page, select, sqlExceptSelect, paras);
	}

	/**
	 * 旧拼写重载，已弃用。
	 *
	 * @deprecated 使用 {@link #paginate(Page, String, String)}
	 */
	@Deprecated(forRemoval = false, since = "4.2.1.1")
	default Page pageinate(Page page, String select, String sqlExceptSelect) {
		return paginate(page, select, sqlExceptSelect);
	}

	/**
	 * 规范命名的带实体类型分页查询：开启 {@code ne4.orm.logical-delete-enabled=true} 且实体存在
	 * {@code @NeStatus} 字段时，自动在 {@code sqlExceptSelect} 顶层追加逻辑删除过滤；
	 * 开关关闭或实体无状态字段时与 {@link #paginate(Page, String, String, Object...)} 完全一致。
	 *
	 * @param clazz 实体类型（用于识别 {@code @NeStatus} 字段）
	 * @param page 分页参数
	 * @param select 查询列部分
	 * @param sqlExceptSelect FROM 及其后部分
	 * @param paras 查询参数
	 * @return 分页结果
	 */
	default Page paginate(Class<? extends DataModel> clazz, Page page, String select, String sqlExceptSelect,
			Object... paras) {
		return paginate(page, select, MySQLUtil.appendLogicalDeleteFilter(sqlExceptSelect, clazz), paras);
	}

	/**
	 * 规范命名的带实体类型与 {@link NeParamList} 分页查询。
	 */
	default Page paginate(Class<? extends DataModel> clazz, Page page, String select, String sqlExceptSelect,
			NeParamList params) {
		String endSql = NeParamTools.handleSql(sqlExceptSelect, params);
		return paginate(page, select, MySQLUtil.appendLogicalDeleteFilter(endSql, clazz), params.getParamValues());
	}

	/**
	 * 旧拼写的带实体类型分页重载，已弃用。
	 *
	 * @deprecated 使用 {@link #paginate(Class, Page, String, String, Object...)}
	 */
	@Deprecated(forRemoval = false, since = "4.2.1.1")
	default Page pageinate(Class<? extends DataModel> clazz, Page page, String select, String sqlExceptSelect,
			Object... paras) {
		return paginate(clazz, page, select, sqlExceptSelect, paras);
	}

	/**
	 * 旧拼写的带实体类型与 NeParamList 分页重载，已弃用。
	 *
	 * @deprecated 使用 {@link #paginate(Class, Page, String, String, NeParamList)}
	 */
	@Deprecated(forRemoval = false, since = "4.2.1.1")
	default Page pageinate(Class<? extends DataModel> clazz, Page page, String select, String sqlExceptSelect,
			NeParamList params) {
		return paginate(clazz, page, select, sqlExceptSelect, params);
	}

	public List<Map<String, Object>> findList(String sql, NeParamList params);

	public <T> List<T> findList(Class<T> clazz, String sql, NeParamList params);

	public <T> T queryForObject(String sql, NeParamList params, Class<T> requiredType);
}
