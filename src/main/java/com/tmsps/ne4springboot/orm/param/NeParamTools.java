package com.tmsps.ne4springboot.orm.param;

import java.util.List;

import lombok.extern.slf4j.Slf4j;

/**
 * @Title: NeParamTools.java
 * @Package com.tmsps.ne4springboot.orm.param
 * @Description: 处理多条件查询时SQL语句最后的生成。
 * @author: zhangwei
 * @date: 2019-08-14
 * @version v1.0
 * @Copyright: 2019 nuoyun All rights reserved.
 * @deprecated 动态 SQL 请迁移至 {@link ParameterBean#whereIf(boolean, String, Object...)}、
 *             {@link ParameterBean#andIf(boolean, String, Object...)} 与
 *             {@link ParameterBean#orIf(boolean, String, Object...)} 显式拼接条件；本类保留用于兼容旧代码。
 */
@Deprecated(forRemoval = false, since = "4.2.0.1")
@Slf4j
public class NeParamTools {
	/**
	 * 处理sql语言：忽略关键字（WHERE/AND）大小写与任意空白分隔。
	 *
	 * @deprecated 迁移至 {@link ParameterBean#whereIf(boolean, String, Object...)} 与
	 *             {@link ParameterBean#andIf(boolean, String, Object...)}。
	 */
	public static String handleSql(String sql, NeParamList params) {
		// NeParamList 为空，直接返回原始SQL语句
		if (null == params || null == sql) {
			return sql;
		}
		// 保护 SQL 中原本存在的方括号
		String protectedSql = sql.replace("[", "@#").replace("]", "#@");
		StringBuilder sb = new StringBuilder(protectedSql);

		List<NeParam> list = params.getParamList();
		int indexOf = 0;
		boolean removedAny = false;
		for (int index = 0; index < list.size(); index++) {
			NeParam param = list.get(index);
			indexOf = sb.indexOf("?", indexOf);
			if (indexOf < 0) {
				break;
			}
			if (param.isNotNull()) {
				indexOf += 1;
				continue;
			}
			// 定位条件起始位置：优先最近的 AND，其次 WHERE（关键字不区分大小写，空白分隔任意）
			int indexOfL = findLastKeywordEnd(sb, indexOf, "and");
			if (indexOfL < 0) {
				indexOfL = findLastKeywordEnd(sb, indexOf, "where");
			}
			if (indexOfL < 0) {
				throw new IllegalArgumentException("无法定位条件起始关键字（需要 WHERE 或 AND），参数序号=" + (index + 1));
			}

			String conditionL = sb.substring(indexOfL, indexOf);
			int l = containStr(conditionL, '(');
			int r = containStr(conditionL, ')');

			int indexOfR = indexOf + 1;
			for (; r < l; r++) {
				int closing = sb.indexOf(")", indexOfR);
				if (closing < 0) {
					break;
				}
				indexOfR = closing + 1;
			}

			sb.insert(indexOfL, "[");
			sb.insert(indexOfR + 1, "]");
			removedAny = true;
			indexOf += 3;
		}

		String made = sb.toString();
		if (removedAny) {
			// 移除被标记的空值条件，同时吃掉相邻的一个连接关键字
			made = made.replaceAll("(?i)\\s*\\[[^\\]]*\\]\\s+and(?=\\s|$)", "");
			made = made.replaceAll("(?i)\\s+and\\s+\\[[^\\]]*\\]", "");
			made = made.replaceAll("(?i)\\s+where\\s+\\[[^\\]]*\\]", "");
			// 统一被移除位置留下的空白（不改动引号内的内容）
			made = normalizeWhitespaceOutsideQuotes(made);
		}
		return made.replace("@#", "[").replace("#@", "]");
	}

	public static int containStr(String str, char ch) {
		int cnt = 0;
		for (int i = 0; i < str.length(); i++) {
			if (str.charAt(i) == ch) {
				cnt++;
			}
		}
		return cnt;
	}

	/**
	 * 返回位于 before 之前、最近出现的独立关键字之后（并跳过其后空白）的位置；未找到返回 -1。
	 */
	private static int findLastKeywordEnd(CharSequence sql, int before, String keyword) {
		int length = keyword.length();
		for (int i = before - length - 1; i >= 0; i--) {
			if (!matchesKeyword(sql, i, keyword)) {
				continue;
			}
			boolean leftOk = i == 0 || Character.isWhitespace(sql.charAt(i - 1));
			if (!leftOk) {
				continue;
			}
			int after = i + length;
			if (after >= sql.length() || !Character.isWhitespace(sql.charAt(after))) {
				continue;
			}
			int end = after;
			while (end < sql.length() && Character.isWhitespace(sql.charAt(end))) {
				end++;
			}
			return end;
		}
		return -1;
	}

	private static boolean matchesKeyword(CharSequence sql, int start, String keyword) {
		if (start + keyword.length() > sql.length()) {
			return false;
		}
		for (int i = 0; i < keyword.length(); i++) {
			if (Character.toLowerCase(sql.charAt(start + i)) != keyword.charAt(i)) {
				return false;
			}
		}
		return true;
	}

	private static String normalizeWhitespaceOutsideQuotes(String sql) {
		StringBuilder out = new StringBuilder(sql.length());
		char quote = 0;
		boolean lastWasSpace = false;
		for (int i = 0; i < sql.length(); i++) {
			char c = sql.charAt(i);
			if (quote != 0) {
				out.append(c);
				if (c == '\\' && quote != '`' && i + 1 < sql.length()) {
					out.append(sql.charAt(++i));
				} else if (c == quote) {
					if (i + 1 < sql.length() && sql.charAt(i + 1) == quote) {
						out.append(quote);
						i++;
					} else {
						quote = 0;
					}
				}
				continue;
			}
			if (c == '\'' || c == '"' || c == '`') {
				quote = c;
				out.append(c);
				lastWasSpace = false;
			} else if (Character.isWhitespace(c)) {
				if (!lastWasSpace) {
					out.append(' ');
					lastWasSpace = true;
				}
			} else {
				out.append(c);
				lastWasSpace = false;
			}
		}
		return out.toString();
	}
}
