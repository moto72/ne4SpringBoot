package com.tmsps.ne4springboot.orm.param;

import java.util.Arrays;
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
	 * 处理sql语言：忽略关键字（WHERE/AND）大小写与任意空白分隔；关键字与占位符定位均跳过引号/注释区段，
	 * 移除空值条件后只在被移除位置做局部空白归一化，不折叠注释内的换行。
	 * <p>
	 * 支持范围：仅限「{@code WHERE} + {@code AND} 串联的扁平条件」的 SELECT 查询；不支持 OR、括号组、
	 * 子查询条件，也不支持 UPDATE/DELETE（移除条件可能导致全表操作）。
	 * 遇到片段含 OR、括号不配平，或移除后 WHERE 无剩余条件时抛 {@link IllegalStateException}，
	 * 不做任何删除，复杂条件请迁移至 {@link ParameterBean#whereIf(boolean, String, Object...)} 与
	 * {@link ParameterBean#andIf(boolean, String, Object...)}。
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
			boolean[] codeMask = buildCodeMask(sb);
			indexOf = nextPlaceholder(sb, indexOf, codeMask);
			if (indexOf < 0) {
				// 参数数量多于占位符：安全中断，不再改动 SQL（Q3）
				break;
			}
			NeParam param = list.get(index);
			if (param.isNotNull()) {
				indexOf += 1;
				continue;
			}
			// 定位条件起始位置：优先最近的 AND，其次 WHERE（仅匹配引号与注释之外的代码区段）
			int indexOfL = findLastKeywordEnd(sb, codeMask, indexOf, "and");
			if (indexOfL < 0) {
				indexOfL = findLastKeywordEnd(sb, codeMask, indexOf, "where");
			}
			if (indexOfL < 0) {
				throw new IllegalArgumentException("无法定位条件起始关键字（需要 WHERE 或 AND），参数序号=" + (index + 1));
			}

			// 复杂条件保护：片段含 OR、括号不配平、条件后连接 OR 时一律拒绝删除
			String conditionL = sb.substring(indexOfL, indexOf);
			boolean[] conditionMask = buildCodeMask(conditionL);
			if (containsKeyword(conditionL, conditionMask, "or")) {
				throw complexCondition("待移除条件片段包含 OR");
			}
			int l = countCodeChar(conditionL, conditionMask, '(');
			int r = countCodeChar(conditionL, conditionMask, ')');
			if (l != r) {
				throw complexCondition("待移除条件片段括号不配平");
			}
			int afterPos = indexOf + 1;
			while (afterPos < sb.length() && Character.isWhitespace(sb.charAt(afterPos))) {
				afterPos++;
			}
			if (startsWithKeyword(sb, afterPos, "or")) {
				throw complexCondition("待移除条件后连接的是 OR");
			}

			sb.insert(indexOfL, "[");
			sb.insert(indexOf + 2, "]");
			removedAny = true;
			indexOf += 3;
		}

		String made = sb.toString();
		if (removedAny) {
			// 移除被标记的空值条件，同时吃掉相邻的一个连接关键字
			made = made.replaceAll("(?i)\\s*\\[[^\\]]*\\]\\s+and(?=\\s|$)", "");
			made = made.replaceAll("(?i)\\s+and\\s+\\[[^\\]]*\\]", "");
			made = made.replaceAll("(?i)\\s+where\\s+\\[[^\\]]*\\]", "");
			// 移除后 WHERE 无剩余条件：拒绝把 WHERE 整条删掉
			if (!containsKeyword(made, buildCodeMask(made), "where")) {
				throw complexCondition("移除空值条件后 WHERE 无剩余条件");
			}
			// 只做局部空白归一化，跳过引号与注释区段（保留行注释换行）
			made = normalizeWhitespaceOutsideQuotes(made);
		}
		return made.replace("@#", "[").replace("#@", "]");
	}

	private static IllegalStateException complexCondition(String reason) {
		return new IllegalStateException("handleSql 仅支持 WHERE + AND 扁平条件：" + reason
				+ "，复杂条件请迁移至 ParameterBean.whereIf/andIf");
	}

	private static boolean containsKeyword(CharSequence sql, boolean[] codeMask, String keyword) {
		int len = sql.length();
		int klen = keyword.length();
		for (int i = 0; i + klen <= len; i++) {
			if (!isCodeRegion(codeMask, i, klen) || !matchesKeyword(sql, i, keyword)) {
				continue;
			}
			boolean leftOk = i == 0 || !isWordChar(sql.charAt(i - 1));
			boolean rightOk = i + klen == len || !isWordChar(sql.charAt(i + klen));
			if (leftOk && rightOk) {
				return true;
			}
		}
		return false;
	}

	private static boolean startsWithKeyword(CharSequence sql, int start, String keyword) {
		int klen = keyword.length();
		if (start + klen > sql.length() || !matchesKeyword(sql, start, keyword)) {
			return false;
		}
		return start + klen == sql.length() || !isWordChar(sql.charAt(start + klen));
	}

	private static boolean isWordChar(char c) {
		return Character.isLetterOrDigit(c) || c == '_';
	}

	private static int countCodeChar(CharSequence sql, boolean[] codeMask, char target) {
		int count = 0;
		for (int i = 0; i < sql.length(); i++) {
			if (codeMask[i] && sql.charAt(i) == target) {
				count++;
			}
		}
		return count;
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
	 * 标记每个字符是否位于引号或注释之外的代码区段。
	 */
	private static boolean[] buildCodeMask(CharSequence sql) {
		int len = sql.length();
		boolean[] mask = new boolean[len];
		Arrays.fill(mask, true);
		int i = 0;
		while (i < len) {
			char c = sql.charAt(i);
			char next = i + 1 < len ? sql.charAt(i + 1) : '\0';
			if (c == '\'' || c == '"' || c == '`') {
				mask[i] = false;
				i++;
				while (i < len) {
					char ch = sql.charAt(i);
					mask[i] = false;
					if (ch == '\\' && c != '`' && i + 1 < len) {
						i++;
						mask[i] = false;
						i++;
						continue;
					}
					if (ch == c) {
						if (i + 1 < len && sql.charAt(i + 1) == c) {
							i++;
							mask[i] = false;
							i++;
							continue;
						}
						i++;
						break;
					}
					i++;
				}
			} else if (c == '-' && next == '-') {
				mask[i] = false;
				mask[i + 1] = false;
				i += 2;
				while (i < len && sql.charAt(i) != '\n' && sql.charAt(i) != '\r') {
					mask[i] = false;
					i++;
				}
			} else if (c == '#') {
				mask[i] = false;
				i++;
				while (i < len && sql.charAt(i) != '\n' && sql.charAt(i) != '\r') {
					mask[i] = false;
					i++;
				}
			} else if (c == '/' && next == '*') {
				mask[i] = false;
				mask[i + 1] = false;
				i += 2;
				while (i < len) {
					if (sql.charAt(i) == '*' && i + 1 < len && sql.charAt(i + 1) == '/') {
						mask[i] = false;
						mask[i + 1] = false;
						i += 2;
						break;
					}
					mask[i] = false;
					i++;
				}
			} else {
				i++;
			}
		}
		return mask;
	}

	private static int nextPlaceholder(CharSequence sql, int from, boolean[] codeMask) {
		for (int i = Math.max(from, 0); i < sql.length(); i++) {
			if (sql.charAt(i) == '?' && codeMask[i]) {
				return i;
			}
		}
		return -1;
	}

	/**
	 * 返回位于 before 之前、最近出现的独立关键字之后（并跳过其后空白）的位置；未找到返回 -1。
	 * 关键字必须完整位于代码区段（引号与注释之外）。
	 */
	private static int findLastKeywordEnd(CharSequence sql, boolean[] codeMask, int before, String keyword) {
		int length = keyword.length();
		for (int i = before - length - 1; i >= 0; i--) {
			if (!isCodeRegion(codeMask, i, length)) {
				continue;
			}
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

	private static boolean isCodeRegion(boolean[] codeMask, int start, int length) {
		for (int i = start; i < start + length; i++) {
			if (!codeMask[i]) {
				return false;
			}
		}
		return true;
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

	/**
	 * 仅折叠引号与注释之外的连续空白；引号、行注释（-- 与 #）、块注释原样保留，
	 * 行注释后的换行原样保留，避免后续 SQL 被并入注释。
	 */
	private static String normalizeWhitespaceOutsideQuotes(String sql) {
		StringBuilder out = new StringBuilder(sql.length());
		char quote = 0;
		boolean lastWasSpace = false;
		int len = sql.length();
		for (int i = 0; i < len; i++) {
			char c = sql.charAt(i);
			char next = i + 1 < len ? sql.charAt(i + 1) : '\0';
			if (quote != 0) {
				out.append(c);
				if (c == '\\' && quote != '`' && i + 1 < len) {
					out.append(sql.charAt(++i));
				} else if (c == quote) {
					if (i + 1 < len && sql.charAt(i + 1) == quote) {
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
				continue;
			}
			if ((c == '-' && next == '-') || c == '#') {
				int end = (c == '-') ? i + 2 : i + 1;
				while (end < len && sql.charAt(end) != '\n' && sql.charAt(end) != '\r') {
					end++;
				}
				out.append(sql, i, end);
				if (end < len) {
					if (sql.charAt(end) == '\r' && end + 1 < len && sql.charAt(end + 1) == '\n') {
						out.append("\r\n");
						i = end + 1;
					} else {
						out.append(sql.charAt(end));
						i = end;
					}
					// 换行已作为分隔符输出
					lastWasSpace = true;
				} else {
					i = end - 1;
					lastWasSpace = false;
				}
				continue;
			}
			if (c == '/' && next == '*') {
				int end = sql.indexOf("*/", i + 2);
				end = end < 0 ? len : end + 2;
				out.append(sql, i, end);
				i = end - 1;
				lastWasSpace = false;
				continue;
			}
			if (Character.isWhitespace(c)) {
				if (!lastWasSpace) {
					out.append(' ');
					lastWasSpace = true;
				}
				continue;
			}
			out.append(c);
			lastWasSpace = false;
		}
		return out.toString();
	}
}
