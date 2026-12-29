package com.tmsps.ne4SpringBoot.test.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.tmsps.ne4springboot.annotation.UpdateIgnore;
import com.tmsps.ne4springboot.orm.ClassUtil;

/**
 *	@ClassName: ModelTest
 *	@Description: 
 *	@author: zhangwei(Mr.z).396033084@qq.com
 *	@date： 2023/05/19
 *	@Copyright: 行歌信息	
 */
public class ModelTest {
	app_user user = new app_user()
			.setUser_id(1234567890L)
			.setUser_name("管理员")
			.setRegistration_time(LocalDateTime.of(2026, 1, 2, 3, 4, 5))
			.setSort(0)
			.setCreated(System.currentTimeMillis())
			.setStatus(1);

	@Test
	public void classTest() {
		assertEquals("app_user", ClassUtil.getTableName(app_user.class));
	}

	@Test
	public void jsonTest() {
		JSONObject json = JSON.parseObject(user.toJsonString());
		assertEquals("1234567890", json.getString("user_id"));
		assertEquals("管理员", json.getString("user_name"));
		assertEquals(1, json.getIntValue("status"));
		assertFalse(json.containsKey("PK"));
		assertFalse(json.containsKey("tableName"));
	}

	@Test
	public void fieldNameTest() {
		assertEquals(List.of("user_id", "user_name", "registration_time", "sort", "created", "status"),
				ClassUtil.getPropertyName(app_user.class));
	}

	@Test
	public void getValues() {
		List<Object> values = ClassUtil.getValuesPar(user);
		assertEquals(6, values.size());
		assertEquals(1234567890L, values.get(0));
		assertEquals("管理员", values.get(1));
		assertEquals(LocalDateTime.of(2026, 1, 2, 3, 4, 5), values.get(2));
		assertEquals(0, values.get(3));
		assertEquals(user.getCreated(), values.get(4));
		assertEquals(1, values.get(5));
	}

	@Test
	public void toJSON() {
		app_user first = new app_user().setUser_id(2333L);
		app_user second = new app_user().setUser_id(1234567890L)
				.setUser_name("管理员")
				.setRegistration_time(LocalDateTime.now())
				.setSort(0)
				.setCreated(System.currentTimeMillis())
				.setStatus(1);
		List<app_user> list = new ArrayList<>();
		list.add(first);
		list.add(second);

		assertEquals("2333", JSON.parseObject(first.toJsonString()).getString("user_id"));
		assertEquals("1234567890", JSON.parseObject(second.toJsonString()).getString("user_id"));
		JSONArray array = JSON.parseArray(JSON.toJSONString(list));
		assertEquals(2, array.size());
		assertEquals("2333", array.getJSONObject(0).getString("user_id"));
		assertTrue(array.getJSONObject(1).containsKey("user_name"));

		JSONObject allJson = JSON.parseObject(second.toAllStringJson());
		assertEquals("1", allJson.getString("status"));
		assertEquals("0", allJson.getString("sort"));
	}

	@Test
	public void mapJson() {
		Map<String, Object> data = new HashMap<>();
		data.put("id", 1638790012801781761L);
		assertEquals("{\"id\":1638790012801781761}", JSON.toJSONString(data));
	}

	@Test
	public void collection() {
		List<String> columns = Arrays.asList("tableName", "PK");
		assertEquals(2, columns.size());
		assertEquals("tableName", columns.get(0));
		assertEquals("PK", columns.get(1));
	}

	@Test
	public void getTargetA() {
		assertEquals(List.of("sort", "created"),
				ClassUtil.getTargetAnnotationPropertyName(app_user.class, UpdateIgnore.class));
	}
}
