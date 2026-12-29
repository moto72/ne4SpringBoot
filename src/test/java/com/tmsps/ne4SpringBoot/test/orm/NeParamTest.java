package com.tmsps.ne4SpringBoot.test.orm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.tmsps.ne4springboot.orm.param.NeParam;

/**
 *	@ClassName: NeParamTest
 *	@Description: 
 *	@author: zhangwei(Mr.z).396033084@qq.com
 *	@date： 2023/05/20
 *	@Copyright: 行歌信息	
 */
public class NeParamTest {

	@Test
	public void neParam() {
		NeParam param = new NeParam().setValue("这里是赋值");
		assertEquals("这里是赋值", param.getValue());
		assertFalse(param.isNull());
		assertTrue(param.isNotNull());

		NeParam empty = new NeParam().setValue(null);
		assertNull(empty.getValue());
		assertTrue(empty.isNull());
		assertFalse(empty.isNotNull());
	}
}
