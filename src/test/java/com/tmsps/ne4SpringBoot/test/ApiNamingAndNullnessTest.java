package com.tmsps.ne4SpringBoot.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.TypeVariable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;

import com.alibaba.fastjson2.JSONObject;
import com.tmsps.ne4springboot.annotation.PK;
import com.tmsps.ne4springboot.annotation.Table;
import com.tmsps.ne4springboot.base.BaseMySQLService;
import com.tmsps.ne4springboot.base.IBaseService;
import com.tmsps.ne4springboot.exception.NEServiceException;
import com.tmsps.ne4springboot.orm.model.DataModel;
import com.tmsps.ne4springboot.orm.page.Page;
import com.tmsps.ne4springboot.orm.page.PageResult;
import com.tmsps.ne4springboot.orm.param.ParameterBean;
import com.tmsps.ne4springboot.util.JsonUtil;

/**
 * WP-3.8 测试：泛型关联、findOptionalById/getById、paginate 命名委托、PageResult、JSpecify 与 JSON 字段兼容。
 */
class ApiNamingAndNullnessTest {

    @Test
    void genericSignaturesAssociateResultTypeWithClassParameter() throws Exception {
        Method findById = IBaseService.class.getMethod("findById", Object.class, Class.class);
        TypeVariable<Method>[] typeParameters = findById.getTypeParameters();
        assertEquals(1, typeParameters.length);
        assertEquals("T", typeParameters[0].getName());
        assertEquals(DataModel.class, typeParameters[0].getBounds()[0]);

        Method impl = BaseMySQLService.class.getMethod("findById", Object.class, Class.class);
        assertEquals(DataModel.class, impl.getTypeParameters()[0].getBounds()[0]);
    }

    @Test
    void optionalAndGetByIdDefaultMethodsBehaveAsDocumented() throws Exception {
        assertEquals(true, IBaseService.class.getMethod("findOptionalById", Object.class, Class.class).isDefault());
        assertEquals(true, IBaseService.class.getMethod("getById", Object.class, Class.class).isDefault());

        StubFindByIdJdbcTemplate jdbc = new StubFindByIdJdbcTemplate();
        BaseMySQLService service = new BaseMySQLService(jdbc, null);
        NamedEntity entity = new NamedEntity();
        jdbc.result = entity;

        assertSame(entity, service.findById(1L, NamedEntity.class));
        assertEquals(Optional.of(entity), service.findOptionalById(1L, NamedEntity.class));
        assertSame(entity, service.getById(1L, NamedEntity.class));
        assertTrue(jdbc.lastSql.startsWith("select id,name from  named_row where id = ?"));

        jdbc.result = null;
        assertEquals(Optional.empty(), service.findOptionalById(2L, NamedEntity.class));
        NEServiceException error = assertThrows(NEServiceException.class,
                () -> service.getById(2L, NamedEntity.class));
        assertFalse(error.getMessage().contains("2"));
    }

    @Test
    void paginateCanonicalMethodsDelegateAndOldSpellingIsDeprecated() throws Exception {
        Method oldMethod = IBaseService.class.getMethod("pageinate", int.class, int.class, String.class, String.class,
                Object[].class);
        assertTrue(oldMethod.isAnnotationPresent(Deprecated.class));
        assertFalse(oldMethod.isDefault());
        assertTrue(Modifier.isAbstract(oldMethod.getModifiers()));
        Method newMethod = IBaseService.class.getMethod("paginate", int.class, int.class, String.class, String.class,
                Object[].class);
        assertTrue(newMethod.isDefault());
        assertFalse(newMethod.isAnnotationPresent(Deprecated.class));

        StubPagingJdbcTemplate jdbc = new StubPagingJdbcTemplate();
        jdbc.countResult = 12L;
        BaseMySQLService service = new BaseMySQLService(jdbc, null);
        Page viaNew = service.paginate(1, 5, "select *", "from t where a = ?", 3);
        assertEquals(12L, viaNew.getTotal());
        assertEquals("SELECT COUNT(*) from t where a = ?", jdbc.countSql);
        assertEquals("select * from t where a = ? LIMIT ?,?", jdbc.pageSql);

        jdbc.countResult = 12L;
        Page viaOld = service.pageinate(1, 5, "select *", "from t where a = ?", 3);
        assertEquals(12L, viaOld.getTotal());
    }

    @Test
    void paginateDefaultChainCallsSubclassPageinateOverride() {
        CountingPageinateService service = new CountingPageinateService();
        Page result = service.paginate(new Page(2, 5), "select *", "from t where a = ?", 1);

        assertEquals(1, service.pageinateCalls);
        assertEquals(2, result.getPageNumber());
        assertEquals(5, result.getPageSize());

        service.paginate(new Page(1, 10), "select *", "from t");
        assertEquals(2, service.pageinateCalls);
    }

    static class CountingPageinateService extends BaseMySQLService {
        int pageinateCalls;

        CountingPageinateService() {
            super(null, null);
        }

        @Override
        public Page pageinate(int pageNumber, int pageSize, String select, String sqlExceptSelect, Object... paras) {
            pageinateCalls++;
            return new Page(pageNumber, pageSize);
        }
    }

    @Test
    void parameterBeanProvidesCanonicalParametersAndDeprecatedOldSpelling() throws Exception {
        ParameterBean bean = ParameterBean.selectAll().from("t").where("a = ?", 1);
        assertEquals(List.of(1), bean.getParameters());
        Method legacy = ParameterBean.class.getMethod("getParametes");
        assertTrue(legacy.isAnnotationPresent(Deprecated.class));
        assertTrue(ParameterBean.class.getMethod("getParameters").getReturnType().equals(List.class));
    }

    @Test
    void pageResultComputesNavigationFlagsAndSerializesFields() {
        PageResult<String> middle = PageResult.of(List.of("a", "b"), 5, 2, 2);
        assertTrue(middle.hasNext());
        assertTrue(middle.hasPrevious());
        assertFalse(PageResult.of(List.of(), 4, 2, 2).hasNext());
        assertFalse(PageResult.of(List.of(), 4, 1, 2).hasPrevious());
        JSONObject json = JsonUtil.toJsonString(middle) == null ? null
                : JSONObject.parseObject(JsonUtil.toJsonString(middle));
        assertEquals(5L, json.getLongValue("total"));
        assertEquals(2, json.getIntValue("page"));
        assertEquals(2, json.getIntValue("size"));
        assertTrue(json.containsKey("records"));
    }

    @Test
    void pageRetainsLegacyJsonFieldNamesAndAddsCanonicalIsFirstAlias() {
        Page page = new Page(1, 10);
        page.setSearchCount(false);
        page.setFirst(true);
        assertTrue(page.isFirst());
        assertTrue(page.isFrist());
        JSONObject json = new JSONObject();
        Page parsed = com.alibaba.fastjson2.JSON.parseObject(page.toJsonString(), Page.class);
        assertEquals(page.getPageNumber(), parsed.getPageNumber());
        assertEquals(page.getPageSize(), parsed.getPageSize());
        assertEquals(page.getTotalRow(), parsed.getTotalRow());
        String text = page.toJsonString();
        for (String key : List.of("frist", "haveNext", "havePrevious", "last", "list", "pageNumber", "pageSize",
                "searchCount", "total", "totalPage", "totalRow")) {
            assertTrue(text.contains("\"" + key + "\""), "缺少旧 JSON 字段: " + key);
        }
        assertFalse(text.contains("\"first\""));
        assertTrue(json.isEmpty());
    }

    @Test
    void packagesAreAnnotatedNullMarked() {
        List<String> packages = List.of("annotation", "base", "bean", "config", "exception", "orm",
                "orm.model", "orm.page", "orm.param", "security", "serializer", "storage", "util");
        for (String pkg : packages) {
            String path = "com/tmsps/ne4springboot/" + pkg.replace('.', '/') + "/package-info.class";
            try {
                Class<?> info = Class.forName("com.tmsps.ne4springboot." + pkg + ".package-info");
                assertTrue(info.isAnnotationPresent(org.jspecify.annotations.NullMarked.class),
                        "缺少 @NullMarked: " + pkg);
            } catch (ClassNotFoundException e) {
                throw new AssertionError("缺少 package-info: " + path, e);
            }
        }
    }

    @Table("named_row")
    public static class NamedEntity extends DataModel {
        private static final long serialVersionUID = 1L;
        @PK
        private Long id;
        private String name;
    }

    static class StubFindByIdJdbcTemplate extends JdbcTemplate {
        NamedEntity result;
        String lastSql;

        @Override
        public <T> T query(String sql, ResultSetExtractor<T> rse, Object... args) {
            lastSql = sql;
            @SuppressWarnings("unchecked")
            T cast = (T) result;
            return cast;
        }
    }

    static class StubPagingJdbcTemplate extends JdbcTemplate {
        Long countResult = 0L;
        String countSql;
        String pageSql;

        @Override
        public <T> T queryForObject(String sql, Class<T> requiredType, Object... args) {
            countSql = sql;
            return requiredType.cast(countResult);
        }

        @Override
        public <T> T queryForObject(String sql, Class<T> requiredType) {
            countSql = sql;
            return requiredType.cast(countResult);
        }

        @Override
        public List<Map<String, Object>> queryForList(String sql, Object... args) {
            pageSql = sql;
            return new ArrayList<Map<String, Object>>();
        }
    }
}
