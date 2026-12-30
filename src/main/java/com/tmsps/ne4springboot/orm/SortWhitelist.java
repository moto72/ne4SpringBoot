package com.tmsps.ne4springboot.orm;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * 排序字段白名单：将前端传入的排序键（如 {@code "created desc"}）映射为服务端白名单中的列名与方向，
 * 防止 {@code ORDER BY} 注入。
 * <p>
 * 白名单列名仅允许 {@code [A-Za-z_][A-Za-z0-9_.$]*}（可带表别名点号）；方向仅支持 {@code asc}/{@code desc}。
 */
public final class SortWhitelist {

	private static final Pattern COLUMN_PATTERN = Pattern.compile("^[A-Za-z_][A-Za-z0-9_.$]*$");

	private final Map<String, String> allowed;

	private SortWhitelist(Map<String, String> allowed) {
		this.allowed = Collections.unmodifiableMap(new LinkedHashMap<String, String>(allowed));
	}

	/**
	 * 以“外部排序键 = 数据库列名/表达式”映射构造白名单。
	 *
	 * @param mapping 键为前端传入的排序键，值为白名单列名
	 * @return 白名单
	 */
	public static SortWhitelist of(Map<String, String> mapping) {
		Map<String, String> copy = new LinkedHashMap<String, String>();
		if (mapping != null) {
			for (Map.Entry<String, String> entry : mapping.entrySet()) {
				if (entry.getKey() == null || entry.getKey().isBlank() || entry.getValue() == null
						|| entry.getValue().isBlank()) {
					throw new IllegalArgumentException("排序白名单键值不能为空");
				}
				String column = entry.getValue().trim();
				if (!COLUMN_PATTERN.matcher(column).matches()) {
					throw new IllegalArgumentException("排序白名单列名非法");
				}
				copy.put(entry.getKey().trim(), column);
			}
		}
		if (copy.isEmpty()) {
			throw new IllegalArgumentException("排序白名单不能为空");
		}
		return new SortWhitelist(copy);
	}

	/**
	 * 以允许的列名集合构造白名单（键与列名相同）。
	 *
	 * @param allowedColumns 允许排序的列名
	 * @return 白名单
	 */
	public static SortWhitelist of(String... allowedColumns) {
		if (allowedColumns == null || allowedColumns.length == 0) {
			throw new IllegalArgumentException("排序白名单不能为空");
		}
		Map<String, String> mapping = new LinkedHashMap<String, String>();
		for (String column : allowedColumns) {
			if (column == null || column.isBlank()) {
				throw new IllegalArgumentException("排序白名单列名不能为空");
			}
			String trimmed = column.trim();
			if (!COLUMN_PATTERN.matcher(trimmed).matches()) {
				throw new IllegalArgumentException("排序白名单列名非法");
			}
			mapping.put(trimmed, trimmed);
		}
		return new SortWhitelist(mapping);
	}

	/**
	 * 返回允许的外部排序键（按构造顺序）。
	 */
	public List<String> allowedKeys() {
		return List.copyOf(allowed.keySet());
	}

	/**
	 * 判断外部排序键是否在白名单中（忽略方向部分）。
	 */
	public boolean isAllowed(String requested) {
		if (requested == null || requested.isBlank()) {
			return false;
		}
		try {
			return allowed.containsKey(parseParts(requested)[0]);
		} catch (IllegalArgumentException e) {
			return false;
		}
	}

	/**
	 * 将排序键解析为安全的 SQL 排序表达式；未知键或非法方向抛 {@link IllegalArgumentException}。
	 *
	 * @param requested 前端排序键，如 {@code "created"}、{@code "created desc"}
	 * @return 安全排序表达式，如 {@code "created asc"}
	 */
	public String resolve(String requested) {
		if (requested == null || requested.isBlank()) {
			throw new IllegalArgumentException("排序键不能为空");
		}
		String[] parts = parseParts(requested);
		String column = allowed.get(parts[0]);
		if (column == null) {
			throw new IllegalArgumentException("不在排序白名单中的字段");
		}
		String direction = parts.length == 2 ? parts[1] : "asc";
		return column + " " + direction;
	}

	/**
	 * 尝试解析排序键；未知键或非法格式返回空。
	 */
	public Optional<String> tryResolve(String requested) {
		try {
			return Optional.of(resolve(requested));
		} catch (IllegalArgumentException e) {
			return Optional.empty();
		}
	}

	/**
	 * 解析多个排序键（保持顺序）；任一未知键抛 {@link IllegalArgumentException}。
	 */
	public List<String> resolveAll(Collection<String> requested) {
		if (requested == null || requested.isEmpty()) {
			return List.of();
		}
		List<String> resolved = new ArrayList<String>(requested.size());
		for (String key : requested) {
			resolved.add(resolve(key));
		}
		return List.copyOf(resolved);
	}

	/**
	 * 生成安全的 {@code order by ...} 子句；请求为空时返回空字符串。
	 */
	public String toOrderBy(String requested) {
		if (requested == null || requested.isBlank()) {
			return "";
		}
		return "order by " + resolve(requested);
	}

	/**
	 * 生成安全的 {@code order by ...} 子句（多字段）；请求为空时返回空字符串。
	 */
	public String toOrderBy(Collection<String> requested) {
		List<String> resolved = resolveAll(requested);
		if (resolved.isEmpty()) {
			return "";
		}
		return "order by " + String.join(", ", resolved);
	}

	private static String[] parseParts(String requested) {
		String[] raw = requested.trim().split("\\s+");
		if (raw.length > 2) {
			throw new IllegalArgumentException("排序键格式非法，应为 \"字段 [asc|desc]\"");
		}
		String direction = "asc";
		if (raw.length == 2) {
			String normalized = raw[1].toLowerCase(Locale.ROOT);
			if (!"asc".equals(normalized) && !"desc".equals(normalized)) {
				throw new IllegalArgumentException("排序方向仅支持 asc/desc");
			}
			direction = normalized;
		}
		return raw.length == 2 ? new String[] { raw[0], direction } : new String[] { raw[0] };
	}
}
