package cn.slibs.base.validation;


import com.iofairy.except.ConditionsNotMetException;
import com.iofairy.range.Range;
import com.iofairy.si.SI;
import com.iofairy.top.G;
import com.iofairy.top.S;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

import static com.iofairy.validator.Preconditions.*;

/**
 * 参数校验器<br>
 *
 * @since 0.3.1
 */
public class ParameterValidator {
    /**
     * 不满足的条件的参数校验失败的信息
     */
    private final List<String> errorMessages = new ArrayList<>();

    private static final String MESSAGE_TEMPLATE1 = "${paramNames}这些参数的每一个值都不能为${type}，但参数${errorParamNames}为${type}！";
    private static final String MESSAGE_TEMPLATE2 = "${paramNames}这些参数至少有一个值不能为${type}，但所有参数都为${type}！";

    public static ParameterValidator init() {
        return new ParameterValidator();
    }

    public ParameterValidator notNull(Object value, String msgTemplate, Object... objs) {
        if (value == null) {
            errorMessages.add(SI.$(msgTemplate, objs));
        }
        return this;
    }

    public ParameterValidator isNull(Object value, String msgTemplate, Object... objs) {
        if (value != null) {
            errorMessages.add(SI.$(msgTemplate, objs));
        }
        return this;
    }

    public ParameterValidator notEmpty(Object value, String msgTemplate, Object... objs) {
        if (G.isEmpty(value)) {
            errorMessages.add(SI.$(msgTemplate, objs));
        }
        return this;
    }

    public ParameterValidator isEmpty(Object value, String msgTemplate, Object... objs) {
        if (!G.isEmpty(value)) {
            errorMessages.add(SI.$(msgTemplate, objs));
        }
        return this;
    }

    public ParameterValidator notBlank(CharSequence value, String msgTemplate, Object... objs) {
        if (S.isBlank(value)) {
            errorMessages.add(SI.$(msgTemplate, objs));
        }
        return this;
    }


    public ParameterValidator length(String value, int min, int max, String paramName) {
        if (value == null || value.length() < min || value.length() > max) {
            errorMessages.add(SI.$("`${paramName}`的长度必须在[${min}, ${max}]之间，当前输入值为：${value}。", paramName, min, max, value));
        }

        return this;
    }

    public <T extends Comparable> ParameterValidator range(T value, Range<T> range, String paramName) {
        if (!range.contains(value)) {
            errorMessages.add(SI.$("`${paramName}`的值必须在${range}之间，当前输入值为：${value}。", paramName, range, value));
        }
        return this;
    }


    public <T> ParameterValidator inArray(T value, T[] validValues, String paramName) {
        List<T> validList = Arrays.asList(validValues);
        return inCollection(value, validList, paramName);
    }

    public <T> ParameterValidator inCollection(T value, Collection<? extends T> validValues, String paramName) {
        checkEmpty(validValues, "合法值集合`validValues`不能为空！");

        if (!validValues.contains(value)) {
            errorMessages.add(SI.$("`${paramName}`只允许以下值：${validValues}，当前输入值为：${value}。", paramName, validValues.toString(), value));
        }

        return this;
    }

    public ParameterValidator isTrue(boolean condition, String msgTemplate, Object... objs) {
        if (!condition) {
            errorMessages.add(SI.$(msgTemplate, objs));
        }
        return this;
    }

    public ParameterValidator isFalse(boolean condition, String msgTemplate, Object... objs) {
        if (condition) {
            errorMessages.add(SI.$(msgTemplate, objs));
        }
        return this;
    }

    /*###################################################################################
     ************************************************************************************
     ------------------------------------------------------------------------------------
     *******************            用于批量校验【多个】参数值            *******************
     ------------------------------------------------------------------------------------
     ************************************************************************************
     ###################################################################################*/

    public ParameterValidator eachNotNull(Object[] values, String[] paramNames) {
        precheck(values, paramNames);

        List<String> errorParamNames = new ArrayList<>();
        if (G.hasNull(values)) {
            for (int i = 0; i < values.length; i++) {
                if (values[i] == null) {
                    errorParamNames.add(paramNames[i]);
                }
            }
            errorMessages.add(SI.$(MESSAGE_TEMPLATE1, Arrays.asList(paramNames), "null", errorParamNames, "null"));
        }

        return this;
    }

    public ParameterValidator eachNotNull(List<?> values, String[] paramNames) {
        precheck(values, paramNames);

        List<String> errorParamNames = new ArrayList<>();
        if (G.hasNull(values)) {
            for (int i = 0; i < values.size(); i++) {
                if (values.get(i) == null) {
                    errorParamNames.add(paramNames[i]);
                }
            }
            errorMessages.add(SI.$(MESSAGE_TEMPLATE1, Arrays.asList(paramNames), "null", errorParamNames, "null"));
        }

        return this;
    }

    public ParameterValidator hasNotNull(Object[] values, String[] paramNames) {
        precheck(values, paramNames);

        if (G.allNull(values)) {
            errorMessages.add(SI.$(MESSAGE_TEMPLATE2, Arrays.asList(paramNames), "null", "null"));
        }

        return this;
    }

    public ParameterValidator hasNotNull(Collection<?> values, String[] paramNames) {
        precheck(values, paramNames);

        if (G.allNull(values)) {
            errorMessages.add(SI.$(MESSAGE_TEMPLATE2, Arrays.asList(paramNames), "null", "null"));
        }

        return this;
    }

    public ParameterValidator eachNotEmpty(CharSequence[] values, String[] paramNames) {
        precheck(values, paramNames);

        List<String> errorParamNames = new ArrayList<>();
        if (S.hasEmpty(values)) {
            for (int i = 0; i < values.length; i++) {
                if (S.isEmpty(values[i])) {
                    errorParamNames.add(paramNames[i]);
                }
            }
            errorMessages.add(SI.$(MESSAGE_TEMPLATE1, Arrays.asList(paramNames), "空字符串", errorParamNames, "空字符串"));
        }

        return this;
    }

    public ParameterValidator eachNotEmpty(List<? extends CharSequence> values, String[] paramNames) {
        precheck(values, paramNames);

        List<String> errorParamNames = new ArrayList<>();
        if (S.hasEmpty(values)) {
            for (int i = 0; i < values.size(); i++) {
                if (S.isEmpty(values.get(i))) {
                    errorParamNames.add(paramNames[i]);
                }
            }
            errorMessages.add(SI.$(MESSAGE_TEMPLATE1, Arrays.asList(paramNames), "空字符串", errorParamNames, "空字符串"));
        }

        return this;
    }

    public ParameterValidator hasNotEmpty(CharSequence[] values, String[] paramNames) {
        precheck(values, paramNames);

        if (S.allEmpty(values)) {
            errorMessages.add(SI.$(MESSAGE_TEMPLATE2, Arrays.asList(paramNames), "空字符串", "空字符串"));
        }

        return this;
    }

    public ParameterValidator hasNotEmpty(Collection<? extends CharSequence> values, String[] paramNames) {
        precheck(values, paramNames);

        if (S.allEmpty(values)) {
            errorMessages.add(SI.$(MESSAGE_TEMPLATE2, Arrays.asList(paramNames), "空字符串", "空字符串"));
        }

        return this;
    }

    public ParameterValidator eachNotBlank(CharSequence[] values, String[] paramNames) {
        precheck(values, paramNames);

        List<String> errorParamNames = new ArrayList<>();
        if (S.hasBlank(values)) {
            for (int i = 0; i < values.length; i++) {
                if (S.isBlank(values[i])) {
                    errorParamNames.add(paramNames[i]);
                }
            }
            errorMessages.add(SI.$(MESSAGE_TEMPLATE1, Arrays.asList(paramNames), "空白字符串", errorParamNames, "空白字符串"));
        }

        return this;
    }

    public ParameterValidator eachNotBlank(List<? extends CharSequence> values, String[] paramNames) {
        precheck(values, paramNames);

        List<String> errorParamNames = new ArrayList<>();
        if (S.hasBlank(values)) {
            for (int i = 0; i < values.size(); i++) {
                if (S.isBlank(values.get(i))) {
                    errorParamNames.add(paramNames[i]);
                }
            }
            errorMessages.add(SI.$(MESSAGE_TEMPLATE1, Arrays.asList(paramNames), "空白字符串", errorParamNames, "空白字符串"));
        }

        return this;
    }

    public ParameterValidator hasNotBlank(CharSequence[] values, String[] paramNames) {
        precheck(values, paramNames);

        if (S.allBlank(values)) {
            errorMessages.add(SI.$(MESSAGE_TEMPLATE2, Arrays.asList(paramNames), "空白字符串", "空白字符串"));
        }

        return this;
    }

    public ParameterValidator hasNotBlank(Collection<? extends CharSequence> values, String[] paramNames) {
        precheck(values, paramNames);

        if (S.allBlank(values)) {
            errorMessages.add(SI.$(MESSAGE_TEMPLATE2, Arrays.asList(paramNames), "空白字符串", "空白字符串"));
        }

        return this;
    }


    /*###################################################################################
     ************************************************************************************
     ------------------------------------------------------------------------------------
     ****************        用于【单个】参数值，参数类型是【数组或集合】       ****************
     ------------------------------------------------------------------------------------
     ************************************************************************************
     ###################################################################################*/
    public ParameterValidator eachNotNull(Object[] values, String msgTemplate, Object... objs) {
        if (G.hasNull(values)) {
            errorMessages.add(SI.$(msgTemplate, objs));
        }

        return this;
    }

    public ParameterValidator eachNotNull(List<?> values, String msgTemplate, Object... objs) {
        if (G.hasNull(values)) {
            errorMessages.add(SI.$(msgTemplate, objs));
        }
        return this;
    }

    public ParameterValidator hasNotNull(Object[] values, String msgTemplate, Object... objs) {
        if (G.allNull(values)) {
            errorMessages.add(SI.$(msgTemplate, objs));
        }
        return this;
    }

    public ParameterValidator hasNotNull(Collection<?> values, String msgTemplate, Object... objs) {
        if (G.allNull(values)) {
            errorMessages.add(SI.$(msgTemplate, objs));
        }
        return this;
    }

    public ParameterValidator eachNotEmpty(CharSequence[] values, String msgTemplate, Object... objs) {
        if (S.hasEmpty(values)) {
            errorMessages.add(SI.$(msgTemplate, objs));
        }
        return this;
    }

    public ParameterValidator eachNotEmpty(List<? extends CharSequence> values, String msgTemplate, Object... objs) {
        if (S.hasEmpty(values)) {
            errorMessages.add(SI.$(msgTemplate, objs));
        }
        return this;
    }

    public ParameterValidator hasNotEmpty(CharSequence[] values, String msgTemplate, Object... objs) {
        if (S.allEmpty(values)) {
            errorMessages.add(SI.$(msgTemplate, objs));
        }
        return this;
    }

    public ParameterValidator hasNotEmpty(Collection<? extends CharSequence> values, String msgTemplate, Object... objs) {
        if (S.allEmpty(values)) {
            errorMessages.add(SI.$(msgTemplate, objs));
        }
        return this;
    }

    public ParameterValidator eachNotBlank(CharSequence[] values, String msgTemplate, Object... objs) {
        if (S.hasBlank(values)) {
            errorMessages.add(SI.$(msgTemplate, objs));
        }
        return this;
    }

    public ParameterValidator eachNotBlank(List<? extends CharSequence> values, String msgTemplate, Object... objs) {
        if (S.hasBlank(values)) {
            errorMessages.add(SI.$(msgTemplate, objs));
        }
        return this;
    }

    public ParameterValidator hasNotBlank(CharSequence[] values, String msgTemplate, Object... objs) {
        if (S.allBlank(values)) {
            errorMessages.add(SI.$(msgTemplate, objs));
        }
        return this;
    }

    public ParameterValidator hasNotBlank(Collection<? extends CharSequence> values, String msgTemplate, Object... objs) {
        if (S.allBlank(values)) {
            errorMessages.add(SI.$(msgTemplate, objs));
        }
        return this;
    }


    /**
     * 最终校验函数。前面校验不通过则抛出异常
     */
    public void validate() {
        validate(null);
    }

    /**
     * 最终校验函数。前面校验不通过则抛出异常
     *
     * @param separator 错误信息分隔符
     */
    public void validate(String separator) {
        if (!errorMessages.isEmpty()) {
            throw new ConditionsNotMetException("参数校验失败：${?}", String.join(separator == null ? "; " : separator, errorMessages));
        }
    }


    private static void precheck(Object[] values, String[] paramNames) {
        checkEmpty(values, "校验的值不能为空数组！");
        checkEmpty(paramNames, "校验的参数名不能为空数组！");
        checkArgument(values.length != paramNames.length, "值数组的长度与参数名数组长度必须一致！");
    }

    private static void precheck(Collection<?> values, String[] paramNames) {
        checkEmpty(values, "校验的值不能为空数组！");
        checkEmpty(paramNames, "校验的参数名不能为空数组！");
        checkArgument(values.size() != paramNames.length, "值数组的长度与参数名数组长度必须一致！");
    }

}