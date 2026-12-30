package com.tmsps.ne4springboot.orm.page;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.JdbcTemplate;

import com.tmsps.ne4springboot.orm.MySQLUtil;
import com.tmsps.ne4springboot.orm.param.ParameterBean;

/**
 * keyset（游标）分页实现：基于排序键与上一页最后一行值生成稳定键集条件，不执行 COUNT，
 * 通过多取一条记录判断是否还有下一页。
 */
public final class SeekSupport {

	private static final Pattern COLUMN_PATTERN = Pattern.compile("^[A-Za-z_][A-Za-z0-9_.$]*$");

	private SeekSupport() {
	}

	public static Page seek(JdbcTemplate jdbcTemplate, Class<?> clazz, String select, String sqlExceptSelect,
			List<String> sortKeys, List<Object> lastValues, int size, Object... params) {
		if (jdbcTemplate == null) {
			throw new IllegalArgumentException("jdbcTemplate must not be null");
		}
		if (select == null || sqlExceptSelect == null) {
			throw new IllegalArgumentException("select 与 sqlExceptSelect 不能为空");
		}
		String baseSql = select + " " + sqlExceptSelect;
		if (clazz != null) {
			baseSql = MySQLUtil.appendLogicalDeleteFilter(baseSql, clazz);
		}
		Object[] baseParams = params == null ? new Object[0] : params;
		return doSeek(jdbcTemplate, baseSql, baseParams, sortKeys, lastValues, size);
	}

	public static Page seek(JdbcTemplate jdbcTemplate, ParameterBean query, List<String> sortKeys,
			List<Object> lastValues, int size) {
		if (jdbcTemplate == null) {
			throw new IllegalArgumentException("jdbcTemplate must not be null");
		}
		Objects.requireNonNull(query, "query must not be null");
		return doSeek(jdbcTemplate, query.getSQL(), query.getParameterValues(), sortKeys, lastValues, size);
	}

	private static Page doSeek(JdbcTemplate jdbcTemplate, String baseSql, Object[] baseParams, List<String> sortKeys,
			List<Object> lastValues, int size) {
		if (size < 1) {
			throw new IllegalArgumentException("size 必须大于 0");
		}
		List<SortSpec> specs = parseSortKeys(sortKeys);
		List<Object> cursor = lastValues == null ? List.of() : lastValues;
		if (!cursor.isEmpty() && cursor.size() != specs.size()) {
			throw new IllegalArgumentException("游标值数量必须与排序键数量一致");
		}
		String sql = baseSql.trim();
		while (sql.endsWith(";")) {
			sql = sql.substring(0, sql.length() - 1).trim();
		}
		if (findTopLevelKeyword(sql, "limit") >= 0) {
			throw new IllegalArgumentException("seek 不支持查询中已包含 LIMIT");
		}
		int orderIndex = findTopLevelKeyword(sql, "order by");
		if (orderIndex >= 0) {
			sql = sql.substring(0, orderIndex).trim();
		}
		List<Object> args = new ArrayList<Object>(Arrays.asList(baseParams));
		if (!cursor.isEmpty()) {
			String condition = buildCursorCondition(specs, cursor, args);
			sql = MySQLUtil.appendTopLevelCondition(sql, condition);
		}
		String orderBy = specs.stream().map(SortSpec::sql).collect(Collectors.joining(", "));
		String finalSql = sql + " order by " + orderBy + " LIMIT ?";
		args.add(size + 1);
		List<Map<String, Object>> rows = jdbcTemplate.queryForList(finalSql, args.toArray());
		boolean hasNext = rows.size() > size;
		List<Map<String, Object>> data = hasNext ? new ArrayList<Map<String, Object>>(rows.subList(0, size))
				: new ArrayList<Map<String, Object>>(rows);
		Page page = new Page(data, 1, size, 0, 0L);
		page.setSearchCount(false);
		page.setTotal(0L);
		page.setTotalRow(0);
		page.setTotalPage(0);
		page.setFrist(true);
		page.setHavePrevious(false);
		page.setLast(!hasNext);
		page.setHaveNext(hasNext);
		return page;
	}

	private static List<SortSpec> parseSortKeys(List<String> sortKeys) {
		if (sortKeys == null || sortKeys.isEmpty()) {
			throw new IllegalArgumentException("排序键不能为空");
		}
		List<SortSpec> specs = new ArrayList<SortSpec>(sortKeys.size());
		for (String key : sortKeys) {
			if (key == null || key.isBlank()) {
				throw new IllegalArgumentException("排序键不能为空");
			}
			String[] parts = key.trim().split("\\s+");
			if (parts.length > 2) {
				throw new IllegalArgumentException("排序键格式非法，应为 \"列名 [asc|desc]\"");
			}
			String column = parts[0];
			if (!COLUMN_PATTERN.matcher(column).matches()) {
				throw new IllegalArgumentException("排序键列名非法");
			}
			boolean ascending = true;
			if (parts.length == 2) {
				if ("asc".equalsIgnoreCase(parts[1])) {
					ascending = true;
				} else if ("desc".equalsIgnoreCase(parts[1])) {
					ascending = false;
				} else {
					throw new IllegalArgumentException("排序方向仅支持 asc/desc");
				}
			}
			specs.add(new SortSpec(column, ascending));
		}
		return specs;
	}

	private static String buildCursorCondition(List<SortSpec> specs, List<Object> cursor, List<Object> args) {
		StringBuilder condition = new StringBuilder("(");
		for (int i = 0; i < specs.size(); i++) {
			if (i > 0) {
				condition.append(" or ");
			}
			condition.append('(');
			for (int j = 0; j < i; j++) {
				condition.append(specs.get(j).column()).append(" = ? and ");
				args.add(cursor.get(j));
			}
			condition.append(specs.get(i).column()).append(specs.get(i).ascending() ? " > ?" : " < ?");
			args.add(cursor.get(i));
			condition.append(')');
		}
		condition.append(')');
		return condition.toString();
	}

	private static int findTopLevelKeyword(String sql, String keyword) {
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
				if ("limit".equals(keyword)) {
					if (matchesWord(sql, i, "limit")) {
						return i;
					}
				} else if ("order by".equals(keyword) && matchesPhrase(sql, i, "order by")) {
					return i;
				}
			}
		}
		return -1;
	}

	private static boolean matchesWord(String sql, int index, String word) {
		int len = word.length();
		if (index + len > sql.length() || !sql.regionMatches(true, index, word, 0, len)) {
			return false;
		}
		boolean leftOk = index == 0 || !isWordChar(sql.charAt(index - 1));
		boolean rightOk = index + len == sql.length() || !isWordChar(sql.charAt(index + len));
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
			if (p == 0 && index > 0 && isWordChar(sql.charAt(index - 1))) {
				return false;
			}
			pos += part.length();
			if (p < parts.length - 1 && pos < sql.length() && isWordChar(sql.charAt(pos))) {
				return false;
			}
		}
		return pos == sql.length() || !isWordChar(sql.charAt(pos));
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

	private static boolean isWordChar(char c) {
		return Character.isLetterOrDigit(c) || c == '_' || c == '$';
	}

	private record SortSpec(String column, boolean ascending) {
		String sql() {
			return column + (ascending ? " asc" : " desc");
		}
	}
}
