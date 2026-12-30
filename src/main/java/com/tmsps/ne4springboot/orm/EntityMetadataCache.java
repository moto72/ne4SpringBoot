package com.tmsps.ne4springboot.orm;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicReferenceArray;

import com.tmsps.ne4springboot.exception.NeMappingException;

/**
 * 实体元数据缓存。
 * <p>
 * 使用 {@link ClassValue} 弱关联实体类：元数据只随类存在而存在，实体类被卸载时 JVM 自动释放对应缓存，
 * 不持有 {@code Class} / {@code ClassLoader} 的全局强引用，避免应用热部署或动态类加载导致的泄漏。
 * 缓存键为「实体类 + 当前 {@code ne4.orm.inherited-fields} 开关状态」，每次读取元数据都会重新读取开关，
 * 不缓存开关值本身；同时提供 {@link #invalidate(Class)} 与 {@link #clear()} 失效入口
 * （在开关 setter / configure 中也会调用）。
 */
public final class EntityMetadataCache {

	/** ClassValue 实例整体替换用于实现 clear()（ClassValue 不支持遍历全部类）。 */
	private static final AtomicReference<ClassValue<AtomicReferenceArray<EntityMetadata>>> METADATA = new AtomicReference<>(
			newMetadataClassValue());
	private static final AtomicReference<ClassValue<ConcurrentHashMap<Field, String>>> COLUMN_NAMES = new AtomicReference<>(
			newColumnNamesClassValue());
	/**
	 * 每个类声明的规范字段对象（按声明顺序）：构建时一次性开启访问权限，后续字段读取/赋值复用同一对象，
	 * 避免每次访问反射 API 返回新 Field 实例后反复调用 setAccessible。
	 */
	private static final ClassValue<CanonicalFields> CANONICAL_FIELDS = new ClassValue<CanonicalFields>() {
		@Override
		protected CanonicalFields computeValue(Class<?> type) {
			List<Field> fields = new ArrayList<Field>();
			Map<String, Field> byName = new HashMap<String, Field>();
			for (Field field : type.getDeclaredFields()) {
				try {
					field.trySetAccessible();
				} catch (RuntimeException ignored) {
					// 保持默认访问权限，由调用方处理不可访问异常
				}
				fields.add(field);
				byName.putIfAbsent(field.getName(), field);
			}
			return new CanonicalFields(List.copyOf(fields), Map.copyOf(byName));
		}
	};
	private static final ClassValue<Map<Field, Boolean>> OPENED_EXTERNALS = new ClassValue<Map<Field, Boolean>>() {
		@Override
		protected Map<Field, Boolean> computeValue(Class<?> type) {
			return Collections.synchronizedMap(new IdentityHashMap<Field, Boolean>());
		}
	};
	private static final ClassValue<Optional<Constructor<?>>> NO_ARG_CONSTRUCTORS = new ClassValue<Optional<Constructor<?>>>() {
		@Override
		protected Optional<Constructor<?>> computeValue(Class<?> type) {
			try {
				Constructor<?> constructor = type.getDeclaredConstructor();
				try {
					constructor.trySetAccessible();
				} catch (RuntimeException ignored) {
					// 保持默认访问权限，由调用方处理不可访问异常
				}
				return Optional.of(constructor);
			} catch (NoSuchMethodException | RuntimeException e) {
				return Optional.empty();
			}
		}
	};

	private EntityMetadataCache() {
	}

	private static ClassValue<AtomicReferenceArray<EntityMetadata>> newMetadataClassValue() {
		return new ClassValue<AtomicReferenceArray<EntityMetadata>>() {
			@Override
			protected AtomicReferenceArray<EntityMetadata> computeValue(Class<?> type) {
				return new AtomicReferenceArray<EntityMetadata>(2);
			}
		};
	}

	private static ClassValue<ConcurrentHashMap<Field, String>> newColumnNamesClassValue() {
		return new ClassValue<ConcurrentHashMap<Field, String>>() {
			@Override
			protected ConcurrentHashMap<Field, String> computeValue(Class<?> type) {
				return new ConcurrentHashMap<Field, String>();
			}
		};
	}

	public static EntityMetadata get(Class<?> clazz) {
		if (clazz == null) {
			throw new IllegalArgumentException("clazz must not be null");
		}
		boolean inheritedFieldsEnabled = OrmMappingSupport.isInheritedFieldsEnabled();
		int index = inheritedFieldsEnabled ? 1 : 0;
		AtomicReferenceArray<EntityMetadata> holder = METADATA.get().get(clazz);
		EntityMetadata metadata = holder.get(index);
		if (metadata == null) {
			EntityMetadata built = EntityMetadata.build(clazz, inheritedFieldsEnabled);
			if (holder.compareAndSet(index, null, built)) {
				metadata = built;
			} else {
				metadata = holder.get(index);
			}
		}
		return metadata;
	}

	public static String columnName(Field field) {
		if (field == null) {
			throw new IllegalArgumentException("field must not be null");
		}
		ConcurrentHashMap<Field, String> names = COLUMN_NAMES.get().get(field.getDeclaringClass());
		return names.computeIfAbsent(field, EntityMetadata::resolveColumnName);
	}

	/**
	 * 返回指定类声明的规范字段列表（已一次性开启访问权限）。
	 */
	public static List<Field> declaredFields(Class<?> type) {
		return CANONICAL_FIELDS.get(type).fields();
	}

	/**
	 * 按名称返回指定类声明的规范字段（已一次性开启访问权限）；不存在时返回 null。
	 */
	public static Field declaredField(Class<?> type, String fieldName) {
		return CANONICAL_FIELDS.get(type).byName().get(fieldName);
	}

	/**
	 * 开启字段访问权限；对同一 Field 实例只调用一次，运行期不再反复切换 {@code setAccessible}。
	 */
	public static void openAccess(Field field) {
		if (field == null) {
			return;
		}
		Map<Field, Boolean> opened = OPENED_EXTERNALS.get(field.getDeclaringClass());
		synchronized (opened) {
			if (opened.containsKey(field)) {
				return;
			}
			opened.put(field, Boolean.TRUE);
		}
		try {
			field.trySetAccessible();
		} catch (RuntimeException ignored) {
			// 保持默认访问权限，由调用方处理不可访问异常
		}
	}

	private record CanonicalFields(List<Field> fields, Map<String, Field> byName) {
	}

	/**
	 * 通过无参构造器实例化映射实体；构造器按类缓存并只开启一次访问权限。
	 *
	 * @param type 目标类型
	 * @param <T> 目标类型
	 * @return 新实例
	 * @throws NeMappingException 缺少无参构造器或实例化失败时抛出
	 */
	public static <T> T newInstance(Class<T> type) {
		if (type == null) {
			throw new IllegalArgumentException("type must not be null");
		}
		Optional<Constructor<?>> constructor = NO_ARG_CONSTRUCTORS.get(type);
		if (constructor.isEmpty()) {
			throw new NeMappingException("无法实例化映射实体: " + type.getName(),
					new NoSuchMethodException(type.getName()));
		}
		try {
			@SuppressWarnings("unchecked")
			T instance = (T) constructor.get().newInstance();
			return instance;
		} catch (Exception e) {
			throw new NeMappingException("无法实例化映射实体: " + type.getName(), e);
		}
	}

	/**
	 * 失效指定实体的全部元数据（含继承开关两种状态）。
	 */
	public static void invalidate(Class<?> clazz) {
		if (clazz == null) {
			return;
		}
		METADATA.get().remove(clazz);
	}

	/**
	 * 清空全部元数据与列名缓存（整体替换 ClassValue 实例）。
	 */
	public static void clear() {
		METADATA.set(newMetadataClassValue());
		COLUMN_NAMES.set(newColumnNamesClassValue());
	}
}
