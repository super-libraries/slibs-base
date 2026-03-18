package cn.slibs.test.validation;

import cn.slibs.base.validation.ParameterValidator;
import com.iofairy.except.ConditionsNotMetException;
import com.iofairy.range.Range;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;
import static com.iofairy.validator.Preconditions.*;

/**
 * @version 1.0
 * @date 2026/3/18 17:00
 */
public class ParameterValidatorTest {

    @Test
    void testUserRegisterValidateFail() {
        UserRegister userRegister = new UserRegister();
        userRegister.setUsername("张三");
        userRegister.setHobbies(Arrays.asList("篮球", "足球", null));

        try {
            ParameterValidator.init()
                    .eachNotBlank(args(userRegister.getUsername(), userRegister.getPassword()), args("username", "password"))
                    .hasNotBlank(args(userRegister.getEmail(), userRegister.getPhone()), args("email", "phone"))
                    .length(userRegister.getPassword(), 6, 16, "password")
                    .range(userRegister.getAge(), Range.closed(0, 150), "age")
                    .inArray(userRegister.getGender(), new String[]{"男", "女"}, "gender")
                    .eachNotBlank(userRegister.getHobbies(), "hobbies爱好列表不能为空，且列表中不能有空值！")
                    .validate();


            throwException();
        } catch (Exception e) {
            System.out.println(e.getMessage());
            assertSame(e.getClass(), ConditionsNotMetException.class);
            assertEquals(e.getMessage(), "参数校验失败：[username, password]这些参数的每一个值都不能为空白字符串，但参数[password]为空白字符串！; " +
                    "[email, phone]这些参数至少有一个值不能为空白字符串，但所有参数都为空白字符串！; `password`的长度必须在[6, 16]之间，当前输入值为：null。; " +
                    "`age`的值必须在[0, 150]之间，当前输入值为：null。; `gender`只允许以下值：[男, 女]，当前输入值为：null。; hobbies爱好列表不能为空，且列表中不能有空值！");
        }
    }

    @Test
    void testUserRegisterValidatePass() {
        UserRegister userRegister = new UserRegister();
        userRegister.setUsername("张三");
        userRegister.setPassword("123456");
        userRegister.setPhone("12345678901");
        userRegister.setAge(18);
        userRegister.setGender("男");
        userRegister.setHobbies(Arrays.asList("篮球", "足球"));


        ParameterValidator.init()
                .eachNotBlank(args(userRegister.getUsername(), userRegister.getPassword()), args("username", "password"))
                .hasNotBlank(args(userRegister.getEmail(), userRegister.getPhone()), args("email", "phone"))
                .length(userRegister.getPassword(), 6, 16, "password")
                .range(userRegister.getAge(), Range.closed(0, 150), "age")
                .inArray(userRegister.getGender(), new String[]{"男", "女"}, "gender")
                .eachNotBlank(userRegister.getHobbies(), "hobbies爱好列表不能为空！")
                .validate();


    }


    void throwException() {
        throw new RuntimeException();
    }
}
