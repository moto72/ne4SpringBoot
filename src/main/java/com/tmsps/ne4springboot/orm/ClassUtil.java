package com.tmsps.ne4springboot.orm;

import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.util.ArrayList;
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

	public static List<Field> getClassFields(Class<?> clazz) {
		List<Field> clazzField = new ArrayList<Field>();
		Field[] fields = clazz.getDeclaredFields();
		for (Field field : fields) {
			// 剔除不参与映射字段@NotMap、合成字段synthetic
			if (field.isAnnotationPresent(NotMap.class) || field.isSynthetic()) {
				continue;
			}
			clazzField.add(field);
		} // #for
		return clazzField;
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
				e.printStackTrace();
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
				e.printStackTrace();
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
				e.printStackTrace();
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
				e.printStackTrace();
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
				e.printStackTrace();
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
				e.printStackTrace();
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
				e.printStackTrace();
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

	//find Pk from Class if not have @pk return 1st
	public static Field getIdField(Class<?> clazz) {
		Field id = null;
		Field[] fields = clazz.getDeclaredFields();
		for (Field field : fields) {
			if (field.isAnnotationPresent((Class<? extends Annotation>) PK.class)) {
				id = field;
				break;
			}
		} // #for

		if (id == null) {// 如果没有PK映射，则返回第一个字段为主键,该字段不能为NotMap注解
			for (Field field : fields) {
				if (!field.isAnnotationPresent(NotMap.class)) {
					id = field;
					break;
				}
			} // #for
		}
		return id;
	}// #getIdField

	public static Object getClassVal(Field field, Object obj) {
		boolean acc = field.canAccess(obj);
		field.setAccessible(true);
		try {
			return field.get(obj);
		} catch (Exception e) {
			e.printStackTrace();
			return null;
		} finally {
			field.setAccessible(acc);
		}
	}

	public static void setClassVal(Field field, Object obj, Object val) {
		boolean acc = field.canAccess(obj);
		field.setAccessible(true);
		try {
			field.set(obj, val);
		} catch (Exception e) {
			e.printStackTrace();
		} finally {
			field.setAccessible(acc);
		}
	}
}
