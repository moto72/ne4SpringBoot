/**
 * 
 */
package com.tmsps.ne4springboot.util;

/**
 * 经纬度距离计算工具。本工具所有方法的返回值单位均为「米」。
 *
 * @author zhangwei 396033084@qq.com
 */
public class DistUtil {
	/** 地球平均半径，单位：米（约 6371.229 千米）。 */
	private static final double R = 6371229;

	/**
	 * 使用等距圆柱投影近似计算两个经纬度坐标点之间的距离。
	 *
	 * @param longt1 经度1（度）
	 * @param lat1 纬度1（度）
	 * @param longt2 经度2（度）
	 * @param lat2 纬度2（度）
	 * @return 两点距离，单位：米（不是千米）
	 */
	public static double getDistance(double longt1, double lat1, double longt2, double lat2) {
		double x, y;
		x = (longt2 - longt1) * Math.PI * R * Math.cos(((lat1 + lat2) / 2) * Math.PI / 180) / 180;
		y = (lat2 - lat1) * Math.PI * R / 180;
		return Math.hypot(x, y);
	}

	/**
	 * 使用 Haversine 公式计算两个经纬度坐标点之间的大圆距离。
	 *
	 * @param longt1 经度1（度）
	 * @param lat1 纬度1（度）
	 * @param longt2 经度2（度）
	 * @param lat2 纬度2（度）
	 * @return 两点距离，单位：米
	 */
	public static double haversine(double longt1, double lat1, double longt2, double lat2) {
		double dLat = Math.toRadians(lat2 - lat1);
		double dLon = Math.toRadians(longt2 - longt1);
		double lat1Rad = Math.toRadians(lat1);
		double lat2Rad = Math.toRadians(lat2);
		double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
				+ Math.cos(lat1Rad) * Math.cos(lat2Rad) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
		double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
		return R * c;
	}
}
