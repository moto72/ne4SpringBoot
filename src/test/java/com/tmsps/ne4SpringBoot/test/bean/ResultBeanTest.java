package com.tmsps.ne4SpringBoot.test.bean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.tmsps.ne4springboot.bean.ResultBean;
import com.tmsps.ne4springboot.bean.SwapBean;
import com.tmsps.ne4springboot.util.JsonUtil;

/**
 *	@ClassName: ResultBeanTest
 *	@Description: 
 *	@author: zhangwei(Mr.z).396033084@qq.com
 *	@date： 2023/05/20
 *	@Copyright: 行歌信息	
 */
public class ResultBeanTest {
	@Test
	public void resultBean() {
		SwapBean swap = new SwapBean().setCode("x200").setMsg("操作完成");
		JSONObject swapJson = JSON.parseObject(JsonUtil.toJsonString(swap));
		assertEquals("x200", swapJson.getString("code"));
		assertEquals("操作完成", swapJson.getString("msg"));
		assertEquals(swap.toJsonString(), JsonUtil.toJsonString(swap));
		assertTrue(swap.toString().contains("x200"));
		JSONObject swapAll = JSON.parseObject(JsonUtil.toAllStringJson(swap));
		assertEquals("x200", swapAll.getString("code"));
		assertEquals("操作完成", swapAll.getString("msg"));

		ResultBean result = new ResultBean().setResult(true).setMsg("OK");
		JSONObject resultJson = JSON.parseObject(JsonUtil.toJsonString(result));
		assertTrue(resultJson.getBooleanValue("result"));
		assertEquals("OK", resultJson.getString("msg"));
		JSONObject resultAll = JSON.parseObject(JsonUtil.toAllStringJson(result));
		assertEquals("true", resultAll.getString("result"));
		assertTrue(result.getResult());
		assertEquals("OK", result.getMsg());
	}
}
