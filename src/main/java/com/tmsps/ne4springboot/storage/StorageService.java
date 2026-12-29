package com.tmsps.ne4springboot.storage;

import java.util.Date;

/**
 * 上传存储抽象：统一提供上传路径解析、后缀白名单与分类能力，可被 Spring 注入与替换。
 * <p>
 * 未注入任何实现时，{@code UploadUtil} 静态入口使用默认的 {@link LocalStorageService}（行为与历史一致）。
 */
public interface StorageService {

	/**
	 * 按文件名后缀分类与日期生成上传路径。
	 *
	 * @param fileName 文件名（取最后一个点后的后缀）
	 * @param date 日期，用于按日分目录
	 * @return 上传目录路径
	 */
	String getUploadPath(String fileName, Date date);

	/**
	 * 后缀白名单校验（忽略大小写，白名单项可带或不带前导点）。
	 *
	 * @param fileName 文件名
	 * @param allowedSuffixes 允许的后缀白名单
	 * @return 是否允许
	 */
	boolean isAllowedSuffix(String fileName, String... allowedSuffixes);

	/**
	 * 后缀分类：0 图片、1 视频、2 文本、9 其他。
	 *
	 * @param suffix 后缀（如 {@code ".jpg"}）
	 * @return 分类编码
	 */
	Integer matchType(String suffix);
}
