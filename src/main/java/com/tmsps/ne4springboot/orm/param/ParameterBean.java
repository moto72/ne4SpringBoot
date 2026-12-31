package com.tmsps.ne4springboot.orm.param;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import cn.hutool.core.util.StrUtil;
import lombok.AccessLevel;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

/**
 *	@ClassName: ParamBean
 *	@Description: SQL参数Bean，方便做一些封装，用来代替ne4Spring的ParamBean，做一些人性化优化。
 *	@author: zhangwei(Administrator).396033084@qq.com
 *	@date： 2022/08/24
 * <p>自 4.1.1.2 起同时提供查询链式构造能力。标识符必须来自可信代码或白名单，
 * 业务值必须使用 JDBC 占位符绑定。本类型可变且不保证线程安全，应为每次查询创建新实例。</p>
 *	@Copyright: 行歌信息
 *  @since 4.1.1.2
 */
@Data
public class ParameterBean {
	/** 链式查询允许的最大单次返回记录数。 */
	public static final int MAX_LIMIT = 1_000;

	//SQL查询中涉及到的参数
	@Setter(AccessLevel.NONE)
	private NeParamList parametes = new NeParamList();
	//SQL语句中的select语句，从起始到from语句之前这一段
	@Setter(AccessLevel.NONE)
	private StringBuffer select = new StringBuffer();
	//SQL语句中from语句之后的部分。
	@Setter(AccessLevel.NONE)
	private StringBuffer from = new StringBuffer();

	@Getter(AccessLevel.NONE)
	@Setter(AccessLevel.NONE)
	@EqualsAndHashCode.Exclude
	@ToString.Exclude
	private final StringBuilder chainSQL = new StringBuilder();

	@Getter(AccessLevel.NONE)
	@Setter(AccessLevel.NONE)
	@EqualsAndHashCode.Exclude
	@ToString.Exclude
	private final List<Object> chainParameters = new ArrayList<>();

	@Getter(AccessLevel.NONE)
	@Setter(AccessLevel.NONE)
	@EqualsAndHashCode.Exclude
	@ToString.Exclude
	private QueryPhase phase;

	/**
	 * 创建查询构造器。
	 *
	 * @param selectExpression 不包含 SELECT 关键字的可信字段或聚合表达式
	 * @return 新构造器
	 * @throws IllegalArgumentException 表达式为空时抛出
	 */
	public static ParameterBean select(String selectExpression) {
		ParameterBean query = new ParameterBean();
		query.chainSQL.append("SELECT ").append(requireFragment("select", selectExpression));
		query.phase = QueryPhase.SELECT;
		return query;
	}

	/**
	 * 创建查询全部字段的构造器，仅用于明确需要全部字段的兼容场景。
	 *
	 * @return 新构造器
	 */
	public static ParameterBean selectAll() {
		return select("*");
	}

	/**
	 * 追加 FROM。
	 *
	 * @param fromExpression 不包含 FROM 关键字的可信表达式
	 * @return 当前构造器
	 * @throws IllegalArgumentException 表达式为空时抛出
	 * @throws IllegalStateException 调用顺序错误或重复调用时抛出
	 */
	public ParameterBean from(String fromExpression) {
		requirePhase("from", QueryPhase.SELECT);
		appendClause("FROM", requireFragment("from", fromExpression));
		phase = QueryPhase.FROM;
		return this;
	}

	/**
	 * 追加无绑定参数的 JOIN。
	 *
	 * @param joinExpression 可信连接表达式，可包含 JOIN 类型关键字
	 * @return 当前构造器
	 */
	public ParameterBean join(String joinExpression) {
		return join(joinExpression, new Object[0]);
	}

	/**
	 * 追加 JOIN 及其绑定参数。
	 *
	 * @param joinExpression 可信连接表达式，未指定 JOIN 类型时自动使用 JOIN
	 * @param parameters 按占位符顺序排列的 JDBC 参数
	 * @return 当前构造器
	 * @throws IllegalArgumentException 片段为空或占位符数量不匹配时抛出
	 * @throws IllegalStateException 调用阶段不允许 JOIN 时抛出
	 */
	public ParameterBean join(String joinExpression, Object... parameters) {
		requirePhase("join", QueryPhase.FROM, QueryPhase.JOIN);
		String expression = requireFragment("join", joinExpression);
		validateParameters("join", expression, parameters);
		chainSQL.append(StrUtil.SPACE);
		if (!startsWithJoinKeyword(expression)) {
			chainSQL.append("JOIN ");
		}
		chainSQL.append(expression);
		addParameters(parameters);
		phase = QueryPhase.JOIN;
		return this;
	}

	/**
	 * 追加首个查询条件。
	 *
	 * @param condition 不包含 WHERE 关键字的条件
	 * @param parameters 按占位符顺序排列的 JDBC 参数，允许显式 null
	 * @return 当前构造器
	 * @throws IllegalArgumentException 条件为空或占位符数量不匹配时抛出
	 * @throws IllegalStateException 尚未调用 FROM 或重复调用时抛出
	 */
	public ParameterBean where(String condition, Object... parameters) {
		requirePhase("where", QueryPhase.FROM, QueryPhase.JOIN);
		appendParameterizedClause("where", "WHERE", condition, parameters);
		phase = QueryPhase.WHERE;
		return this;
	}

	/**
	 * 按显式布尔值决定是否追加首个条件。
	 *
	 * @param include 是否追加
	 * @param condition 查询条件
	 * @param parameters JDBC 参数
	 * @return 当前构造器
	 */
	public ParameterBean whereIf(boolean include, String condition, Object... parameters) {
		return include ? where(condition, parameters) : this;
	}

	/**
	 * 使用 AND 追加查询条件。
	 *
	 * @param condition 不包含 AND 关键字的条件
	 * @param parameters JDBC 参数
	 * @return 当前构造器
	 * @throws IllegalArgumentException 条件为空或占位符数量不匹配时抛出
	 * @throws IllegalStateException 尚未存在 WHERE 条件时抛出
	 */
	public ParameterBean and(String condition, Object... parameters) {
		requirePhase("and", QueryPhase.WHERE);
		appendParameterizedClause("and", "AND", condition, parameters);
		return this;
	}

	/**
	 * 按显式布尔值决定是否使用 AND 追加条件。
	 *
	 * @param include 是否追加
	 * @param condition 查询条件
	 * @param parameters JDBC 参数
	 * @return 当前构造器
	 */
	public ParameterBean andIf(boolean include, String condition, Object... parameters) {
		return include ? and(condition, parameters) : this;
	}

	/**
	 * 使用 OR 追加查询条件，复杂优先级由调用方用括号明确。
	 *
	 * @param condition 不包含 OR 关键字的条件
	 * @param parameters JDBC 参数
	 * @return 当前构造器
	 * @throws IllegalArgumentException 条件为空或占位符数量不匹配时抛出
	 * @throws IllegalStateException 尚未存在 WHERE 条件时抛出
	 */
	public ParameterBean or(String condition, Object... parameters) {
		requirePhase("or", QueryPhase.WHERE);
		appendParameterizedClause("or", "OR", condition, parameters);
		return this;
	}

	/**
	 * 按显式布尔值决定是否使用 OR 追加条件。
	 *
	 * @param include 是否追加
	 * @param condition 查询条件
	 * @param parameters JDBC 参数
	 * @return 当前构造器
	 */
	public ParameterBean orIf(boolean include, String condition, Object... parameters) {
		return include ? or(condition, parameters) : this;
	}

	/**
	 * 追加可信排序表达式；客户端排序值必须先映射到服务端白名单。
	 *
	 * @param orderExpression 不包含 ORDER BY 关键字的排序表达式
	 * @return 当前构造器
	 * @throws IllegalArgumentException 表达式为空时抛出
	 * @throws IllegalStateException 调用阶段非法或重复调用时抛出
	 */
	public ParameterBean orderBy(String orderExpression) {
		requirePhase("orderBy", QueryPhase.FROM, QueryPhase.JOIN, QueryPhase.WHERE);
		appendClause("ORDER BY", requireFragment("orderBy", orderExpression));
		phase = QueryPhase.ORDER_BY;
		return this;
	}

	/**
	 * 追加 MySQL 风格 LIMIT。
	 *
	 * @param limit 返回记录数，范围为 1 至 {@link #MAX_LIMIT}
	 * @return 当前构造器
	 * @throws IllegalArgumentException limit 越界时抛出
	 * @throws IllegalStateException 调用阶段非法或重复调用时抛出
	 */
	public ParameterBean limit(int limit) {
		requirePhase("limit", QueryPhase.FROM, QueryPhase.JOIN, QueryPhase.WHERE, QueryPhase.ORDER_BY);
		if (limit <= 0 || limit > MAX_LIMIT) {
			throw new IllegalArgumentException("limit must be between 1 and " + MAX_LIMIT);
		}
		appendClause("LIMIT", Integer.toString(limit));
		phase = QueryPhase.LIMIT;
		return this;
	}

	/**
	 * 在 LIMIT 后追加 MySQL 风格 OFFSET。
	 *
	 * @param offset 跳过记录数，必须非负
	 * @return 当前构造器
	 * @throws IllegalArgumentException offset 为负时抛出
	 * @throws IllegalStateException 尚未调用 LIMIT 或重复调用时抛出
	 */
	public ParameterBean offset(long offset) {
		requirePhase("offset", QueryPhase.LIMIT);
		if (offset < 0) {
			throw new IllegalArgumentException("offset must be greater than or equal to 0");
		}
		appendClause("OFFSET", Long.toString(offset));
		phase = QueryPhase.OFFSET;
		return this;
	}

	/**
	 * 返回绑定参数的不可修改副本。
	 *
	 * @return 按 SQL 占位符顺序排列的参数
	 */
	public List<Object> getParameters() {
		if (phase != null) {
			requireNoLegacyParameters("getParameters");
			return Collections.unmodifiableList(new ArrayList<>(chainParameters));
		}
		List<Object> copy = new ArrayList<>(List.of(parametes.getParamValues()));
		return Collections.unmodifiableList(copy);
	}

	/**
	 * 返回绑定参数数组副本。
	 *
	 * @return 按 SQL 占位符顺序排列的参数数组
	 */
	public Object[] getParameterValues() {
		if (phase == null) {
			return parametes.getParamValues();
		}
		requireNoLegacyParameters("getParameterValues");
		return chainParameters.toArray();
	}

	/**
	 * 返回旧动态参数容器。
	 *
	 * @return 旧 API 使用的参数容器
	 * @deprecated 新查询使用 {@link #getParameters()}；不早于 4.1.1.3 移除
	 */
	@Deprecated(forRemoval = false, since = "4.1.1.2")
	public NeParamList getParametes() {
		requireLegacyMode("getParametes", "where(...)/and(...)/whereIf(...)/andIf(...) 与 getParameters()");
		return parametes;
	}

	/**
	 * 为保持二进制兼容保留的旧属性 setter（原 Lombok 生成的 {@code setParametes(NeParamList)}）。
	 * <p>
	 * 链式模式下禁止使用（抛 {@link IllegalStateException}）；请迁移到
	 * {@code where(...)}/{@code and(...)}/{@code whereIf(...)}/{@code andIf(...)}
	 * 显式绑定条件与参数，或使用 {@code ParameterBean.select(...).from(...)} 构造查询。
	 *
	 * @param parametes 旧动态参数容器
	 */
	public void setParametes(NeParamList parametes) {
		requireLegacyMode("setParametes", "where(...)/and(...)/whereIf(...)/andIf(...) 与 getParameters()");
		this.parametes = parametes;
	}

	/**
	 * 为保持二进制兼容保留的旧属性 setter（原 Lombok 生成的 {@code setSelect(StringBuffer)}）。
	 * <p>
	 * 链式模式下禁止使用（抛 {@link IllegalStateException}）；请迁移到
	 * {@code ParameterBean.select(...).from(...)} 构造查询。
	 *
	 * @param select 旧 API 的 SELECT 语句缓冲区
	 */
	public void setSelect(StringBuffer select) {
		requireLegacyMode("setSelect", "ParameterBean.select(...) + from(...) 构造查询");
		this.select = select;
	}

	/**
	 * 为保持二进制兼容保留的旧属性 setter（原 Lombok 生成的 {@code setFrom(StringBuffer)}）。
	 * <p>
	 * 链式模式下禁止使用（抛 {@link IllegalStateException}）；请迁移到
	 * {@code ParameterBean.select(...).from(...)} 构造查询。
	 *
	 * @param from 旧 API 的 FROM 语句缓冲区
	 */
	public void setFrom(StringBuffer from) {
		requireLegacyMode("setFrom", "from(...) 追加 FROM 子句");
		this.from = from;
	}
	
	/**
	 * 	@Description: SQL语句中select语句添加，一般为数据库命令的起始部分
	 *	@author: zhangwei(Administrator).396033084@qq.com
	 *	@date： 2022/08/24
	 *  @deprecated 使用 {@link #select(String)}；不早于 4.1.1.3 移除
	 */
	@Deprecated(forRemoval = false, since = "4.1.1.2")
	public void selectSQL(String selectSQL) {
		requireLegacyMode("selectSQL", "ParameterBean.select(...) + from(...) 构造查询");
		this.select.append(selectSQL.trim());
	}
	
	/**
	 * 	@Description: SQL语句的from语句部分
	 *	@author: zhangwei(Administrator).396033084@qq.com
	 *	@date： 2022/08/24
	 *  @deprecated 使用 {@link #from(String)}；不早于 4.1.1.3 移除
	 */
	@Deprecated(forRemoval = false, since = "4.1.1.2")
	public void fromSQL(String fromSQL) {
		requireLegacyMode("fromSQL", "from(...) 追加 FROM 子句");
		this.from.append(StrUtil.SPACE).append(fromSQL.trim());
	}
	
	/**
	 * 	@Description: 继续追加SQL语句，正常情况下SQL语句追加在from语句之后
	 *	@author: zhangwei(Administrator).396033084@qq.com
	 *	@date： 2022/08/24
	 *  @deprecated 使用对应的链式子句方法；不早于 4.1.1.3 移除
	 */
	@Deprecated(forRemoval = false, since = "4.1.1.2")
	public void sqlAppend(String appendSQL) {
		requireLegacyMode("sqlAppend", "where(...)/and(...)/or(...) 追加条件");
		if(StrUtil.isNotBlank(appendSQL)) {
			this.fromSQL(appendSQL);
		}
	}
	
	/**
	 * 	@Description: SQL语句追加查询参数部分
	 *	@author: zhangwei(Administrator).396033084@qq.com
	 *	@date： 2022/08/24
	 *  @deprecated 使用 {@link #where(String, Object...)} 或 {@link #and(String, Object...)}；不早于 4.1.1.3 移除
	 */
	@Deprecated(forRemoval = false, since = "4.1.1.2")
	public void sqlParameterAppend(String appendSQL, String parameter) {
		requireLegacyMode("sqlParameterAppend", "whereIf(...)/andIf(...) 或 where(...)/and(...) 显式绑定参数");
		if(StrUtil.isNotBlank(parameter)) {
			this.fromSQL(appendSQL);
			this.parametes.add(parameter);
		}
	}
	
	/**
	 * 	@Description: 多个参数语句添加，减少了代码行数，但不如单个参数语句添加更友好
	 *	@author: zhangwei(Administrator).396033084@qq.com
	 *	@date： 2022/08/24
	 *  @deprecated 使用链式条件方法；不早于 4.1.1.3 移除
	 */
	@Deprecated(forRemoval = false, since = "4.1.1.2")
	public void sqlParametersAppend(String appendSQL, String... parameters) {
		requireLegacyMode("sqlParametersAppend", "whereIf(...)/andIf(...) 或 where(...)/and(...) 显式绑定参数");
		if (StrUtil.isAllNotBlank(parameters)) {
			this.fromSQL(appendSQL);
			this.parametes.add(parameters);
		}
	}
	
	/**
	 * 按旧版非空字符串语义追加模糊查询参数。
	 *
	 * @param appendSQL SQL 片段
	 * @param parameter 参数
	 * @deprecated 在链式条件中显式绑定带通配符的值；不早于 4.1.1.3 移除
	 */
	@Deprecated(forRemoval = false, since = "4.1.1.2")
	public void sqlAppendLike(String appendSQL, String parameter) {
		requireLegacyMode("sqlAppendLike", "whereIf(...)/andIf(...) 显式绑定带通配符的参数值");
		if(StrUtil.isNotBlank(parameter)) {
			this.fromSQL(appendSQL);
			this.parametes.addLike(parameter);
		}
	}
	
	/**
	 * 	@Description: 一条语句增加多条Like
	 *	@author: zhangwei(Mr.z).396033084@qq.com
	 *	@date： 2023/04/22
	 *  @deprecated 在链式条件中显式绑定带通配符的值；不早于 4.1.1.3 移除
	 */
	@Deprecated(forRemoval = false, since = "4.1.1.2")
	public void sqlAppendMoreLike(String appendSQL, String... parameters) {
		requireLegacyMode("sqlAppendMoreLike", "whereIf(...)/andIf(...) 显式绑定带通配符的参数值");
		if (StrUtil.isAllNotBlank(parameters)) {
			this.fromSQL(appendSQL);
			for (String parameter : parameters) {
				this.parametes.addLike(parameter);
			}
		}
	}
	
	/**
	 * 	@Description: 返回完整的SQL语句
	 *	@author: zhangwei(Administrator).396033084@qq.com
	 *	@date： 2022/08/24
	 * @return 链式查询返回构造中的完整 SQL；旧 API 返回 select 与 from 拼接结果
	 * @throws IllegalStateException 链式查询只完成 SELECT、尚未追加 FROM 时抛出
	 */
	public String getSQL() {
		if (phase != null) {
			if (phase == QueryPhase.SELECT) {
				throw new IllegalStateException("query is incomplete: FROM is required after SELECT");
			}
			return chainSQL.toString();
		}
		return select.toString().concat(from.toString());
	}
	
	/**
	 * 	@Description: 返回select语句部分
	 *	@author: zhangwei(Administrator).396033084@qq.com
	 *	@date： 2022/08/24
	 *  @deprecated 链式查询使用 {@link #getSQL()}；不早于 4.1.1.3 移除
	 */
	@Deprecated(forRemoval = false, since = "4.1.1.2")
	public String getSelectSQL() {
		return select.toString();
	}  
	
	/**
	 * 	@Description: 返回from语句部分
	 *	@author: zhangwei(Administrator).396033084@qq.com
	 *	@date： 2022/08/24
	 *  @deprecated 链式查询使用 {@link #getSQL()}；不早于 4.1.1.3 移除
	 */
	@Deprecated(forRemoval = false, since = "4.1.1.2")
	public String getFromSQL() {
		return from.toString();
	}

	/**
	 * 仅输出 SQL 模板和参数数量，避免敏感参数进入日志。
	 */
	@Override
	public String toString() {
		String template = phase == QueryPhase.SELECT ? chainSQL.toString() : getSQL();
		return "ParameterBean{sql='" + template + "', parameterCount=" + getParameterValues().length + '}';
	}

	private void requireLegacyMode(String method, String alternative) {
		if (phase != null) {
			throw new IllegalStateException(method + " 不能在链式查询中使用，请改用 " + alternative);
		}
	}

	/**
	 * 链式模式下若旧 NeParamList 容器中存在参数，说明有写入会被静默忽略，直接抛异常提示迁移。
	 */
	private void requireNoLegacyParameters(String method) {
		if (parametes != null && !parametes.getParamList().isEmpty()) {
			throw new IllegalStateException(method + " 检测到链式查询中写入了 NeParamList 参数容器，这些参数不会生效；"
					+ "请改用 where(...)/and(...)/whereIf(...)/andIf(...) 绑定参数");
		}
	}

	private void appendParameterizedClause(String method, String keyword, String fragment, Object[] values) {
		String expression = requireFragment(method, fragment);
		validateParameters(method, expression, values);
		appendClause(keyword, expression);
		addParameters(values);
	}

	private void appendClause(String keyword, String expression) {
		chainSQL.append(StrUtil.SPACE).append(keyword).append(StrUtil.SPACE).append(expression);
	}

	private void addParameters(Object[] values) {
		if (values != null) {
			Collections.addAll(chainParameters, values);
		}
	}

	private void validateParameters(String method, String fragment, Object[] values) {
		int placeholderCount = countPlaceholders(fragment);
		int parameterCount = values == null ? 0 : values.length;
		if (placeholderCount != parameterCount) {
			throw new IllegalArgumentException(method + " placeholder count " + placeholderCount
					+ " does not match parameter count " + parameterCount);
		}
	}

	private void requirePhase(String method, QueryPhase... allowedPhases) {
		for (QueryPhase allowedPhase : allowedPhases) {
			if (phase == allowedPhase) {
				return;
			}
		}
		throw new IllegalStateException(method + " is not allowed in phase "
				+ (phase == null ? "LEGACY" : phase) + "; allowed phases: " + List.of(allowedPhases));
	}

	private static String requireFragment(String method, String fragment) {
		if (StrUtil.isBlank(fragment)) {
			throw new IllegalArgumentException(method + " SQL fragment must not be blank");
		}
		return fragment.trim();
	}

	private static boolean startsWithJoinKeyword(String expression) {
		String normalized = expression.toUpperCase(Locale.ROOT);
		return normalized.startsWith("JOIN ") || normalized.startsWith("INNER JOIN ")
				|| normalized.startsWith("LEFT JOIN ") || normalized.startsWith("LEFT OUTER JOIN ")
				|| normalized.startsWith("RIGHT JOIN ") || normalized.startsWith("RIGHT OUTER JOIN ")
				|| normalized.startsWith("FULL JOIN ") || normalized.startsWith("FULL OUTER JOIN ")
				|| normalized.startsWith("CROSS JOIN ");
	}

	/** 统计 JDBC 占位符，忽略引号、反引号和 SQL 注释中的问号。 */
	private static int countPlaceholders(String fragment) {
		int count = 0;
		ScanState state = ScanState.NORMAL;
		for (int index = 0; index < fragment.length(); index++) {
			char current = fragment.charAt(index);
			char next = index + 1 < fragment.length() ? fragment.charAt(index + 1) : '\0';
			switch (state) {
				case NORMAL -> {
					if (current == '\'') {
						state = ScanState.SINGLE_QUOTE;
					} else if (current == '"') {
						state = ScanState.DOUBLE_QUOTE;
					} else if (current == '`') {
						state = ScanState.BACKTICK;
					} else if (current == '-' && next == '-') {
						state = ScanState.LINE_COMMENT;
						index++;
					} else if (current == '#') {
						state = ScanState.LINE_COMMENT;
					} else if (current == '/' && next == '*') {
						state = ScanState.BLOCK_COMMENT;
						index++;
					} else if (current == '?') {
						count++;
					}
				}
				case SINGLE_QUOTE -> {
					if (current == '\\') {
						index++;
					} else if (current == '\'' && next == '\'') {
						index++;
					} else if (current == '\'') {
						state = ScanState.NORMAL;
					}
				}
				case DOUBLE_QUOTE -> {
					if (current == '\\') {
						index++;
					} else if (current == '"' && next == '"') {
						index++;
					} else if (current == '"') {
						state = ScanState.NORMAL;
					}
				}
				case BACKTICK -> {
					if (current == '`' && next == '`') {
						index++;
					} else if (current == '`') {
						state = ScanState.NORMAL;
					}
				}
				case LINE_COMMENT -> {
					if (current == '\r' || current == '\n') {
						state = ScanState.NORMAL;
					}
				}
				case BLOCK_COMMENT -> {
					if (current == '*' && next == '/') {
						state = ScanState.NORMAL;
						index++;
					}
				}
			}
		}
		return count;
	}

	private enum QueryPhase {
		SELECT, FROM, JOIN, WHERE, ORDER_BY, LIMIT, OFFSET
	}

	private enum ScanState {
		NORMAL, SINGLE_QUOTE, DOUBLE_QUOTE, BACKTICK, LINE_COMMENT, BLOCK_COMMENT
	}
}
