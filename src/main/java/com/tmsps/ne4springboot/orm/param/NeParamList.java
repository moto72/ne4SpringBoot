package com.tmsps.ne4springboot.orm.param;

import java.util.ArrayList;
import java.util.List;

import cn.hutool.core.util.StrUtil;

/**
 * 有序维护动态 SQL 条件及其绑定参数。
 *
 * @deprecated 动态条件请迁移至 {@link ParameterBean#whereIf(boolean, String, Object...)} 与
 *             {@link ParameterBean#andIf(boolean, String, Object...)} 显式拼接；本类仅保留用于兼容旧代码。
 */
@Deprecated(forRemoval = false, since = "4.2.0.1")
public class NeParamList {

    private final List<NeParam> paramList = new ArrayList<>();
    private final List<Object> paramValueList = new ArrayList<>();

    public NeParamList add(Object value) {
        NeParam param = new NeParam().setValue(value);
        paramList.add(param);
        if (param.isNotNull()) {
            paramValueList.add(value);
        }
        return this;
    }

    /**
     * 按顺序添加多个参数，每个值对应一个独立的条件状态。
     */
    public NeParamList add(Object[] values) {
        if (values != null) {
            for (Object value : values) {
                add(value);
            }
        }
        return this;
    }

    public NeParamList addLikeL(String paramValue) {
        if (StrUtil.isNotEmpty(paramValue)) {
            paramValue = "%" + paramValue;
        }
        return add(paramValue);
    }

    public NeParamList addLikeR(String paramValue) {
        if (StrUtil.isNotEmpty(paramValue)) {
            paramValue = paramValue + "%";
        }
        return add(paramValue);
    }

    public NeParamList addLike(String paramValue) {
        if (StrUtil.isNotEmpty(paramValue)) {
            paramValue = "%" + paramValue + "%";
        }
        return add(paramValue);
    }

    public Object[] getParamValues() {
        return paramValueList.toArray();
    }

    public List<NeParam> getParamList() {
        return paramList;
    }

    public static NeParamList makeParams() {
        return new NeParamList();
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder("[ ");
        for (Object value : paramValueList) {
            sb.append(value).append(StrUtil.SPACE);
        }
        return sb.append(']').toString();
    }
}
