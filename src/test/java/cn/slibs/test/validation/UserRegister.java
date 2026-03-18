package cn.slibs.test.validation;

import lombok.Data;

import java.util.List;

/**
 * @version 1.0
 * @date 2026/3/18 16:56
 */
@Data
public class UserRegister {
    private String username;
    private String password;
    private String email;
    private String phone;
    private Integer age;
    private String gender;
    private List<String> hobbies;
}
