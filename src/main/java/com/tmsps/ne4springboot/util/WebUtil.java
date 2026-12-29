package com.tmsps.ne4springboot.util;

import jakarta.servlet.ServletContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.context.ContextLoader;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Servlet 请求上下文工具。
 */
public final class WebUtil {

    private WebUtil() {
    }

    public static HttpServletRequest getRequest() {
        return getRequestAttributes().getRequest();
    }

    public static HttpServletResponse getResponse() {
        HttpServletResponse response = getRequestAttributes().getResponse();
        if (response == null) {
            throw new IllegalStateException("当前请求上下文中不存在 HttpServletResponse");
        }
        return response;
    }

    /**
     * @deprecated 使用 {@link #getResponse()}。
     */
    @Deprecated(since = "4.1.1.0", forRemoval = false)
    public static HttpServletResponse getReponse() {
        return getResponse();
    }

    public static HttpSession getSession() {
        return getRequest().getSession();
    }

    /**
     * 获取当前请求已存在的会话；不存在时返回 {@code null}，不会创建新会话（内部使用
     * {@code request.getSession(false)}）。
     *
     * @return 已存在的会话，或 null
     */
    public static HttpSession getExistingSession() {
        return getRequest().getSession(false);
    }

    public static ServletContext getServletContext() {
        WebApplicationContext context = ContextLoader.getCurrentWebApplicationContext();
        if (context != null) {
            return context.getServletContext();
        }
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest().getServletContext();
        }
        return null;
    }

    private static ServletRequestAttributes getRequestAttributes() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            return attributes;
        }
        throw new IllegalStateException("当前线程没有 Servlet 请求上下文；异步任务必须显式传递所需上下文");
    }
}
