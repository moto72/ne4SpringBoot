package com.tmsps.ne4springboot.orm;

import java.lang.reflect.Field;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 实体元数据缓存。
 * <p>
 * 缓存键为「实体类 + 当前 {@code ne4.orm.inherited-fields} 开关状态」，每次读取元数据都会重新读取开关，
 * 不缓存开关值本身；开关变化时自然命中对应状态的元数据。同时提供 {@link #invalidate(Class)} 与
 * {@link #clear()} 失效入口（在开关 setter / configure 中也会调用）。
 */
public final class EntityMetadataCache {

	private static final ConcurrentHashMap<CacheKey, EntityMetadata> METADATA = new ConcurrentHashMap<CacheKey, EntityMetadata>();
	private static final ConcurrentHashMap<Field, String> COLUMN_NAMES = new ConcurrentHashMap<Field, String>();

	private EntityMetadataCache() {
	}

	public static EntityMetadata get(Class<?> clazz) {
		if (clazz == null) {
			throw new IllegalArgumentException("clazz must not be null");
		}
		boolean inheritedFieldsEnabled = OrmMappingSupport.isInheritedFieldsEnabled();
		CacheKey key = new CacheKey(clazz, inheritedFieldsEnabled);
		EntityMetadata metadata = METADATA.get(key);
		if (metadata == null) {
			metadata = METADATA.computeIfAbsent(key, k -> EntityMetadata.build(clazz, inheritedFieldsEnabled));
		}
		return metadata;
	}

	public static String columnName(Field field) {
		if (field == null) {
			throw new IllegalArgumentException("field must not be null");
		}
		return COLUMN_NAMES.computeIfAbsent(field, EntityMetadata::resolveColumnName);
	}

	/**
	 * 失效指定实体的全部元数据（含继承开关两种状态）。
	 */
	public static void invalidate(Class<?> clazz) {
		if (clazz == null) {
			return;
		}
		METADATA.keySet().removeIf(key -> key.entityClass().equals(clazz));
	}

	/**
	 * 清空全部元数据与列名缓存。
	 */
	public static void clear() {
		METADATA.clear();
		COLUMN_NAMES.clear();
	}

	private record CacheKey(Class<?> entityClass, boolean inheritedFieldsEnabled) {
	}
}
