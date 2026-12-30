package com.tmsps.ne4SpringBoot.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import com.tmsps.ne4springboot.annotation.Column;
import com.tmsps.ne4springboot.annotation.PK;
import com.tmsps.ne4springboot.annotation.Table;
import com.tmsps.ne4springboot.annotation.NeStatus;
import com.tmsps.ne4springboot.annotation.NeVersion;
import com.tmsps.ne4springboot.orm.ClassUtil;
import com.tmsps.ne4springboot.orm.EntityMetadata;
import com.tmsps.ne4springboot.orm.EntityMetadataCache;
import com.tmsps.ne4springboot.orm.MySQLUtil;
import com.tmsps.ne4springboot.orm.OrmMappingSupport;
import com.tmsps.ne4springboot.orm.model.DataModel;

/**
 * WP-2.2 元数据缓存测试：命中、开关切换感知/失效、不可变性。
 */
class EntityMetadataCacheTest {

    @AfterEach
    void reset() {
        System.clearProperty(OrmMappingSupport.INHERITED_FIELDS_PROPERTY);
        System.clearProperty(OrmMappingSupport.STRICT_MAPPING_PROPERTY);
        OrmMappingSupport.configure(new MockEnvironment());
        EntityMetadataCache.clear();
    }

    @Test
    void metadataIsCachedPerClassAndSwitchState() {
        EntityMetadata first = EntityMetadataCache.get(CacheChild.class);
        EntityMetadata second = EntityMetadataCache.get(CacheChild.class);
        assertSame(first, second);
        assertEquals(List.of("id", "created", "name"), first.getFields().stream().map(Field::getName)
                .collect(Collectors.toList()));

        EntityMetadataCache.invalidate(CacheChild.class);
        EntityMetadata afterInvalidate = EntityMetadataCache.get(CacheChild.class);
        assertNotSame(first, afterInvalidate);
        assertEquals(first.getFields(), afterInvalidate.getFields());
    }

    @Test
    void inheritedSwitchRuntimeChangesAreObservedWithoutManualInvalidation() {
        // 默认开启：含父类字段
        assertTrue(ClassUtil.getClassFields(CacheChild.class).stream().anyMatch(f -> f.getName().equals("created")));

        // 直接通过系统属性切换（不经过 setter/configure 的缓存清理）：仍必须命中关闭状态的元数据
        System.setProperty(OrmMappingSupport.INHERITED_FIELDS_PROPERTY, "false");
        List<String> fieldsWithoutInherited = ClassUtil.getClassFields(CacheChild.class).stream().map(Field::getName)
                .collect(Collectors.toList());
        assertEquals(List.of("name"), fieldsWithoutInherited);

        // 切回默认：父类字段恢复
        System.clearProperty(OrmMappingSupport.INHERITED_FIELDS_PROPERTY);
        assertTrue(ClassUtil.getClassFields(CacheChild.class).stream().anyMatch(f -> f.getName().equals("created")));
    }

    @Test
    void setterAndConfigureClearMetadataCache() {
        EntityMetadata before = EntityMetadataCache.get(CacheChild.class);
        OrmMappingSupport.setInheritedFields(false);
        EntityMetadata afterSetter = EntityMetadataCache.get(CacheChild.class);
        assertNotSame(before, afterSetter);
        assertFalse(afterSetter.isInheritedFieldsEnabled());

        OrmMappingSupport.configure(new MockEnvironment());
        EntityMetadata afterConfigure = EntityMetadataCache.get(CacheChild.class);
        assertNotSame(afterSetter, afterConfigure);
        assertTrue(afterConfigure.isInheritedFieldsEnabled());
    }

    @Test
    void returnedCollectionsAreImmutable() {
        List<Field> fields = ClassUtil.getClassFields(CacheChild.class);
        assertThrows(UnsupportedOperationException.class, () -> fields.add(CacheChild.class.getDeclaredFields()[0]));

        List<String> propertyNames = ClassUtil.getPropertyName(CacheChild.class);
        assertThrows(UnsupportedOperationException.class, () -> propertyNames.add("hacked"));

        List<Field> insertable = ClassUtil.getInsertableFields(CacheChild.class);
        assertThrows(UnsupportedOperationException.class, () -> insertable.clear());

        List<String> updateable = ClassUtil.getUpdateablePropertyNames(CacheChild.class);
        assertThrows(UnsupportedOperationException.class, () -> updateable.remove(0));
    }

    @Test
    void columnNamesAndPrimaryKeyFollowCachedMetadata() {
        EntityMetadata metadata = EntityMetadataCache.get(CacheChild.class);
        assertEquals("record_id", ClassUtil.getColumnName(metadata.getPrimaryKeyField()));
        assertEquals("cache_child", metadata.getTableName());
        assertEquals("id", ClassUtil.getIdField(CacheChild.class).getName());
        assertEquals(List.of("record_id", "created", "name"), ClassUtil.getInsertablePropertyNames(CacheChild.class));
    }

    @Test
    void precompiledSqlIsCachedPerVariantAndSwitchDoesNotRebuild() {
        String insert = MySQLUtil.getInsSQL(CacheChild.class);
        String update = MySQLUtil.getUpdateSQL(CacheChild.class);
        String delete = MySQLUtil.getDelRealSQL(CacheChild.class);
        String select = MySQLUtil.getSelectSQL(CacheChild.class, false);
        String namedInsert = MySQLUtil.getNamedParameterInsertSQL(CacheChild.class);
        String namedUpdate = MySQLUtil.getNamedParameterUpdateSQL(CacheChild.class);

        assertSame(insert, MySQLUtil.getInsSQL(CacheChild.class));
        assertSame(update, MySQLUtil.getUpdateSQL(CacheChild.class));
        assertSame(delete, MySQLUtil.getDelRealSQL(CacheChild.class));
        assertSame(select, MySQLUtil.getSelectSQL(CacheChild.class, false));
        assertSame(namedInsert, MySQLUtil.getNamedParameterInsertSQL(CacheChild.class));
        assertSame(namedUpdate, MySQLUtil.getNamedParameterUpdateSQL(CacheChild.class));

        String annotatedDelete = MySQLUtil.getDelRealSQL(CacheAnnotated.class);
        OrmMappingSupport.setLogicalDeleteEnabled(true);
        String logicalDelete = MySQLUtil.getDelRealSQL(CacheAnnotated.class);
        assertNotEquals(annotatedDelete, logicalDelete);
        assertSame(logicalDelete, MySQLUtil.getDelRealSQL(CacheAnnotated.class));
        OrmMappingSupport.setLogicalDeleteEnabled(false);
        assertSame(annotatedDelete, MySQLUtil.getDelRealSQL(CacheAnnotated.class));

        String plainUpdate = MySQLUtil.getUpdateSQL(CacheAnnotated.class);
        OrmMappingSupport.setOptimisticLockEnabled(true);
        String optimisticUpdate = MySQLUtil.getUpdateSQL(CacheAnnotated.class);
        assertNotEquals(plainUpdate, optimisticUpdate);
        assertSame(optimisticUpdate, MySQLUtil.getUpdateSQL(CacheAnnotated.class));
        OrmMappingSupport.setOptimisticLockEnabled(false);
        assertSame(plainUpdate, MySQLUtil.getUpdateSQL(CacheAnnotated.class));
    }

    @Test
    void shadowedFieldsAreDetectedWithoutChangingMappingResult() {
        EntityMetadata metadata = EntityMetadataCache.get(ShadowChild.class);
        assertEquals(List.of("id", "name"), metadata.getFields().stream().map(Field::getName)
                .collect(Collectors.toList()));
        Field nameField = metadata.getFields().get(1);
        assertEquals(ShadowChild.class, nameField.getDeclaringClass());
        assertEquals(1, metadata.getShadowedFields().size());
        EntityMetadata.ShadowedField shadowed = metadata.getShadowedFields().get(0);
        assertEquals("name", shadowed.fieldName());
        assertEquals(ShadowBase.class, shadowed.parentField().getDeclaringClass());
        assertEquals(ShadowChild.class, shadowed.childField().getDeclaringClass());
        assertEquals("insert into shadow_child(`id`,`name`) values (?, ?)",
                MySQLUtil.getInsSQL(ShadowChild.class));
    }

    @Test
    void metadataCacheDoesNotPreventClassUnloading() throws Exception {
        WeakReference<Class<?>> reference = cacheIsolatedClass();
        for (int i = 0; i < 100 && reference.get() != null; i++) {
            System.gc();
            System.runFinalization();
            Thread.sleep(20);
        }
        assertNull(reference.get(), "元数据缓存必须与 Class 弱关联，不能阻止类卸载");
    }

    private static WeakReference<Class<?>> cacheIsolatedClass() throws Exception {
        IsolatedClassLoader loader = new IsolatedClassLoader();
        Class<?> isolated = loader.defineIsolatedClass("Ne4IsolatedCacheProbe");
        EntityMetadata metadata = EntityMetadataCache.get(isolated);
        assertNotNull(metadata);
        assertSame(metadata, EntityMetadataCache.get(isolated));
        return new WeakReference<>(isolated);
    }

    static class IsolatedClassLoader extends ClassLoader {
        IsolatedClassLoader() {
            super(EntityMetadataCacheTest.class.getClassLoader());
        }

        Class<?> defineIsolatedClass(String name) throws IOException {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(0xCAFEBABE);
            out.writeShort(0);
            out.writeShort(65);
            out.writeShort(5);
            out.writeByte(1);
            out.writeUTF(name);
            out.writeByte(7);
            out.writeShort(1);
            out.writeByte(1);
            out.writeUTF("java/lang/Object");
            out.writeByte(7);
            out.writeShort(3);
            out.writeShort(0x0021);
            out.writeShort(2);
            out.writeShort(4);
            out.writeShort(0);
            out.writeShort(0);
            out.writeShort(0);
            out.writeShort(0);
            out.flush();
            byte[] data = bytes.toByteArray();
            return defineClass(name, data, 0, data.length);
        }
    }

    static class ShadowBase extends DataModel {
        @PK
        protected Long id;
        protected String name;
    }

    @Table("shadow_child")
    static class ShadowChild extends ShadowBase {
        private String name;
    }

    @Table("cache_annot")
    static class CacheAnnotated extends DataModel {
        @PK
        private Long id;
        @NeVersion
        private Long version;
        @NeStatus
        private Integer status;
    }

    static class CacheBase extends DataModel {
        @PK
        @Column(name = "record_id")
        protected Long id;
        protected Long created;
    }

    @Table("cache_child")
    static class CacheChild extends CacheBase {
        private String name;
    }
}
