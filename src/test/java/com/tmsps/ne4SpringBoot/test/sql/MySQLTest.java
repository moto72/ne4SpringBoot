package com.tmsps.ne4SpringBoot.test.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.tmsps.ne4SpringBoot.test.model.app_user;
import com.tmsps.ne4springboot.orm.MySQLUtil;

/**
 *	@ClassName: MySQLTest
 *	@Description: 
 *	@author: zhangwei(Mr.z).396033084@qq.com
 *	@date： 2023/05/20
 *	@Copyright: 行歌信息	
 */
public class MySQLTest {
	@Test
	public void sql() {
		assertEquals(
				"insert into app_user(`user_id`,`user_name`,`registration_time`,`sort`,`created`,`status`) values (?, ?, ?, ?, ?, ?)",
				MySQLUtil.getInsSQL(app_user.class));
		assertEquals("update app_user set `user_name`= ?,`registration_time`= ?,`status`= ? where user_id = ?",
				MySQLUtil.getUpdateSQL(app_user.class));
		assertEquals("delete from app_user where user_id = ?", MySQLUtil.getDelRealSQL(app_user.class));
		assertEquals(
				"insert into app_user(user_id,user_name,registration_time,sort,created,status) values(:user_id,:user_name,:registration_time,:sort,:created,:status)",
				MySQLUtil.getNamedParameterInsertSQL(app_user.class));
		assertEquals(
				"update app_user set user_name=:user_name,registration_time=:registration_time,status=:status where user_id=:user_id",
				MySQLUtil.getNamedParameterUpdateSQL(app_user.class));
		assertEquals("select t.user_id,t.user_name,t.registration_time,t.sort,t.created,t.status",
				MySQLUtil.generateSelectSQLPrefix(app_user.class, "t"));
	}

}
