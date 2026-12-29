package com.tmsps.ne4SpringBoot.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import com.tmsps.ne4springboot.annotation.Column;
import com.tmsps.ne4springboot.annotation.PK;
import com.tmsps.ne4springboot.annotation.Table;
import com.tmsps.ne4springboot.orm.ClassUtil;
import com.tmsps.ne4springboot.orm.EntityMetadata;
import com.tmsps.ne4springboot.orm.EntityMetadataCache;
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
