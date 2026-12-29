package com.tmsps.ne4springboot.exception;

/**
 * ORM 映射异常：字段读取、类型转换、主键推断或结果集映射失败时抛出。
 * <p>
 * 异常信息只包含类名、字段名与类型名，不包含任何字段值。
 * 当 {@code ne4.orm.strict-mapping=false} 时，映射层改为输出 WARN 日志并跳过失败字段。
 *
 * @since 4.2.0.1
 */
public class NeMappingException extends NEServiceException {
	private static final long serialVersionUID = 1L;

	public NeMappingException(String message) {
		super(message);
	}

	public NeMappingException(String message, Throwable cause) {
		super(message, cause);
	}
}
