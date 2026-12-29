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

	private static final org.springframework.core.convert.ConversionService CONVERSION_SERVICE = DefaultConversionService
			.getSharedInstance();

	private OrmMappingSupport() {
	}

	/**
	 * 当前是否启用严格映射模式。系统属性优先，其次环境变量，默认严格。
	 */
	public static boolean isStrictMapping() {
		String value = System.getProperty(STRICT_MAPPING_PROPERTY);
		if (value == null) {
			value = System.getenv("NE4_ORM_STRICT_MAPPING");
		}
		return value == null || !"false".equalsIgnoreCase(value.trim());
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
			if (boxed == Long.class) {
				return number.longValue();
			}
			if (boxed == Integer.class) {
				return number.intValue();
			}
			if (boxed == Short.class) {
				return number.shortValue();
			}
			if (boxed == Byte.class) {
				return number.byteValue();
			}
			if (boxed == Double.class) {
				return number.doubleValue();
			}
			if (boxed == Float.class) {
				return number.floatValue();
			}
			if (boxed == BigDecimal.class) {
				return new BigDecimal(number.toString());
			}
			if (boxed == BigInteger.class) {
				return new BigInteger(number.toString());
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
	 */
	public static boolean handleFailure(String action, Field field, Object value, RuntimeException cause) {
		String fieldDesc = field.getDeclaringClass().getName() + "." + field.getName();
		String actualType = value == null ? "null" : value.getClass().getName();
		handleFailure(action, fieldDesc + "，期望类型=" + field.getType().getName() + "，实际类型=" + actualType,
				cause);
		return false;
	}

	/**
	 * 严格模式抛出映射异常；宽松模式输出 WARN（不含字段值）。
	 */
	public static void handleFailure(String action, String target, RuntimeException cause) {
		if (isStrictMapping()) {
			throw new com.tmsps.ne4springboot.exception.NeMappingException(
					action + "失败: " + target + "，原因=" + cause.getMessage(), cause);
		}
		log.warn("{}失败，已忽略: {}，原因={}", action, target, cause.getMessage());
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
