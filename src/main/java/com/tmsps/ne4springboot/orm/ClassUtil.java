package com.tmsps.ne4springboot.orm;

import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;

import com.tmsps.ne4springboot.annotation.Column;
import com.tmsps.ne4springboot.annotation.NotMap;
import com.tmsps.ne4springboot.annotation.PK;
import com.tmsps.ne4springboot.annotation.Table;
import com.tmsps.ne4springboot.annotation.UpdateIgnore;
import com.tmsps.ne4springboot.exception.NeMappingException;
import com.tmsps.ne4springboot.orm.model.DataModel;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;

/**
 * 
 * @author zhangwei 396033084@qq.com
 *
 */
public class ClassUtil {
	/**
	 * 	@Description: 获取表名称，如果没有表名称注解，则返回Class的名称
	 *	@author: zhangwei(Mr.z).396033084@qq.com
	 *	@date： 2023/05/19
	 */
	public static String getTableName(Class<? extends DataModel> clazz) {
		// 没有Table注解，返回类的SimplName
		if (!clazz.isAnnotationPresent(Table.class)) {
			return clazz.getSimpleName().toString();
		}
		// Table注解的value值不为空，返回value的值为表名称
		if (StrUtil.isNotBlank(clazz.getAnnotation(Table.class).value())) {
			return clazz.getAnnotation(Table.class).value();
		}
		//Table注解的TableName值不为空，返回TableName的值为表名称
		if (StrUtil.isNotBlank(clazz.getAnnotation(Table.class).TableName())) {
			return clazz.getAnnotation(Table.class).TableName();
		}
		// 未找到显式的表明，返回约定的类名称作为表名称
		return clazz.getSimpleName().toString();
	}

	/**
	 * 	@Description: 返回Bean中所有的字段名称
	 *	@author: zhangwei(Mr.z).396033084@qq.com
	 *	@date： 2023/05/20
	 */
	public static List<String> getPropertyName(Class<?> clazz) {
		List<String> list = new ArrayList<String>();
		List<Field> fields = getClassFields(clazz);
		for (Field field : fields) {
			// 剔除不参与映射字段@NotMap、合成字段synthetic
			if (field.isAnnotationPresent((Class<? extends Annotation>) NotMap.class) || field.isSynthetic()) {
				continue;
			}
			list.add(getColumnName(field));
		}
		return list;
	}
	
	/**
	 * @Description: 获取类型中指定注解的属性名称
	 * @author: zhangwei(Mr.z).396033084@qq.com @date： 2023/07/18
	 */
	public static List<String> getTargetAnnotationPropertyName(Class<?> clazz, Class<? extends Annotation> targetAnnotation) {
		List<String> list = new ArrayList<String>();
		List<Field> fields = getClassFields(clazz);
		for (Field field : fields) {
			if (field.isAnnotationPresent(targetAnnotation)) {
				list.add(field.getName());
			}
		}
		return list;
	}
	
	/**
	 * 	@Description: 返回不带主键字段的class属性名称
	 *	@author: zhangwei(Mr.z).396033084@qq.com
	 *	@date： 2023/05/20
	 */
	public static List<String> getPropertyNameWithoutPk(Class<?> clazz) {
		List<String> list = new ArrayList<String>();
		List<Field> fields = getClassFields(clazz);
		for (Field field : fields) {
			// 剔除不参与映射字段@NotMap、合成字段synthetic
			if (field.isAnnotationPresent((Class<? extends Annotation>) NotMap.class) || field.isAnnotationPresent((Class<? extends Annotation>) PK.class) || field.isSynthetic()) {
				continue;
			}
			list.add(getColumnName(field));
		}
		return list;
	}

	/**
	 * 返回可参与更新的数据库列名，不包含主键、更新忽略字段和 updateable=false 字段。
	 */
	public static List<String> getUpdateablePropertyNames(Class<?> clazz) {
		List<String> list = new ArrayList<String>();
		for (Field field : getClassFields(clazz)) {
			if (field.isAnnotationPresent(PK.class) || field.isAnnotationPresent(UpdateIgnore.class)) {
				continue;
			}
			if (field.isAnnotationPresent(Column.class) && !field.getAnnotation(Column.class).updateable()) {
				continue;
			}
			list.add(getColumnName(field));
		}
		return list;
	}

	/**
	 * 获取字段对应的数据库列名；Column.name 为空时沿用 Java 字段名。
	 */
	public static String getColumnName(Field field) {
		Column column = field.getAnnotation(Column.class);
		return column != null && StrUtil.isNotBlank(column.name()) ? column.name() : field.getName();
	}

	/**
	 * 返回可参与插入的字段，保持声明顺序以保证 SQL 与参数位置一致。
	 */
	public static List<Field> getInsertableFields(Class<?> clazz) {
		List<Field> list = new ArrayList<Field>();
		for (Field field : getClassFields(clazz)) {
			if (field.isAnnotationPresent(Column.class) && !field.getAnnotation(Column.class).insertable()) {
				continue;
			}
			list.add(field);
		}
		return list;
	}

	public static List<String> getInsertablePropertyNames(Class<?> clazz) {
		List<String> list = new ArrayList<String>();
		for (Field field : getInsertableFields(clazz)) {
			list.add(getColumnName(field));
		}
		return list;
	}

	public static List<Object> getInsertableValues(Object obj) {
		List<Object> list = new ArrayList<Object>();
		for (Field field : getInsertableFields(obj.getClass())) {
			list.add(getClassVal(field, obj));
		}
		return list;
	}

	/**
	 * 返回参与映射的字段：沿继承链自父类到子类收集，过滤 static、transient、synthetic 与 @NotMap 字段。
	 * 子类同名（遮蔽）字段覆盖父类字段并保留父类字段的声明位置。
	 */
	public static List<Field> getClassFields(Class<?> clazz) {
		List<Class<?>> hierarchy = new ArrayList<Class<?>>();
		hierarchy.add(clazz);
		if (OrmMappingSupport.isInheritedFieldsEnabled()) {
			for (Class<?> current = clazz.getSuperclass(); current != null && current != Object.class; current = current.getSuperclass()) {
				hierarchy.add(current);
			}
			Collections.reverse(hierarchy);
		}
		LinkedHashMap<String, Field> fieldsByName = new LinkedHashMap<String, Field>();
		for (Class<?> current : hierarchy) {
			for (Field field : current.getDeclaredFields()) {
				int modifiers = field.getModifiers();
				if (field.isSynthetic() || Modifier.isStatic(modifiers) || Modifier.isTransient(modifiers)) {
					continue;
				}
				if (field.isAnnotationPresent(NotMap.class)) {
					continue;
				}
				fieldsByName.put(field.getName(), field);
			}
		}
		return new ArrayList<Field>(fieldsByName.values());
	}

	/**
	 * 按名称查找字段（含父类继承字段），不存在时返回 null。
	 */
	public static Field getFieldByName(Class<?> clazz, String fieldName) {
		for (Class<?> current = clazz; current != null && current != Object.class; current = current.getSuperclass()) {
			try {
				return current.getDeclaredField(fieldName);
			} catch (NoSuchFieldException e) {
				// 继续向父类查找
			}
		}
		return null;
	}

	/**
	 * 	@Description: 返回属性值列表
	 *	@author: zhangwei(Mr.z).396033084@qq.com
	 *	@date： 2023/05/20
	 */
	public static List<Object> getPropertyValues(Object obj) {
		List<Object> list = new ArrayList<Object>();
		List<Field> fields = getClassFields(obj.getClass());
		for (Field field : fields) {
			// 剔除不参与映射字段@NotMap、合成字段synthetic
			if (field.isAnnotationPresent(NotMap.class) || field.isSynthetic()) {
				continue;
			}
			boolean acc = field.canAccess(obj);
			field.setAccessible(true);
			try {
				Object value = field.get(obj);
				list.add(value);
			} catch (Exception e) {
				OrmMappingSupport.handleFailure("读取字段值", field, null, asRuntime(e));
			} finally {
				field.setAccessible(acc);
			}
		} // for end
		return list;
	}
	
	public static List<Object> getValuesPar(Object obj) {
		List<Object> list = new ArrayList<Object>();
		List<Field> fields = getClassFields(obj.getClass());
		for (Field field : fields) {
			// 剔除不参与映射字段@NotMap、合成字段synthetic
			if (field.isAnnotationPresent(NotMap.class) || field.isSynthetic()) {
				continue;
			}
			boolean acc = field.canAccess(obj);
			field.setAccessible(true);
			try {
				Object value = field.get(obj);
				list.add(value);
			} catch (Exception e) {
				OrmMappingSupport.handleFailure("读取字段值", field, null, asRuntime(e));
			} finally {
				field.setAccessible(acc);
			}
		} // for end
		return list;
	}

	/**
	 * 	@Description: 获取Modelbean 属性名称和属性值MAP
	 *	@author: zhangwei(Mr.z).396033084@qq.com
	 *	@date： 2015/10/12
	 */
	public static LinkedHashMap<Object, Object> getClassKeyVal(final Object obj) {
		LinkedHashMap<Object, Object> classMap = new LinkedHashMap<Object, Object>();
		List<Field> fields = getClassFields(obj.getClass());
		for (Field field : fields) {
			// 剔除不参与映射字段@NotMap、合成字段synthetic
			if (field.isAnnotationPresent(NotMap.class) || field.isSynthetic()) {
				continue;
			}
			boolean acc = field.canAccess(obj);
			field.setAccessible(true);
			try {// name and value
				classMap.put(field.getName(), field.get(obj));
			} catch (Exception e) {
				OrmMappingSupport.handleFailure("读取字段值", field, null, asRuntime(e));
			} finally {
				field.setAccessible(acc);
			}
		} // for end
		return classMap;
	}

	/**
	 * 获取Modelbean 属性名称和属性值MAP author zhangwei 2015年10月12日 下午5:26:10
	 */
	public static LinkedHashMap<Object, Object> getClassKeyValWithoutPk(final Object obj) {
		LinkedHashMap<Object, Object> classMap = new LinkedHashMap<Object, Object>();
		List<Field> fields = getClassFields(obj.getClass());
		for (Field field : fields) {
			if (field.isAnnotationPresent(NotMap.class) || field.isAnnotationPresent(PK.class)) {
				continue;
			}
			boolean acc = field.canAccess(obj);
			field.setAccessible(true);
			try {// name and value
				classMap.put(field.getName(), field.get(obj));
			} catch (Exception e) {
				OrmMappingSupport.handleFailure("读取字段值", field, null, asRuntime(e));
			} finally {
				field.setAccessible(acc);
			}
		} // for end
		return classMap;
	}

	/**
	 * @Description: 用于获取对象中属性的值，剔除PK和Insertable的对象
	 * @author: Mr72
	 * @date: 2023-01-18 11:46:18
	 * @param obj
	 * @return
	 */
	public static LinkedHashMap<Object, Object> getClassKeyValWithoutPkAndInsertable(final Object obj) {
		LinkedHashMap<Object, Object> classMap = new LinkedHashMap<Object, Object>();
		List<Field> fields = getClassFields(obj.getClass());
		for (Field field : fields) {
			if (field.isAnnotationPresent(NotMap.class) || field.isAnnotationPresent(PK.class)) {
				continue;
			}
			if (field.isAnnotationPresent(Column.class) && !field.getAnnotation(Column.class).insertable()) {
				continue;
			}
			boolean acc = field.canAccess(obj);
			field.setAccessible(true);
			try {// name and value
				classMap.put(field.getName(), field.get(obj));
			} catch (Exception e) {
				OrmMappingSupport.handleFailure("读取字段值", field, null, asRuntime(e));
			} finally {
				field.setAccessible(acc);
			}
		} // for end
		return classMap;
	}

	/**
	 * @Description: 用于获取对象中属性的值，剔除PK和Updateable的对象
	 * @author: Mr72
	 * @date: 2023-01-18 11:46:18
	 * @param obj
	 * @return
	 */
	public static LinkedHashMap<Object, Object> getClassKeyValWithoutPkAndUpdateable(final Object obj) {
		LinkedHashMap<Object, Object> classMap = new LinkedHashMap<Object, Object>();
		List<Field> fields = getClassFields(obj.getClass());
		for (Field field : fields) {
			if (field.isAnnotationPresent(NotMap.class) || field.isAnnotationPresent(PK.class) || field.isAnnotationPresent(UpdateIgnore.class)) {
				continue;
			}
			if (field.isAnnotationPresent(Column.class) && !field.getAnnotation(Column.class).updateable()) {
				continue;
			}
			boolean acc = field.canAccess(obj);
			field.setAccessible(true);
			try {// name and value
				classMap.put(field.getName(), field.get(obj));
			} catch (Exception e) {
				OrmMappingSupport.handleFailure("读取字段值", field, null, asRuntime(e));
			} finally {
				field.setAccessible(acc);
			}
		} // for end
		return classMap;
	}

	/**
	 * 获取可更新且非空的普通字段，不包含主键和更新忽略字段。
	 */
	public static LinkedHashMap<Object, Object> getClassKeyValNotNullWithoutPkAndUpdateable(final Object obj) {
		LinkedHashMap<Object, Object> classMap = getClassKeyValWithoutPkAndUpdateable(obj);
		classMap.entrySet().removeIf(entry -> entry.getValue() == null);
		return classMap;
	}
	/**
	 * 除去bean中为null的属性 author zhangwei 2015年10月12日 下午7:12:00
	 */
	public static LinkedHashMap<Object, Object> getClassKeyValNotNull(final Object obj) {
		LinkedHashMap<Object, Object> classMap = getClassKeyVal(obj);
		Iterator<Entry<Object, Object>> entries = classMap.entrySet().iterator();
		while (entries.hasNext()) {
			Map.Entry<Object, Object> entry = entries.next();
			if (entry.getValue() == null) {
				entries.remove();
			}
		}
		return classMap;
	}

	//DataModel里的PK和所有不为空的属性
	public static LinkedHashMap<Object, Object> getClassKeyValNotNullAndPK(final Object obj) {
		LinkedHashMap<Object, Object> classMap = new LinkedHashMap<Object, Object>();
		List<Field> fields = getClassFields(obj.getClass());
		for (Field field : fields) {
			if (field.isAnnotationPresent(NotMap.class) || field.isSynthetic()) {
				continue;
			}
			boolean acc = field.canAccess(obj);
			field.setAccessible(true);
			try {// name and value
				if (field.isAnnotationPresent(PK.class)) {//如果为PK
					classMap.put(field.getName(), field.get(obj));
				} else if (ObjectUtil.isNotNull(field.get(obj))) {
					classMap.put(field.getName(), field.get(obj));
				}
			} catch (Exception e) {
				OrmMappingSupport.handleFailure("读取字段值", field, null, asRuntime(e));
			} finally {
				field.setAccessible(acc);
			}
		} // for end
		return classMap;
	}

	//将Map中的Key转换成List
	public static List<Object> getKeyList(final Map<Object, Object> map) {
		Set<Object> keys = map.keySet();
		return new ArrayList<Object>(keys);
	}

	//将Map中的values转换为List
	public static List<Object> getValList(final Map<Object, Object> map) {
		return new ArrayList<Object>(map.values());
	}

	/**
	 * 获取主键字段：优先 {@code @PK}；无 {@code @PK} 时仅在 {@code id} 或 {@code <表名>_id}
	 * 候选中推断；推断不到时严格模式抛出 {@link NeMappingException}，宽松模式输出 WARN 并退回第一个映射字段。
	 */
	public static Field getIdField(Class<?> clazz) {
		List<Field> fields = getClassFields(clazz);
		if (fields.isEmpty()) {
			throw new NeMappingException("实体没有任何可映射字段: " + clazz.getName());
		}
		for (Field field : fields) {
			if (field.isAnnotationPresent((Class<? extends Annotation>) PK.class)) {
				return field;
			}
		}
		String tableId = resolveTableName(clazz) + "_id";
		for (Field field : fields) {
			String fieldName = field.getName();
			String columnName = getColumnName(field);
			if ("id".equalsIgnoreCase(fieldName) || tableId.equalsIgnoreCase(fieldName)
					|| "id".equalsIgnoreCase(columnName) || tableId.equalsIgnoreCase(columnName)) {
				return field;
			}
		}
		OrmMappingSupport.handleFailure("主键推断", clazz.getName() + "（候选字段: id、" + tableId + "）",
				new IllegalArgumentException("未找到 @PK 标注且无法从 id 或 " + tableId + " 推断主键"));
		// 宽松模式兼容旧行为：退回第一个映射字段
		return fields.get(0);
	}// #getIdField

	private static String resolveTableName(Class<?> clazz) {
		if (DataModel.class.isAssignableFrom(clazz)) {
			@SuppressWarnings("unchecked")
			Class<? extends DataModel> modelClass = (Class<? extends DataModel>) clazz;
			return getTableName(modelClass);
		}
		return clazz.getSimpleName();
	}

	public static Object getClassVal(Field field, Object obj) {
		boolean acc = field.canAccess(obj);
		field.setAccessible(true);
		try {
			return field.get(obj);
		} catch (Exception e) {
			OrmMappingSupport.handleFailure("读取字段值", field, null, asRuntime(e));
			return null;
		} finally {
			field.setAccessible(acc);
		}
	}

	/**
	 * 给字段赋值。签名（{@code void}）与行为保持不变：赋值前按字段类型转换；转换或赋值失败时严格模式抛出
	 * {@link NeMappingException}，宽松模式输出 WARN 并跳过该字段。
	 * 需要感知写入是否成功时请使用 {@link #trySetClassVal(Field, Object, Object)}。
	 */
	public static void setClassVal(Field field, Object obj, Object val) {
		trySetClassVal(field, obj, val);
	}

	/**
	 * 给字段赋值并返回是否写入成功：赋值前按字段类型转换；转换或赋值失败时严格模式抛出
	 * {@link NeMappingException}，宽松模式输出 WARN、跳过该字段并返回 {@code false}。
	 */
	public static boolean trySetClassVal(Field field, Object obj, Object val) {
		Object converted;
		try {
			converted = OrmMappingSupport.convert(val, field.getType());
		} catch (RuntimeException e) {
			OrmMappingSupport.handleFailure("字段赋值", field, val, e);
			return false;
		}
		if (converted == null && field.getType().isPrimitive()) {
			OrmMappingSupport.handleFailure("字段赋值", field, val,
					new IllegalArgumentException("null 不能赋给基本类型"));
			return false;
		}
		boolean acc = field.canAccess(obj);
		field.setAccessible(true);
		try {
			field.set(obj, converted);
			return true;
		} catch (Exception e) {
			OrmMappingSupport.handleFailure("字段赋值", field, val, asRuntime(e));
			return false;
		} finally {
			field.setAccessible(acc);
		}
	}

	private static RuntimeException asRuntime(Exception e) {
		return e instanceof RuntimeException runtime ? runtime : new IllegalStateException(e);
	}
}
