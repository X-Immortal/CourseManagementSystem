package edu.course.identity;

import com.baomidou.mybatisplus.annotation.TableName;

@TableName("app_user")
public class Account {
    public Long id;
    public String username;
    public String passwordHash;
    public String displayName;
    public Role role;
    public String major;
    public Integer entryYear;

    public String getUsername() {
        return username;
    }

    public Role getRole() {
        return role;
    }
}
