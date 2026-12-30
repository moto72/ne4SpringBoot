package com.tmsps.ne4springboot.orm.page;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 规范命名的泛型分页结果。
 *
 * @param records 当前页记录
 * @param total 总记录数
 * @param page 当前页码（从 1 开始）
 * @param size 每页条数
 * @param <T> 记录类型
 */
public record PageResult<T>(List<T> records, long total, int page, int size) implements Serializable {

	public PageResult {
		records = records == null ? List.of() : Collections.unmodifiableList(new ArrayList<T>(records));
	}

	/**
	 * 是否还有下一页（按 {@code page * size < total} 计算）。
	 */
	public boolean hasNext() {
		return (long) page * size < total;
	}

	/**
	 * 是否有上一页（{@code page > 1}）。
	 */
	public boolean hasPrevious() {
		return page > 1;
	}

	/**
	 * 根据记录与分页信息构造结果。
	 */
	public static <T> PageResult<T> of(List<T> records, long total, int page, int size) {
		return new PageResult<T>(records, total, page, size);
	}
}
