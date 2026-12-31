package com.tmsps.ne4SpringBoot.it;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

import com.tmsps.ne4springboot.annotation.Column;
import com.tmsps.ne4springboot.annotation.NeStatus;
import com.tmsps.ne4springboot.annotation.NeVersion;
import com.tmsps.ne4springboot.annotation.PK;
import com.tmsps.ne4springboot.annotation.Table;
import com.tmsps.ne4springboot.base.BaseMySQLService;
import com.tmsps.ne4springboot.orm.MySQLUtil;
import com.tmsps.ne4springboot.orm.OrmMappingSupport;
import com.tmsps.ne4springboot.orm.model.DataModel;
import com.tmsps.ne4springboot.orm.page.Page;
import com.tmsps.ne4springboot.orm.param.NeParamList;

/**
 * WP-3.10 MySQL 8 Testcontainers 集成测试：将附录 P1~P7 与阶段 2 验收项（CRUD、@Column 读写、
 * 继承字段、类型转换、批量、分页、事务回滚）固化为真实数据库回归用例。
 * <p>
 * 所有连接信息由 Testcontainers 动态分配，不提交任何固定地址或凭据；本地无 Docker 环境时
 * 通过 {@code disabledWithoutDocker = true} 自动跳过，可使用 {@code -DskipITs} 显式跳过。
 */
@Testcontainers(disabledWithoutDocker = true)
class MySql8IntegrationIT {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0")
            .withDatabaseName("ne4it")
            .withUsername("ne4")
            .withPassword("ne4");

    private static JdbcTemplate jdbcTemplate;
    private static NamedParameterJdbcTemplate namedTemplate;
    private static BaseMySQLService service;
    private static TransactionTemplate transactionTemplate;

    @BeforeAll
    static void initDatabase() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource();
        dataSource.setDriverClassName("com.mysql.cj.jdbc.Driver");
        dataSource.setUrl(MYSQL.getJdbcUrl());
        dataSource.setUsername(MYSQL.getUsername());
        dataSource.setPassword(MYSQL.getPassword());
        jdbcTemplate = new JdbcTemplate(dataSource);
        namedTemplate = new NamedParameterJdbcTemplate(jdbcTemplate);
        service = new BaseMySQLService(jdbcTemplate, namedTemplate);
        transactionTemplate = new TransactionTemplate(new DataSourceTransactionManager(dataSource));

        jdbcTemplate.execute("DROP TABLE IF EXISTS it_item");
        jdbcTemplate.execute("CREATE TABLE it_item ("
                + "item_id BIGINT PRIMARY KEY, "
                + "display_name VARCHAR(64), "
                + "read_only VARCHAR(64) DEFAULT 'db-default', "
                + "status INT, "
                + "version BIGINT)");
        jdbcTemplate.execute("DROP TABLE IF EXISTS it_child");
        jdbcTemplate.execute("CREATE TABLE it_child ("
                + "id BIGINT PRIMARY KEY, "
                + "created BIGINT, "
                + "name VARCHAR(64))");
        jdbcTemplate.execute("DROP TABLE IF EXISTS it_nopk");
        jdbcTemplate.execute("CREATE TABLE it_nopk ("
                + "id BIGINT PRIMARY KEY, "
                + "name VARCHAR(64))");
        jdbcTemplate.execute("DROP TABLE IF EXISTS it_typed");
        jdbcTemplate.execute("CREATE TABLE it_typed ("
                + "id BIGINT PRIMARY KEY, "
                + "count_value INT, "
                + "flag TINYINT(1))");
    }

    @BeforeEach
    void cleanTables() {
        jdbcTemplate.execute("DELETE FROM it_item");
        jdbcTemplate.execute("DELETE FROM it_child");
        jdbcTemplate.execute("DELETE FROM it_nopk");
        jdbcTemplate.execute("DELETE FROM it_typed");
        OrmMappingSupport.configure(new MockEnvironment());
    }

    @AfterEach
    void resetSwitches() {
        OrmMappingSupport.configure(new MockEnvironment());
    }

    @Test
    void p1AndP3InheritanceAndStaticFieldsWorkAgainstMysql8() {
        assertFalse(MySQLUtil.getInsSQL(ItChild.class).contains("serialVersionUID"));
        assertEquals("insert into it_child(`id`,`created`,`name`) values (?, ?, ?)",
                MySQLUtil.getInsSQL(ItChild.class));

        ItChild child = new ItChild();
        child.setValtoField("id", 11L);
        child.setValtoField("created", 1000L);
        child.setValtoField("name", "child-a");
        assertEquals(1, service.save(child));
        ItChild loaded = service.findById(11L, ItChild.class);
        assertNotNull(loaded);
        assertEquals("child-a", loaded.getFieldValByName("name"));
        assertEquals(1000L, loaded.getFieldValByName("created"));
    }

    @Test
    void p2IdWithoutPkAnnotationIsInferred() {
        ItNoPk row = new ItNoPk();
        row.setValtoField("id", 21L);
        row.setValtoField("name", "no-pk");
        assertEquals(1, service.save(row));
        assertEquals("no-pk", service.findById(21L, ItNoPk.class).getFieldValByName("name"));
    }

    @Test
    void p4P6ColumnNameReadWriteAndInsertableFalse() {
        ItItem item = new ItItem();
        item.setValtoField("id", 31L);
        item.setValtoField("name", "display");
        item.setValtoField("status", 1);
        item.setValtoField("version", 1L);
        item.setValtoField("readOnly", "should-not-insert");
        assertEquals(1, service.save(item));

        // @Column(insertable=false) 不参与 INSERT，数据库默认值回填
        ItItem loaded = service.findById(31L, ItItem.class);
        assertNotNull(loaded);
        assertEquals("display", loaded.getFieldValByName("name"));
        assertEquals("db-default", loaded.getFieldValByName("readOnly"));

        // P6 saveTemplate 使用列名且遵守 insertable=false
        ItItem template = new ItItem();
        template.setValtoField("id", 32L);
        template.setValtoField("name", "template-name");
        template.setValtoField("readOnly", "ignored");
        assertEquals(1, service.saveTemplate(template));
        assertEquals("template-name", service.findById(32L, ItItem.class).getFieldValByName("name"));

        // 更新与全量查询
        loaded.setValtoField("name", "updated");
        assertEquals(1, service.updateTemplate(loaded));
        assertEquals("updated", service.findById(31L, ItItem.class).getFieldValByName("name"));
    }

    @Test
    void p5TypeConversionReadsMysqlValues() {
        ItTyped typed = new ItTyped();
        typed.setValtoField("id", 41L);
        typed.setValtoField("count", 5L);
        typed.setValtoField("flag", Boolean.TRUE);
        assertEquals(1, service.save(typed));

        ItTyped loaded = service.findById(41L, ItTyped.class);
        assertNotNull(loaded);
        assertEquals(5L, loaded.getFieldValByName("count"));
        assertEquals(Boolean.TRUE, loaded.getFieldValByName("flag"));
    }

    @Test
    void p7NeParamListUppercaseSqlWorksAgainstMysql8() {
        ItItem item = new ItItem();
        item.setValtoField("id", 51L);
        item.setValtoField("name", "upper-sql");
        item.setValtoField("status", 1);
        item.setValtoField("version", 1L);
        service.save(item);

        @SuppressWarnings("deprecation")
        NeParamList params = NeParamList.makeParams().add((Object) null).add("upper-sql");
        @SuppressWarnings("deprecation")
        List<ItItem> list = service.findList(ItItem.class,
                "SELECT item_id, display_name FROM it_item WHERE status = ? AND display_name = ?", params);
        assertEquals(1, list.size());
        assertEquals("upper-sql", list.get(0).getFieldValByName("name"));

        @SuppressWarnings("deprecation")
        NeParamList countParams = NeParamList.makeParams().add((Object) null).add("upper-sql");
        @SuppressWarnings("deprecation")
        long count = service.queryForObject("SELECT COUNT(*) FROM it_item WHERE status = ? AND display_name = ?",
                countParams, Long.class);
        assertEquals(1L, count);
    }

    @Test
    void crudBatchDeleteByIdsAndPagingWorkAgainstMysql8() {
        List<ItItem> items = new ArrayList<ItItem>();
        for (int i = 0; i < 5; i++) {
            ItItem item = new ItItem();
            item.setValtoField("id", 100L + i);
            item.setValtoField("name", "n" + i);
            item.setValtoField("status", 1);
            item.setValtoField("version", 1L);
            items.add(item);
        }
        service.saves(items);
        assertEquals(5, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM it_item", Long.class));

        items.get(0).setValtoField("name", "n0-updated");
        items.get(1).setValtoField("name", "n1-updated");
        int[] updated = service.batchUpdate(items.subList(0, 2));
        assertEquals(1, updated[0]);
        assertEquals("n0-updated", service.findById(100L, ItItem.class).getFieldValByName("name"));

        // 分页（含总数与 keyset seek）
        Page page = service.paginate(1, 2, "select item_id, display_name", "from it_item order by item_id");
        assertEquals(5L, page.getTotal());
        assertEquals(3, page.getTotalPage());
        assertEquals(2, page.getList().size());

        Page seekPage = service.seek(ItItem.class, "select item_id, display_name", "from it_item",
                List.of("item_id asc"), List.of(101L), 2, new Object[0]);
        assertTrue(seekPage.isHaveNext());
        assertEquals(2, seekPage.getList().size());
        assertEquals(102L, ((Number) seekPage.getList().get(0).get("item_id")).longValue());

        // deleteByIds 物理删除
        int deleted = service.deleteByIds(List.of(100L, 101L, 102L), ItItem.class);
        assertEquals(3, deleted);
        assertNull(service.findById(100L, ItItem.class));
        assertEquals(2, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM it_item", Long.class));
    }

    @Test
    void logicalDeleteAndOptimisticLockWorkAgainstMysql8() {
        OrmMappingSupport.setLogicalDeleteEnabled(true);
        ItItem item = new ItItem();
        item.setValtoField("id", 71L);
        item.setValtoField("name", "logical");
        item.setValtoField("status", 0);
        item.setValtoField("version", 1L);
        service.save(item);
        service.deleteById(71L, ItItem.class);
        assertNull(service.findById(71L, ItItem.class));
        assertEquals(-100, jdbcTemplate.queryForObject(
                "SELECT status FROM it_item WHERE item_id = 71", Integer.class));

        OrmMappingSupport.setLogicalDeleteEnabled(false);
        OrmMappingSupport.setOptimisticLockEnabled(true);
        ItItem updated = new ItItem();
        updated.setValtoField("id", 72L);
        updated.setValtoField("name", "opt");
        updated.setValtoField("status", 0);
        updated.setValtoField("version", 1L);
        service.save(updated);
        ItItem stale = service.findById(72L, ItItem.class);
        stale.setValtoField("name", "opt-1");
        assertEquals(1, service.update(stale));
        assertEquals(2L, stale.getFieldValByName("version"));
    }

    @Test
    void transactionRollsBackOnFailure() {
        Long before = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM it_item", Long.class);
        assertThrows(IllegalStateException.class, () -> transactionTemplate.executeWithoutResult(status -> {
            ItItem item = new ItItem();
            item.setValtoField("id", 81L);
            item.setValtoField("name", "rollback");
            item.setValtoField("status", 1);
            item.setValtoField("version", 1L);
            service.save(item);
            throw new IllegalStateException("force rollback");
        }));
        Long after = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM it_item", Long.class);
        assertEquals(before, after);
    }

    @Test
    void connectionMetadataMatchesMysql8() throws Exception {
        try (Connection connection = jdbcTemplate.getDataSource().getConnection()) {
            String product = connection.getMetaData().getDatabaseProductName();
            assertTrue(product.toLowerCase().contains("mysql"), product);
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("select version() as v");
        assertEquals(1, rows.size());
        assertFalse(rows.get(0).toString().isBlank());
    }

    @Table("it_child")
    public static class ItChild extends ItBaseEntity {
        private String name;
    }

    public static class ItBaseEntity extends DataModel {
        @PK
        protected Long id;
        protected Long created;
    }

    @Table("it_nopk")
    public static class ItNoPk extends DataModel {
        private Long id;
        private String name;
    }

    @Table("it_item")
    public static class ItItem extends DataModel {
        @PK
        @Column(name = "item_id")
        private Long id;
        @Column(name = "display_name")
        private String name;
        @Column(name = "read_only", insertable = false)
        private String readOnly;
        @NeStatus
        private Integer status;
        @NeVersion
        private Long version;
    }

    @Table("it_typed")
    public static class ItTyped extends DataModel {
        @PK
        private Long id;
        @Column(name = "count_value")
        private Long count;
        private Boolean flag;
    }
}
