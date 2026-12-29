package com.tmsps.ne4SpringBoot.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.tmsps.ne4springboot.util.ChkUtil;
import com.tmsps.ne4springboot.util.DistUtil;
import com.tmsps.ne4springboot.util.MD5Util;
import com.tmsps.ne4springboot.util.WebUtil;

import jakarta.servlet.http.HttpSession;

/**
 * WP-5 工具类与 API 细节回归测试（Q7/Q8 及相关新增方法）。
 */
class ToolUtilTest {

    @Test
    void chkUtilIntegerNullAndRangeSafeParsing() {
        assertTrue(ChkUtil.isNull(Integer.valueOf(0)));
        assertEquals(Integer.valueOf(0), ChkUtil.getInteger("99999999999"));
        assertEquals(Integer.valueOf(7), ChkUtil.getInteger("abc", 7));
        assertEquals(Integer.valueOf(-1), ChkUtil.getInteger("99999999999", -1));
        assertEquals(Integer.valueOf(42), ChkUtil.getInteger("42"));
        assertEquals(Integer.valueOf(-12), ChkUtil.getInteger("-12"));
    }

    @Test
    void chkUtilInHandlesNullSafely() {
        assertFalse(ChkUtil.in((String) null, "a", "b"));
        assertTrue(ChkUtil.in(null, new String[] { null, "a" }));
        assertFalse(ChkUtil.in((String) null, (String[]) null));
        assertTrue(ChkUtil.in("b", "a", "b"));
    }

    @Test
    void isMobileAcceptsAllOneThreeToNinePrefixes() {
        assertTrue(ChkUtil.isMobile("16612345678"));
        assertTrue(ChkUtil.isMobile("19912345678"));
        assertTrue(ChkUtil.isMobile("13812345678"));
        assertFalse(ChkUtil.isMobile("12612345678"));
        assertFalse(ChkUtil.isMobile("1661234567"));
        assertFalse(ChkUtil.isMobile(null));
    }

    @Test
    void mobilePrefixesAreConfigurable() {
        try {
            ChkUtil.setMobilePrefixes("166");
            assertTrue(ChkUtil.isMobile("16612345678"));
            assertFalse(ChkUtil.isMobile("19912345678"));
        } finally {
            ChkUtil.setMobilePrefixes();
        }
        assertTrue(ChkUtil.isMobile("19912345678"));
    }

    @Test
    void webUtilCanGetExistingSessionWithoutCreatingOne() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request, response));
        try {
            assertNull(WebUtil.getExistingSession());
            assertNull(request.getSession(false));
            HttpSession created = WebUtil.getSession();
            assertNotNull(created);
            assertSame(created, WebUtil.getExistingSession());
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }

    @Test
    void distanceUtilitiesReturnMetersAndHaversineMatchesKnownDistance() {
        double expectedOneDegree = 6371229 * Math.PI / 180;
        assertEquals(expectedOneDegree, DistUtil.getDistance(0, 0, 0, 1), 0.01);
        assertEquals(expectedOneDegree, DistUtil.haversine(0, 0, 0, 1), 0.01);

        double shanghaiBeijing = DistUtil.haversine(121.4737, 31.2304, 116.3974, 39.9042);
        assertTrue(shanghaiBeijing > 1_000_000 && shanghaiBeijing < 1_150_000,
                "返回值单位应为米: " + shanghaiBeijing);
        assertEquals(0.0, DistUtil.haversine(121.4737, 31.2304, 121.4737, 31.2304), 1e-6);
        assertEquals(shanghaiBeijing, DistUtil.haversine(116.3974, 39.9042, 121.4737, 31.2304), 1e-6);
    }

    @Test
    void md5UtilIsDeprecated() {
        assertTrue(MD5Util.class.isAnnotationPresent(Deprecated.class));
    }
}
