package com.tmsps.ne4springboot.storage;

import java.io.File;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import com.tmsps.ne4springboot.util.TimeUtil;

/**
 * 本地磁盘上传存储默认实现：持有上传根路径前缀与不可变后缀白名单。
 * <p>
 * 默认值与原 {@code UploadUtil} 静态行为一致：根路径为 {@link File#separator}，
 * 图片/视频/文本白名单与原常量相同。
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

	public LocalStorageService() {
		this(File.separator, DEFAULT_IMG_SUFFIXES, DEFAULT_VIDEO_SUFFIXES, DEFAULT_TXT_SUFFIXES);
	}

	public LocalStorageService(String basePath, List<String> imgSuffixes, List<String> videoSuffixes,
			List<String> txtSuffixes) {
		this.basePath = basePath == null ? File.separator : basePath;
		this.imgSuffixes = imgSuffixes == null ? DEFAULT_IMG_SUFFIXES : List.copyOf(imgSuffixes);
		this.videoSuffixes = videoSuffixes == null ? DEFAULT_VIDEO_SUFFIXES : List.copyOf(videoSuffixes);
		this.txtSuffixes = txtSuffixes == null ? DEFAULT_TXT_SUFFIXES : List.copyOf(txtSuffixes);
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
