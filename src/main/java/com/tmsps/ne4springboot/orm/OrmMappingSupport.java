package com.tmsps.ne4springboot.orm;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.sql.Date;
import java.sql.Time;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.Map;

import org.springframework.core.convert.ConversionException;
import org.springframework.core.convert.support.DefaultConversionService;
import org.springframework.core.env.Environment;

import lombok.extern.slf4j.Slf4j;

/**
 * ORM 映射支撑：严格模式开关、列名归一化匹配、赋值前类型转换与告警输出。
 * <p>
 * 开关 {@value #STRICT_MAPPING_PROPERTY} 默认为 {@code true}（严格：映射失败抛
 * {@code NeMappingException}）；设为 {@code false} 时降级为输出 WARN 并跳过失败字段。
 * 日志与异常信息只包含类名、字段名与类型名，不包含字段值。
 *
 * @since 4.2.0.1
 */
@Slf4j
public final class OrmMappingSupport {

	/** 映射失败行为开关：true（默认）抛异常，false 仅 WARN。 */
	public static final String STRICT_MAPPING_PROPERTY = "ne4.orm.strict-mapping";

	/** 继承字段映射开关：true（默认）沿继承链收集父类字段，false 仅映射当前类声明字段。 */
	public static final String INHERITED_FIELDS_PROPERTY = "ne4.orm.inherited-fields";

	/** 写操作参数校验开关：true（默认）非法参数抛 IllegalArgumentException，false 退回旧返回值并 WARN。 */
	public static final String STRICT_ARGUMENTS_PROPERTY = "ne4.orm.strict-arguments";

	/** 安全分页开关：false（默认）保持旧行为；true 时启用 COUNT 子查询包装、ORDER BY 剥离与页大小上限。 */
	public static final String SAFE_PAGING_PROPERTY = "ne4.orm.safe-paging";

	/** 安全分页单页最大记录数，默认 1000；仅 safe-paging=true 时生效。 */
	public static final String MAX_PAGE_SIZE_PROPERTY = "ne4.orm.max-page-size";

	/** 批量写入/删除的分批大小，默认 500。 */
	public static final String BATCH_SIZE_PROPERTY = "ne4.orm.batch-size";

	/** @Permissions 权限校验开关，默认 false。 */
	public static final String PERMISSIONS_ENABLED_PROPERTY = "ne4.security.permissions-enabled";

	/** @NeTokenCheck 防重复提交开关，默认 false。 */
	public static final String TOKEN_CHECK_ENABLED_PROPERTY = "ne4.web.token-check-enabled";

	/** @NeVersion 乐观锁开关，默认 false。 */
	public static final String OPTIMISTIC_LOCK_PROPERTY = "ne4.orm.optimistic-lock-enabled";

	/** @NeStatus 逻辑删除开关，默认 false。 */
	public static final String LOGICAL_DELETE_PROPERTY = "ne4.orm.logical-delete-enabled";

	/** @Uniqueness 唯一性校验开关，默认 false。 */
	public static final String UNIQUENESS_PROPERTY = "ne4.orm.uniqueness-enabled";

	private static final int DEFAULT_MAX_PAGE_SIZE = 1000;
	private static final int DEFAULT_BATCH_SIZE = 500;

	private static final org.springframework.core.convert.ConversionService CONVERSION_SERVICE = DefaultConversionService
			.getSharedInstance();

	private static volatile Boolean strictMappingOverride;
	private static volatile Boolean inheritedFieldsOverride;
	private static volatile Boolean strictArgumentsOverride;
	private static volatile Boolean safePagingOverride;
	private static volatile Integer maxPageSizeOverride;
	private static volatile Integer batchSizeOverride;
	private static volatile Boolean permissionsEnabledOverride;
	private static volatile Boolean tokenCheckEnabledOverride;
	private static volatile Boolean optimisticLockOverride;
	private static volatile Boolean logicalDeleteOverride;
	private static volatile Boolean uniquenessOverride;

	private OrmMappingSupport() {
	}

	/**
	 * 当前是否启用严格映射模式。优先级：静态 setter / Spring Environment 注入 > 系统属性 > 环境变量 > 默认 true。
	 */
	public static boolean isStrictMapping() {
		Boolean override = strictMappingOverride;
		if (override != null) {
			return override.booleanValue();
		}
		return readBoolean(STRICT_MAPPING_PROPERTY, "NE4_ORM_STRICT_MAPPING", true);
	}

	/**
	 * 当前是否把父类继承字段纳入映射。优先级同 {@link #isStrictMapping()}，默认启用。
	 */
	public static boolean isInheritedFieldsEnabled() {
		Boolean override = inheritedFieldsOverride;
		if (override != null) {
			return override.booleanValue();
		}
		return readBoolean(INHERITED_FIELDS_PROPERTY, "NE4_ORM_INHERITED_FIELDS", true);
	}

	/**
	 * 当前写操作是否严格校验参数。优先级同 {@link #isStrictMapping()}，默认严格。
	 */
	public static boolean isStrictArguments() {
		Boolean override = strictArgumentsOverride;
		if (override != null) {
			return override.booleanValue();
		}
		return readBoolean(STRICT_ARGUMENTS_PROPERTY, "NE4_ORM_STRICT_ARGUMENTS", true);
	}

	/** 静态 setter：直接指定严格映射开关（由 Spring 配置等外部入口注入时使用）。 */
	public static void setStrictMapping(boolean enabled) {
		strictMappingOverride = Boolean.valueOf(enabled);
	}

	/** 静态 setter：直接指定继承字段映射开关；切换时失效实体元数据缓存。 */
	public static void setInheritedFields(boolean enabled) {
		inheritedFieldsOverride = Boolean.valueOf(enabled);
		EntityMetadataCache.clear();
	}

	/** 静态 setter：直接指定写操作参数校验开关。 */
	public static void setStrictArguments(boolean enabled) {
		strictArgumentsOverride = Boolean.valueOf(enabled);
	}

	/**
	 * 当前是否启用安全分页。优先级同 {@link #isStrictMapping()}，默认 false（关闭时与旧行为逐字节一致）。
	 */
	public static boolean isSafePaging() {
		Boolean override = safePagingOverride;
		if (override != null) {
			return override.booleanValue();
		}
		return readBoolean(SAFE_PAGING_PROPERTY, "NE4_ORM_SAFE_PAGING", false);
	}

	/**
	 * 安全分页单页最大记录数。优先级同 {@link #isStrictMapping()}，默认 1000。
	 */
	public static int getMaxPageSize() {
		Integer override = maxPageSizeOverride;
		if (override != null) {
			return override.intValue();
		}
		String value = System.getProperty(MAX_PAGE_SIZE_PROPERTY);
		if (value == null) {
			value = System.getenv("NE4_ORM_MAX_PAGE_SIZE");
		}
		if (value == null || value.trim().isEmpty()) {
			return DEFAULT_MAX_PAGE_SIZE;
		}
		try {
			return Integer.parseInt(value.trim());
		} catch (NumberFormatException e) {
			return DEFAULT_MAX_PAGE_SIZE;
		}
	}

	/** 静态 setter：直接指定安全分页开关。 */
	public static void setSafePaging(boolean enabled) {
		safePagingOverride = Boolean.valueOf(enabled);
	}

	/** 静态 setter：直接指定安全分页单页最大记录数。 */
	public static void setMaxPageSize(int maxPageSize) {
		maxPageSizeOverride = Integer.valueOf(maxPageSize);
	}

	/**
	 * 批量写入/删除的分批大小。优先级同 {@link #isStrictMapping()}，默认 500；非正数回退默认值。
	 */
	public static int getBatchSize() {
		Integer override = batchSizeOverride;
		if (override != null) {
			return override.intValue() > 0 ? override.intValue() : DEFAULT_BATCH_SIZE;
		}
		String value = System.getProperty(BATCH_SIZE_PROPERTY);
		if (value == null) {
			value = System.getenv("NE4_ORM_BATCH_SIZE");
		}
		if (value == null || value.trim().isEmpty()) {
			return DEFAULT_BATCH_SIZE;
		}
		try {
			int parsed = Integer.parseInt(value.trim());
			return parsed > 0 ? parsed : DEFAULT_BATCH_SIZE;
		} catch (NumberFormatException e) {
			return DEFAULT_BATCH_SIZE;
		}
	}

	/** 静态 setter：直接指定批量大小。 */
	public static void setBatchSize(int batchSize) {
		batchSizeOverride = Integer.valueOf(batchSize);
	}

	/** 当前是否启用 @Permissions 权限校验（默认 false）。 */
	public static boolean isPermissionsEnabled() {
		Boolean override = permissionsEnabledOverride;
		if (override != null) {
			return override.booleanValue();
		}
		return readBoolean(PERMISSIONS_ENABLED_PROPERTY, "NE4_SECURITY_PERMISSIONS_ENABLED", false);
	}

	/** 当前是否启用 @NeTokenCheck 防重复提交（默认 false）。 */
	public static boolean isTokenCheckEnabled() {
		Boolean override = tokenCheckEnabledOverride;
		if (override != null) {
			return override.booleanValue();
		}
		return readBoolean(TOKEN_CHECK_ENABLED_PROPERTY, "NE4_WEB_TOKEN_CHECK_ENABLED", false);
	}

	/** 当前是否启用 @NeVersion 乐观锁（默认 false）。 */
	public static boolean isOptimisticLockEnabled() {
		Boolean override = optimisticLockOverride;
		if (override != null) {
			return override.booleanValue();
		}
		return readBoolean(OPTIMISTIC_LOCK_PROPERTY, "NE4_ORM_OPTIMISTIC_LOCK_ENABLED", false);
	}

	/** 当前是否启用 @NeStatus 逻辑删除（默认 false）。 */
	public static boolean isLogicalDeleteEnabled() {
		Boolean override = logicalDeleteOverride;
		if (override != null) {
			return override.booleanValue();
		}
		return readBoolean(LOGICAL_DELETE_PROPERTY, "NE4_ORM_LOGICAL_DELETE_ENABLED", false);
	}

	/** 当前是否启用 @Uniqueness 唯一性校验（默认 false）。 */
	public static boolean isUniquenessEnabled() {
		Boolean override = uniquenessOverride;
		if (override != null) {
			return override.booleanValue();
		}
		return readBoolean(UNIQUENESS_PROPERTY, "NE4_ORM_UNIQUENESS_ENABLED", false);
	}

	public static void setPermissionsEnabled(boolean enabled) {
		permissionsEnabledOverride = Boolean.valueOf(enabled);
	}

	public static void setTokenCheckEnabled(boolean enabled) {
		tokenCheckEnabledOverride = Boolean.valueOf(enabled);
	}

	public static void setOptimisticLockEnabled(boolean enabled) {
		optimisticLockOverride = Boolean.valueOf(enabled);
	}

	public static void setLogicalDeleteEnabled(boolean enabled) {
		logicalDeleteOverride = Boolean.valueOf(enabled);
	}

	public static void setUniquenessEnabled(boolean enabled) {
		uniquenessOverride = Boolean.valueOf(enabled);
	}

	/**
	 * 从 Spring {@link Environment} 读取 {@code ne4.orm.*} 开关；未配置的键清除静态覆盖，
	 * 回退到系统属性/环境变量/默认值。
	 * <p>
	 * 注意：该注入由 {@code BaseMySQLService} 构造时触发；若项目只用静态工具类或自定义
	 * {@code IBaseService} 实现，未构造 {@code BaseMySQLService} 时 {@code application.yml} 中的开关不会生效，
	 * 需改用系统属性/环境变量，或显式调用静态 setter（阶段 2 将由自动配置补齐）。
	 */
	public static void configure(Environment environment) {
		if (environment == null) {
			return;
		}
		strictMappingOverride = parseBoolean(environment.getProperty(STRICT_MAPPING_PROPERTY));
		inheritedFieldsOverride = parseBoolean(environment.getProperty(INHERITED_FIELDS_PROPERTY));
		strictArgumentsOverride = parseBoolean(environment.getProperty(STRICT_ARGUMENTS_PROPERTY));
		safePagingOverride = parseBoolean(environment.getProperty(SAFE_PAGING_PROPERTY));
		maxPageSizeOverride = parseInteger(environment.getProperty(MAX_PAGE_SIZE_PROPERTY));
		batchSizeOverride = parseInteger(environment.getProperty(BATCH_SIZE_PROPERTY));
		permissionsEnabledOverride = parseBoolean(environment.getProperty(PERMISSIONS_ENABLED_PROPERTY));
		tokenCheckEnabledOverride = parseBoolean(environment.getProperty(TOKEN_CHECK_ENABLED_PROPERTY));
		optimisticLockOverride = parseBoolean(environment.getProperty(OPTIMISTIC_LOCK_PROPERTY));
		logicalDeleteOverride = parseBoolean(environment.getProperty(LOGICAL_DELETE_PROPERTY));
		uniquenessOverride = parseBoolean(environment.getProperty(UNIQUENESS_PROPERTY));
		// 继承开关可能变化：失效缓存；元数据键同时包含开关状态，即使走系统属性也会命中正确状态
		EntityMetadataCache.clear();
	}

	private static Boolean parseBoolean(String value) {
		if (value == null || value.trim().isEmpty()) {
			return null;
		}
		return Boolean.valueOf(!"false".equalsIgnoreCase(value.trim()));
	}

	private static Integer parseInteger(String value) {
		if (value == null || value.trim().isEmpty()) {
			return null;
		}
		try {
			return Integer.valueOf(value.trim());
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static boolean readBoolean(String property, String envName, boolean defaultValue) {
		String value = System.getProperty(property);
		if (value == null) {
			value = System.getenv(envName);
		}
		if (value == null || value.trim().isEmpty()) {
			return defaultValue;
		}
		return !"false".equalsIgnoreCase(value.trim());
	}

	/**
	 * 列名/字段名归一化：忽略大小写、下划线与连字符，用于下划线与驼峰兼容匹配。
	 */
	public static String normalizeColumnKey(String name) {
		if (name == null) {
			return "";
		}
		StringBuilder sb = new StringBuilder(name.length());
		for (int i = 0; i < name.length(); i++) {
			char c = name.charAt(i);
			if (c == '_' || c == '-' || Character.isWhitespace(c)) {
				continue;
			}
			sb.append(Character.toLowerCase(c));
		}
		return sb.toString();
	}

	/**
	 * 将结果集/Map 的键归一化为查找表；同一归一化键以先出现者为准。
	 */
	public static Map<String, Object> normalizeLookup(Map<String, Object> source) {
		Map<String, Object> normalized = new HashMap<String, Object>();
		if (source != null) {
			for (Map.Entry<String, Object> entry : source.entrySet()) {
				if (entry.getKey() == null) {
					continue;
				}
				normalized.putIfAbsent(normalizeColumnKey(entry.getKey()), entry.getValue());
			}
		}
		return normalized;
	}

	/**
	 * 赋值前类型转换。失败抛出 IllegalArgumentException，信息不含具体值。
	 */
	public static Object convert(Object value, Class<?> targetType) {
		if (value == null) {
			return null;
		}
		Class<?> boxed = wrap(targetType);
		if (boxed.isInstance(value)) {
			return value;
		}
		if (boxed == String.class) {
			return String.valueOf(value);
		}
		if (value instanceof Number number) {
			if (boxed == Boolean.class) {
				// TINYINT(1) 等数值列：仅接受 0/1，其余数值视为不可无损转换
				BigInteger exact = exactInteger(number);
				if (BigInteger.ZERO.equals(exact)) {
					return Boolean.FALSE;
				}
				if (BigInteger.ONE.equals(exact)) {
					return Boolean.TRUE;
				}
				throw new IllegalArgumentException("不支持的数值到 Boolean 转换: " + number.getClass().getName()
						+ " -> " + targetType.getName());
			}
			if (boxed == Long.class || boxed == Integer.class || boxed == Short.class || boxed == Byte.class) {
				// 有损转换（带小数部分或超出目标整数范围）直接拒绝，不做静默截断
				BigInteger exact = exactInteger(number);
				try {
					if (boxed == Long.class) {
						return exact.longValueExact();
					}
					if (boxed == Integer.class) {
						return exact.intValueExact();
					}
					if (boxed == Short.class) {
						return exact.shortValueExact();
					}
					return exact.byteValueExact();
				} catch (ArithmeticException e) {
					throw new IllegalArgumentException("有损的数值转换: " + number.getClass().getName()
							+ " -> " + targetType.getName());
				}
			}
			if (boxed == Double.class) {
				double d = number.doubleValue();
				checkFloatingLoss(number, targetType, Double.isFinite(d) ? new BigDecimal(d) : null);
				return d;
			}
			if (boxed == Float.class) {
				float f = number.floatValue();
				checkFloatingLoss(number, targetType, Float.isFinite(f) ? new BigDecimal((double) f) : null);
				return f;
			}
			if (boxed == BigDecimal.class) {
				return new BigDecimal(number.toString());
			}
			if (boxed == BigInteger.class) {
				return exactInteger(number);
			}
		}
		if (boxed == Boolean.class && value instanceof String text) {
			String trimmed = text.trim();
			if ("true".equalsIgnoreCase(trimmed) || "1".equals(trimmed)) {
				return Boolean.TRUE;
			}
			if ("false".equalsIgnoreCase(trimmed) || "0".equals(trimmed)) {
				return Boolean.FALSE;
			}
		}
		if (boxed.isEnum() && value instanceof String text) {
			@SuppressWarnings({ "unchecked", "rawtypes" })
			Object constant = Enum.valueOf((Class<? extends Enum>) boxed, text.trim());
			return constant;
		}
		if (boxed == LocalDateTime.class) {
			if (value instanceof Timestamp ts) {
				return ts.toLocalDateTime();
			}
			if (value instanceof java.util.Date date) {
				return new Timestamp(date.getTime()).toLocalDateTime();
			}
			if (value instanceof LocalDate date) {
				return date.atStartOfDay();
			}
			if (value instanceof String text) {
				return LocalDateTime.parse(text.trim().replace(' ', 'T'));
			}
		}
		if (boxed == LocalDate.class) {
			if (value instanceof Date date) {
				return date.toLocalDate();
			}
			if (value instanceof Timestamp ts) {
				return ts.toLocalDateTime().toLocalDate();
			}
			if (value instanceof java.util.Date date) {
				return new Timestamp(date.getTime()).toLocalDateTime().toLocalDate();
			}
			if (value instanceof String text) {
				return LocalDate.parse(text.trim());
			}
		}
		if (boxed == LocalTime.class) {
			if (value instanceof Time time) {
				return time.toLocalTime();
			}
			if (value instanceof Timestamp ts) {
				return ts.toLocalDateTime().toLocalTime();
			}
			if (value instanceof String text) {
				return LocalTime.parse(text.trim());
			}
		}
		if (boxed == Timestamp.class) {
			if (value instanceof LocalDateTime dateTime) {
				return Timestamp.valueOf(dateTime);
			}
			if (value instanceof java.util.Date date) {
				return new Timestamp(date.getTime());
			}
			if (value instanceof String text) {
				return Timestamp.valueOf(LocalDateTime.parse(text.trim().replace(' ', 'T')));
			}
		}
		if (boxed == Date.class) {
			if (value instanceof LocalDate date) {
				return Date.valueOf(date);
			}
			if (value instanceof LocalDateTime dateTime) {
				return Date.valueOf(dateTime.toLocalDate());
			}
			if (value instanceof java.util.Date date) {
				return new Date(date.getTime());
			}
			if (value instanceof String text) {
				return Date.valueOf(LocalDate.parse(text.trim()));
			}
		}
		if (boxed == java.util.Date.class && value instanceof LocalDateTime dateTime) {
			return Timestamp.valueOf(dateTime);
		}
		if (boxed == Character.class && value instanceof String text && text.length() == 1) {
			return text.charAt(0);
		}
		Object converted;
		try {
			converted = CONVERSION_SERVICE.convert(value, boxed);
		} catch (ConversionException | IllegalArgumentException e) {
			throw new IllegalArgumentException("不支持的类型转换: " + value.getClass().getName()
					+ " -> " + targetType.getName());
		}
		if (converted == null) {
			throw new IllegalArgumentException("不支持的类型转换: " + value.getClass().getName()
					+ " -> " + targetType.getName());
		}
		return converted;
	}

	/**
	 * 严格模式抛出映射异常；宽松模式输出 WARN（不含字段值）并返回 false。
	 * 异常信息与日志只拼接异常类型名，不拼接原始异常 message，避免枚举/日期解析等消息带出字段值。
	 */
	public static boolean handleFailure(String action, Field field, Object value, RuntimeException cause) {
		String fieldDesc = field.getDeclaringClass().getName() + "." + field.getName();
		String actualType = value == null ? "null" : value.getClass().getName();
		handleFailure(action, fieldDesc + "，期望类型=" + field.getType().getName() + "，实际类型=" + actualType,
				cause);
		return false;
	}

	/**
	 * 严格模式抛出映射异常；宽松模式输出 WARN（不含字段值与原始异常 message）。
	 * 为便于定位，异常类型后附加 cause 首个非 JDK 堆栈位置（类名:行号），不携带原始 message。
	 */
	public static void handleFailure(String action, String target, RuntimeException cause) {
		String causeDesc = describeCause(cause);
		if (isStrictMapping()) {
			throw new com.tmsps.ne4springboot.exception.NeMappingException(
					action + "失败: " + target + "，异常类型=" + causeDesc);
		}
		log.warn("{}失败，已忽略: {}，异常类型={}", action, target, causeDesc);
	}

	/**
	 * 描述异常：异常类型名 + cause 首个业务/第三方库堆栈位置（类名:行号），排除
	 * {@code com.tmsps.ne4springboot} 框架帧与 JDK 帧（{@code java.}/{@code javax.}/{@code jdk.}/{@code sun.}）；
	 * 若找不到则回退为「首个非 JDK 帧」，仍找不到回退首帧。不包含原始 message。
	 */
	private static String describeCause(RuntimeException cause) {
		if (cause == null) {
			return "UnknownException";
		}
		String type = cause.getClass().getName();
		StackTraceElement[] trace = cause.getStackTrace();
		if (trace == null || trace.length == 0) {
			return type;
		}
		StackTraceElement origin = null;
		for (StackTraceElement element : trace) {
			String className = element.getClassName();
			if (!isFrameworkClass(className) && !isJdkClass(className)) {
				origin = element;
				break;
			}
		}
		if (origin == null) {
			for (StackTraceElement element : trace) {
				if (!isJdkClass(element.getClassName())) {
					origin = element;
					break;
				}
			}
		}
		if (origin == null) {
			origin = trace[0];
		}
		int line = origin.getLineNumber();
		return line >= 0 ? type + " @ " + origin.getClassName() + ":" + line
				: type + " @ " + origin.getClassName();
	}

	private static boolean isFrameworkClass(String className) {
		return className.startsWith("com.tmsps.ne4springboot");
	}

	private static boolean isJdkClass(String className) {
		return className.startsWith("java.") || className.startsWith("javax.")
				|| className.startsWith("jdk.") || className.startsWith("sun.");
	}

	/**
	 * 浮点目标精确性校验：整数来源转 Double/Float 时必须是精确表示（如 9007199254740993L 不能静默丢精度），
	 * 有限来源不得溢出为 Infinity；小数来源允许常规浮点舍入。
	 */
	private static void checkFloatingLoss(Number number, Class<?> targetType, BigDecimal exactTarget) {
		if (exactTarget == null) {
			boolean sourceInfinite = (number instanceof Double d && !Double.isFinite(d))
					|| (number instanceof Float f && !Float.isFinite(f));
			if (!sourceInfinite) {
				throw new IllegalArgumentException("有损的数值转换（目标溢出）: " + number.getClass().getName()
						+ " -> " + targetType.getName());
			}
			return;
		}
		BigDecimal source = new BigDecimal(number.toString());
		boolean integralSource = source.stripTrailingZeros().scale() <= 0;
		if (integralSource && exactTarget.compareTo(source) != 0) {
			throw new IllegalArgumentException("有损的数值转换（精度丢失）: " + number.getClass().getName()
					+ " -> " + targetType.getName());
		}
	}

	/**
	 * 把数值无损转为整数；带小数部分、NaN/Infinity 时抛出不含具体值的 IllegalArgumentException。
	 */
	private static BigInteger exactInteger(Number number) {
		try {
			if (number instanceof BigDecimal decimal) {
				return decimal.toBigIntegerExact();
			}
			if (number instanceof BigInteger integer) {
				return integer;
			}
			if (number instanceof Double || number instanceof Float) {
				double d = number.doubleValue();
				if (Double.isNaN(d) || Double.isInfinite(d) || d != Math.rint(d)) {
					throw new IllegalArgumentException("数值包含小数部分或非有限值: " + number.getClass().getName());
				}
				return new BigDecimal(d).toBigIntegerExact();
			}
			return BigInteger.valueOf(number.longValue());
		} catch (ArithmeticException e) {
			throw new IllegalArgumentException("数值包含小数部分，无法无损转换: " + number.getClass().getName());
		}
	}

	private static Class<?> wrap(Class<?> type) {
		if (type == null || !type.isPrimitive()) {
			return type;
		}
		if (type == long.class) {
			return Long.class;
		}
		if (type == int.class) {
			return Integer.class;
		}
		if (type == short.class) {
			return Short.class;
		}
		if (type == byte.class) {
			return Byte.class;
		}
		if (type == double.class) {
			return Double.class;
		}
		if (type == float.class) {
			return Float.class;
		}
		if (type == boolean.class) {
			return Boolean.class;
		}
		if (type == char.class) {
			return Character.class;
		}
		return type;
	}
}
