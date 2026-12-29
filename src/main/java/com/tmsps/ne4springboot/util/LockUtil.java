package com.tmsps.ne4springboot.util;

/**
 * 事务工具类
 */
public class LockUtil {


    /**
     * 判断多个事务执行,如果不对,抛异常
     *
     * @deprecated 该方法抛出无业务语义的 {@link RuntimeException}；写操作请改用
     *             {@code IBaseService.updateOrThrow(DataModel)} 或校验受影响行数后抛出
     *             {@code NEServiceException}。
     */
    @Deprecated(forRemoval = false, since = "4.2.0.1")
    public static boolean asserts(boolean... vals) {
        for (boolean val : vals) {
            if (val == false) {
                throw new RuntimeException("更新失败");
            }
        }
        return true;
    }
}
