package edu.course.identity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.Instant;

@TableName("app_user")
public class Account {
    @TableId(type = IdType.AUTO)
    public Long id;

    public String username;
    public String passwordHash;
    public String displayName;
    public Role role;
    public AccountStatus status;
    public String major;
    public Integer entryYear;
    public String department;
    public String email;
    public String phone;
    public Integer tokenVersion;
    public Boolean mustChangePassword;
    public Instant lastLoginAt;
    public Instant passwordChangedAt;
    public Instant createdAt;
    public Instant updatedAt;

    public Long getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public Role getRole() {
        return role;
    }

    public AccountStatus getStatus() {
        return status;
    }

    public String getEmail() {
        return email;
    }

    public boolean isActive() {
        return status == null || status == AccountStatus.ACTIVE;
    }

    public int currentTokenVersion() {
        return tokenVersion == null ? 1 : tokenVersion;
    }

    public boolean requiresPasswordChange() {
        return Boolean.TRUE.equals(mustChangePassword);
    }
}
