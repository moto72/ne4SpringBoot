package com.tmsps.ne4SpringBoot.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.tmsps.ne4springboot.annotation.Column;
import com.tmsps.ne4springboot.annotation.PK;
import com.tmsps.ne4springboot.annotation.Table;
import com.tmsps.ne4springboot.annotation.UpdateIgnore;
import com.tmsps.ne4springboot.base.BaseMySQLService;
import com.tmsps.ne4springboot.exception.NEServiceException;
import com.tmsps.ne4springboot.orm.ClassUtil;
import com.tmsps.ne4springboot.orm.MySQLUtil;
import com.tmsps.ne4springboot.orm.model.DataModel;

class OrmRegressionTest {

    @Test
    void positionalSqlHonorsColumnNamesAndWriteFlags() {
        assertEquals(
                "insert into sample_record(`record_id`,`display_name`,`sort`,`status`) values (?, ?, ?, ?)",
                MySQLUtil.getInsSQL(SampleRecord.class));
        assertEquals(
                "update sample_record set `display_name`= ?,`status`= ? where record_id = ?",
                MySQLUtil.getUpdateSQL(SampleRecord.class));
        assertEquals("delete from sample_record where record_id = ?", MySQLUtil.getDelRealSQL(SampleRecord.class));

        SampleRecord record = new SampleRecord();
        record.id = 1L;
        record.name = "new name";
        record.createdAt = 100L;
        record.sort = 3;
        record.status = 1;

        assertEquals(
                "update sample_record set `display_name`= ?,`status`= ? where record_id = ?",
                MySQLUtil.getChangeUpdateSQL(record));
        assertEquals(List.of(1L, "new name", 3, 1), ClassUtil.getInsertableValues(record));
    }

    @Test
    void namedSqlKeepsDatabaseColumnsSeparateFromBeanProperties() {
        assertEquals(
                "insert into sample_record(record_id,display_name,sort,status) "
                        + "values(:id,:name,:sort,:status)",
                MySQLUtil.getNamedParameterInsertSQL(SampleRecord.class));
        assertEquals(
                "update sample_record set display_name=:name,status=:status where record_id=:id",
                MySQLUtil.getNamedParameterUpdateSQL(SampleRecord.class));
    }

    @Test
    void changeUpdateRejectsObjectsWithoutWritableValues() {
        SampleRecord record = new SampleRecord();
        record.id = 1L;
        record.createdAt = 100L;
        record.sort = 3;

        assertThrows(IllegalArgumentException.class, () -> MySQLUtil.getChangeUpdateSQL(record));
    }

    @SuppressWarnings("deprecation")
    @Test
    void saveNullReportsDomainErrorBeforeUsingJdbc() {
        BaseMySQLService service = new BaseMySQLService();

        assertThrows(NEServiceException.class, () -> service.save(null));
    }

    @Table("sample_record")
    static class SampleRecord extends DataModel {
        @PK
        @Column(name = "record_id")
        Long id;

        @Column(name = "display_name")
        String name;

        @Column(insertable = false, updateable = false)
        Long createdAt;

        @UpdateIgnore
        Integer sort;

        @Column
        Integer status;
    }
}
