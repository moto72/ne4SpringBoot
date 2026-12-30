package com.tmsps.ne4springboot.storage;

import java.nio.file.Path;
import java.util.Date;

/**
 * 上传存储抽象：统一提供上传路径解析、后缀白名单、分类、魔数校验与大小配额能力，
 * 可被 Spring 注入与替换。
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

	/**
	 * 校验文件内容魔数是否与扩展名匹配（默认实现不校验，保持自定义存储实现兼容）。
	 *
	 * @param fileName 文件名（用于取扩展名）
	 * @param content 文件内容
	 * @return 是否通过校验
	 */
	default boolean isValidMagicNumber(String fileName, byte[] content) {
		return true;
	}

	/**
	 * 校验上传内容（文件类型、魔数与单文件大小上限）。
	 *
	 * @param fileName 文件名
	 * @param content 文件内容
	 * @throws IllegalArgumentException 校验失败时抛出（不包含文件内容）
	 */
	default void validateUpload(String fileName, byte[] content) {
		validateUpload(fileName, content, 0L);
	}

	/**
	 * 校验上传内容（文件类型、魔数、单文件大小上限与总配额）。
	 *
	 * @param fileName 文件名
	 * @param content 文件内容
	 * @param usedTotalBytes 已使用总大小（字节），小于 0 时按 0 处理
	 * @throws IllegalArgumentException 校验失败时抛出（不包含文件内容）
	 */
	default void validateUpload(String fileName, byte[] content, long usedTotalBytes) {
		if (content == null) {
			throw new IllegalArgumentException("上传内容不能为空");
		}
	}

	/**
	 * 单文件大小上限（字节），{@code <= 0} 表示不限制。
	 */
	default long getMaxFileSize() {
		return -1L;
	}

	/**
	 * 总大小配额（字节），{@code <= 0} 表示不限制。
	 */
	default long getMaxTotalSize() {
		return -1L;
	}

	/**
	 * 将相对路径解析并规范化到存储根目录内，越界时抛出 {@link IllegalArgumentException}。
	 *
	 * @param relativePath 相对路径
	 * @return 规范化后的路径
	 */
	default Path resolvePath(String relativePath) {
		if (relativePath == null || relativePath.isBlank()) {
			throw new IllegalArgumentException("路径不能为空");
		}
		return Path.of(relativePath).normalize();
	}
}
