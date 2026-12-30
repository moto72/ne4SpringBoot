package com.tmsps.ne4springboot.orm.page;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.annotation.JSONField;

import lombok.Data;

/**
 * 
 * @author zhangwei 396033084@qq.com
 *
 */
@Data
public class Page implements Serializable {
	private static final long serialVersionUID = -1936470346516905569L;
	
	private List<Map<String, Object>> list = new ArrayList<Map<String, Object>>();
	private int pageNumber = 1;
	private int pageSize = 20;
	private int totalPage = 1;
	private int totalRow = 0;
	/** 精确总行数（long），避免大表 COUNT 在 totalRow 的 int 上溢出。 */
	private long total = 0L;
	/** 是否执行 COUNT 查询，默认 true；设为 false 时分页入口跳过 COUNT（用于无限滚动等无需总数的场景）。 */
	private boolean searchCount = true;
	//是否第一页
	private boolean isFrist = false;
	//是否最后一页
	private boolean isLast = false;
	//是否有前一页
	private boolean isHavePrevious = false;
	//是否有后一页
	private boolean isHaveNext = false;

	public Page() {}
	
	public Page(int pageNumber,int pageSize) {
		this.pageNumber = pageNumber;
		this.pageSize = pageSize;
	}

	public Page(List<Map<String, Object>> result, int pageNumber, int pageSize, int totalPage, int totalRow) {
		this.list = result;
		this.pageNumber = pageNumber;
		this.pageSize = pageSize;
		this.totalPage = totalPage;
		this.totalRow = totalRow;
		this.total = totalRow;
		/**
		 * @author zhangwei 2022/09/09
		 */
		this.isFrist = (pageNumber == 1);
		this.isLast = (pageNumber == totalPage);
		this.isHavePrevious = (pageNumber > 1);
		this.isHaveNext = (pageNumber < totalPage);
	}

	/**
	 * 支持 long 总行数的构造器：{@link #total} 保存精确值，历史字段 {@link #totalRow} 按 int 范围饱和转换。
	 */
	public Page(List<Map<String, Object>> result, int pageNumber, int pageSize, int totalPage, long totalRow) {
		this(result, pageNumber, pageSize, totalPage,
				totalRow > Integer.MAX_VALUE ? Integer.MAX_VALUE : totalRow < Integer.MIN_VALUE ? Integer.MIN_VALUE : (int) totalRow);
		this.total = totalRow;
	}

	/**
	 * 规范命名的“是否第一页”；旧 JSON 字段名保持为 {@code frist}，此方法不参与序列化。
	 */
	@JSONField(serialize = false, deserialize = false)
	public boolean isFirst() {
		return isFrist;
	}

	/**
	 * 规范命名的“设置是否第一页”；旧 JSON 字段名保持为 {@code frist}。
	 */
	@JSONField(serialize = false, deserialize = false)
	public void setFirst(boolean first) {
		this.isFrist = first;
	}

	public String toJsonString() {
		return JSON.toJSONString(this);
	}
}
