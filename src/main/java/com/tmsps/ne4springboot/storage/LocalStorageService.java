package com.tmsps.ne4springboot.storage;

import java.io.File;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import com.tmsps.ne4springboot.config.Ne4UploadProperties;
import com.tmsps.ne4springboot.util.TimeUtil;

/**
 * 本地磁盘上传存储默认实现：持有上传根路径前缀、不可变后缀白名单与大小配额，
 * 支持文件头（魔数）校验与根目录防穿越解析。
 * <p>
 * 默认值与原 {@code UploadUtil} 静态行为一致：根路径为 {@link File#separator}，
 * 图片/视频/文本白名单与原常量相同，大小配额默认不限制（{@code -1}）。
 */
public class LocalStorageService implements StorageService {

	/** 默认图片后缀白名单。 */
	public static final List<String> DEFAULT_IMG_SUFFIXES = List.of(".jpg", ".jpeg", ".png", ".gif", ".bmp");
	/** 默认视频后缀白名单。 */
	public static final List<String> DEFAULT_VIDEO_SUFFIXES = List.of(".flv", ".avi", ".mp4");
	/** 默认文本后缀白名单。 */
	public static final List<String> DEFAULT_TXT_SUFFIXES = List.of(".txt");

	private final String basePath;
	private final List<String> imgSuffixes;
	private final List<String> videoSuffixes;
	private final List<String> txtSuffixes;
	private final long maxFileSize;
	private final long maxTotalSize;

	public LocalStorageService() {
		this(File.separator, DEFAULT_IMG_SUFFIXES, DEFAULT_VIDEO_SUFFIXES, DEFAULT_TXT_SUFFIXES, -1L, -1L);
	}

	public LocalStorageService(String basePath, List<String> imgSuffixes, List<String> videoSuffixes,
			List<String> txtSuffixes) {
		this(basePath, imgSuffixes, videoSuffixes, txtSuffixes, -1L, -1L);
	}

	public LocalStorageService(String basePath, List<String> imgSuffixes, List<String> videoSuffixes,
			List<String> txtSuffixes, long maxFileSize, long maxTotalSize) {
		this.basePath = basePath == null ? File.separator : basePath;
		this.imgSuffixes = imgSuffixes == null ? DEFAULT_IMG_SUFFIXES : List.copyOf(imgSuffixes);
		this.videoSuffixes = videoSuffixes == null ? DEFAULT_VIDEO_SUFFIXES : List.copyOf(videoSuffixes);
		this.txtSuffixes = txtSuffixes == null ? DEFAULT_TXT_SUFFIXES : List.copyOf(txtSuffixes);
		this.maxFileSize = maxFileSize;
		this.maxTotalSize = maxTotalSize;
	}

	/**
	 * 使用 {@code ne4.upload.*} 配置构造。
	 */
	public LocalStorageService(Ne4UploadProperties properties) {
		this(properties == null ? null : properties.getBasePath(),
				properties == null ? null : properties.getImgSuffixes(),
				properties == null ? null : properties.getVideoSuffixes(),
				properties == null ? null : properties.getTxtSuffixes(),
				properties == null ? -1L : properties.getMaxFileSize(),
				properties == null ? -1L : properties.getMaxTotalSize());
	}

	public String getBasePath() {
		return basePath;
	}

	public List<String> getImgSuffixes() {
		return imgSuffixes;
	}

	public List<String> getVideoSuffixes() {
		return videoSuffixes;
	}

	public List<String> getTxtSuffixes() {
		return txtSuffixes;
	}

	@Override
	public long getMaxFileSize() {
		return maxFileSize;
	}

	@Override
	public long getMaxTotalSize() {
		return maxTotalSize;
	}

	@Override
	public String getUploadPath(String fileName, Date date) {
		int type = matchType(checkSuffix(fileName));
		String timestamp = TimeUtil.getTiemModle(date, "yyyy/MM/dd");
		String folder = switch (type) {
			case 0 -> "pic/";
			case 1 -> "video/";
			case 2 -> "txt/";
			default -> "other/";
		};
		return new StringBuilder(basePath).append(folder).append(timestamp).append('/').toString();
	}

	@Override
	public Path resolvePath(String relativePath) {
		if (relativePath == null || relativePath.isBlank()) {
			throw new IllegalArgumentException("路径不能为空");
		}
		Path root = Path.of(basePath).toAbsolutePath().normalize();
		Path resolved = root.resolve(relativePath).normalize();
		if (!resolved.startsWith(root)) {
			throw new IllegalArgumentException("路径越界，必须位于上传根目录内");
		}
		return resolved;
	}

	@Override
	public Integer matchType(String suffix) {
		if (suffix == null) {
			return 9;
		}
		String normalized = suffix.toLowerCase(Locale.ROOT);
		if (imgSuffixes.contains(normalized)) {
			return 0;
		}
		if (videoSuffixes.contains(normalized)) {
			return 1;
		}
		if (txtSuffixes.contains(normalized)) {
			return 2;
		}
		return 9;
	}

	@Override
	public boolean isAllowedSuffix(String fileName, String... allowedSuffixes) {
		if (fileName == null || fileName.isBlank() || allowedSuffixes == null || allowedSuffixes.length == 0) {
			return false;
		}
		String suffix = checkSuffix(fileName);
		for (String allowed : allowedSuffixes) {
			if (allowed == null) {
				continue;
			}
			String normalized = allowed.trim().toLowerCase(Locale.ROOT);
			if (normalized.isEmpty()) {
				continue;
			}
			if (!normalized.startsWith(".")) {
				normalized = "." + normalized;
			}
			if (suffix.equals(normalized)) {
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean isValidMagicNumber(String fileName, byte[] content) {
		if (fileName == null || content == null) {
			return false;
		}
		String suffix = checkSuffix(fileName);
		int type = matchType(suffix);
		if (type == 9) {
			return false;
		}
		return switch (suffix) {
			case ".jpg", ".jpeg" -> startsWith(content, 0xFF, 0xD8, 0xFF);
			case ".png" -> startsWith(content, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A);
			case ".gif" -> startsWithAscii(content, 0, "GIF87a") || startsWithAscii(content, 0, "GIF89a");
			case ".bmp" -> startsWithAscii(content, 0, "BM");
			case ".webp" -> startsWithAscii(content, 0, "RIFF") && startsWithAscii(content, 8, "WEBP");
			case ".flv" -> startsWithAscii(content, 0, "FLV");
			case ".avi" -> startsWithAscii(content, 0, "RIFF") && startsWithAscii(content, 8, "AVI ");
			case ".mp4" -> startsWithAscii(content, 4, "ftyp");
			case ".txt" -> isLikelyText(content);
			default -> type == 2 ? isLikelyText(content) : false;
		};
	}

	@Override
	public void validateUpload(String fileName, byte[] content, long usedTotalBytes) {
		if (content == null) {
			throw new IllegalArgumentException("上传内容不能为空");
		}
		if (maxFileSize > 0 && content.length > maxFileSize) {
			throw new IllegalArgumentException("文件大小超过上限: " + maxFileSize);
		}
		long used = Math.max(0L, usedTotalBytes);
		if (maxTotalSize > 0 && content.length + used > maxTotalSize) {
			throw new IllegalArgumentException("上传总大小超过配额: " + maxTotalSize);
		}
		String suffix = checkSuffix(fileName);
		if (matchType(suffix) == 9) {
			throw new IllegalArgumentException("不支持的文件类型");
		}
		if (!isValidMagicNumber(fileName, content)) {
			throw new IllegalArgumentException("文件内容与扩展名不匹配或文件头非法");
		}
	}

	private static boolean startsWith(byte[] content, int... magic) {
		if (content.length < magic.length) {
			return false;
		}
		for (int i = 0; i < magic.length; i++) {
			if ((content[i] & 0xFF) != magic[i]) {
				return false;
			}
		}
		return true;
	}

	private static boolean startsWithAscii(byte[] content, int offset, String expected) {
		byte[] bytes = expected.getBytes(StandardCharsets.US_ASCII);
		if (offset < 0 || content.length < offset + bytes.length) {
			return false;
		}
		for (int i = 0; i < bytes.length; i++) {
			if (content[offset + i] != bytes[i]) {
				return false;
			}
		}
		return true;
	}

	private static boolean isLikelyText(byte[] content) {
		for (byte b : content) {
			if (b == 0) {
				return false;
			}
		}
		try {
			StandardCharsets.UTF_8.newDecoder()
					.onMalformedInput(CodingErrorAction.REPORT)
					.onUnmappableCharacter(CodingErrorAction.REPORT)
					.decode(java.nio.ByteBuffer.wrap(content));
			return true;
		} catch (CharacterCodingException e) {
			return false;
		}
	}

	private static String checkSuffix(String fileName) {
		if (fileName == null || fileName.isBlank()) {
			return ".nosuffix";
		}
		int index = fileName.lastIndexOf('.');
		if (index < 0 || index == fileName.length() - 1) {
			return ".nosuffix";
		}
		return fileName.substring(index).toLowerCase(Locale.ROOT);
	}
}
