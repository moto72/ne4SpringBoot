package com.tmsps.ne4springboot.security;

/**
 * {@code @NeTokenCheck} 防重复提交令牌存储 SPI：由业务提供实现（例如基于 Redis 的 SETNX 语义）。
 * 在 {@code ne4.web.token-check-enabled=true} 时用于原子地获取一次性操作令牌。
 */
public interface TokenStore {

	/**
	 * 尝试获取操作令牌。
	 *
	 * @param token 令牌键
	 * @param expireSeconds 过期秒数
	 * @return 首次获取成功返回 true；令牌已存在（重复提交）返回 false
	 */
	boolean tryAcquire(String token, long expireSeconds);
}
