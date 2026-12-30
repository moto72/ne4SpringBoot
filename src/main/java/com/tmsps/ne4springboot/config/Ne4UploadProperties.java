package com.tmsps.ne4springboot.config;

import java.io.File;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

import com.tmsps.ne4springboot.storage.LocalStorageService;

/**
 * 上传配置属性（前缀 {@code ne4.upload}）。
 * <p>
 * 默认值与历史行为一致：根路径为 {@link File#separator}，后缀白名单与
 * {@link LocalStorageService} 默认常量相同；大小配额默认不限制（{@code -1} 表示不限制）。
 */
@ConfigurationProperties(prefix = "ne4.upload")
public class Ne4UploadProperties {

	private String basePath = File.separator;
	private List<String> imgSuffixes = LocalStorageService.DEFAULT_IMG_SUFFIXES;
	private List<String> videoSuffixes = LocalStorageService.DEFAULT_VIDEO_SUFFIXES;
	private List<String> txtSuffixes = LocalStorageService.DEFAULT_TXT_SUFFIXES;
	/** 单文件大小上限（字节），{@code <= 0} 表示不限制。 */
	private long maxFileSize = -1L;
	/** 总大小配额（字节），{@code <= 0} 表示不限制。 */
	private long maxTotalSize = -1L;

	public String getBasePath() {
		return basePath;
	}

	public void setBasePath(String basePath) {
		this.basePath = basePath;
	}

	public List<String> getImgSuffixes() {
		return imgSuffixes;
	}

	public void setImgSuffixes(List<String> imgSuffixes) {
		this.imgSuffixes = imgSuffixes;
	}

	public List<String> getVideoSuffixes() {
		return videoSuffixes;
	}

	public void setVideoSuffixes(List<String> videoSuffixes) {
		this.videoSuffixes = videoSuffixes;
	}

	public List<String> getTxtSuffixes() {
		return txtSuffixes;
	}

	public void setTxtSuffixes(List<String> txtSuffixes) {
		this.txtSuffixes = txtSuffixes;
	}

	public long getMaxFileSize() {
		return maxFileSize;
	}

	public void setMaxFileSize(long maxFileSize) {
		this.maxFileSize = maxFileSize;
	}

	public long getMaxTotalSize() {
		return maxTotalSize;
	}

	public void setMaxTotalSize(long maxTotalSize) {
		this.maxTotalSize = maxTotalSize;
	}
}
