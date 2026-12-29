package com.tmsps.ne4springboot.orm;

import java.util.Arrays;

import lombok.extern.slf4j.Slf4j;

/**
 * SQL 日志输出：默认只输出 SQL 模板、参数个数与参数类型，不输出参数值。
 * <p>
 * 仅在显式设置系统属性/环境变量 {@value #LOG_PARAMETER_VALUES_PROPERTY}=true 时才输出参数值，
 * 用于临时排查；生产环境保持默认关闭。
 *
 * @since 4.2.0.1
 */
@Slf4j
public final class SqlLogger {

	/** 是否输出参数值开关，默认 false。 */
	public static final String LOG_PARAMETER_VALUES_PROPERTY = "ne4.sql.log-parameter-values";

	private static volatile Boolean logParameterValuesOverride;

	private SqlLogger() {
	}

	/**
	 * 当前是否允许在日志中输出参数值。优先级：静态 setter / Spring Environment 注入 > 系统属性 > 环境变量 > 默认 false。
	 */
	public static boolean isLogParameterValuesEnabled() {
		Boolean override = logParameterValuesOverride;
		if (override != null) {
			return override.booleanValue();
		}
		String value = System.getProperty(LOG_PARAMETER_VALUES_PROPERTY);
		if (value == null) {
			value = System.getenv("NE4_SQL_LOG_PARAMETER_VALUES");
		}
		return value != null && "true".equalsIgnoreCase(value.trim());
	}

	/** 静态 setter：直接指定是否输出参数值。 */
	public static void setLogParameterValues(boolean enabled) {
		logParameterValuesOverride = Boolean.valueOf(enabled);
	}

	/**
	 * 从 Spring {@link org.springframework.core.env.Environment} 读取开关；未配置时清除静态覆盖。
	 * <p>
	 * 注意：该注入由 {@code BaseMySQLService} 构造时触发；若未构造 {@code BaseMySQLService}
	 * （只用静态工具类或自定义 {@code IBaseService} 实现），{@code application.yml} 中的开关不会生效，
	 * 需改用系统属性/环境变量或显式调用 {@link #setLogParameterValues(boolean)}（阶段 2 将由自动配置补齐）。
	 */
	public static void configure(org.springframework.core.env.Environment environment) {
		if (environment == null) {
			return;
		}
		String value = environment.getProperty(LOG_PARAMETER_VALUES_PROPERTY);
		if (value == null || value.trim().isEmpty()) {
			logParameterValuesOverride = null;
		} else {
			logParameterValuesOverride = Boolean.valueOf("true".equalsIgnoreCase(value.trim()));
		}
	}

	/**
	 * 输出 SQL 模板、参数个数与参数类型；显式开启开关时才附带参数值。
	 */
	public static void debug(String action, String sql, Object[] args) {
		if (!log.isDebugEnabled()) {
			return;
		}
		if (isLogParameterValuesEnabled()) {
			log.debug("{} SQL={}, parameterCount={}, parameterValues={}", action, sql, count(args),
					Arrays.toString(args));
			return;
		}
		log.debug("{} SQL={}, parameterCount={}, parameterTypes={}", action, sql, count(args), typeNames(args));
	}

	public static void debug(String action, String sql) {
		debug(action, sql, null);
	}

	private static int count(Object[] args) {
		return args == null ? 0 : args.length;
	}

	private static String typeNames(Object[] args) {
		if (args == null || args.length == 0) {
			return "[]";
		}
		StringBuilder sb = new StringBuilder("[");
		for (int i = 0; i < args.length; i++) {
			if (i > 0) {
				sb.append(", ");
			}
			sb.append(args[i] == null ? "null" : args[i].getClass().getName());
		}
		return sb.append(']').toString();
	}
}
