package edu.course.identity;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;

import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface AccountMapper extends BaseMapper<Account> {
    default Account findByUsernameAndRole(String username, Role role) {
        return selectOne(
                Wrappers.lambdaQuery(Account.class)
                        .eq(Account::getUsername, username)
                        .eq(Account::getRole, role));
    }
}
