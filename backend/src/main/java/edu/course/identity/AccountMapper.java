package edu.course.identity;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.Instant;
import java.util.List;

@Mapper
public interface AccountMapper extends BaseMapper<Account> {
    default Account findByUsernameAndRole(String username, Role role) {
        return selectOne(
                Wrappers.lambdaQuery(Account.class)
                        .eq(Account::getUsername, username)
                        .eq(Account::getRole, role));
    }

    @Select("SELECT * FROM app_user WHERE lower(email) = lower(#{email}) LIMIT 1")
    Account findByEmail(@Param("email") String email);

    @Select(
            "SELECT * FROM app_user WHERE lower(email) = lower(#{email}) AND role = #{role} LIMIT 1")
    Account findByEmailAndRole(@Param("email") String email, @Param("role") String role);

    @Select(
            """
            <script>
            SELECT EXISTS(
                SELECT 1 FROM app_user
                WHERE lower(email) = lower(#{email})
                <if test="excludeId != null">
                  AND id &lt;&gt; #{excludeId}
                </if>
            )
            </script>
            """)
    boolean existsByEmailExcluding(
            @Param("email") String email, @Param("excludeId") Long excludeId);

    @Select("SELECT EXISTS(SELECT 1 FROM app_user WHERE username = #{username})")
    boolean existsByUsername(@Param("username") String username);

    @Select("SELECT * FROM app_user WHERE id = #{id} FOR UPDATE")
    Account lockById(@Param("id") long id);

    @Select("SELECT count(*) FROM app_user WHERE role = 'ADMIN' AND status = 'ACTIVE'")
    long countActiveAdmins();

    @Update("UPDATE app_user SET last_login_at = #{at} WHERE id = #{id}")
    int touchLastLogin(@Param("id") long id, @Param("at") Instant at);

    @Select(
            """
            <script>
            SELECT * FROM app_user
            <where>
              <if test="role != null and role != ''">
                AND role = #{role}
              </if>
              <if test="status != null and status != ''">
                AND status = #{status}
              </if>
              <if test="major != null and major != ''">
                AND major = #{major}
              </if>
              <if test="entryYear != null">
                AND entry_year = #{entryYear}
              </if>
              <if test="keyword != null and keyword != ''">
                AND (
                  username ILIKE '%' || #{keyword} || '%'
                  OR display_name ILIKE '%' || #{keyword} || '%'
                  OR coalesce(email, '') ILIKE '%' || #{keyword} || '%'
                  OR coalesce(department, '') ILIKE '%' || #{keyword} || '%'
                  OR coalesce(major, '') ILIKE '%' || #{keyword} || '%'
                )
              </if>
            </where>
            ORDER BY id DESC
            LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<Account> searchAccounts(
            @Param("role") String role,
            @Param("status") String status,
            @Param("major") String major,
            @Param("entryYear") Integer entryYear,
            @Param("keyword") String keyword,
            @Param("limit") int limit,
            @Param("offset") int offset);

    @Select(
            """
            <script>
            SELECT count(*) FROM app_user
            <where>
              <if test="role != null and role != ''">
                AND role = #{role}
              </if>
              <if test="status != null and status != ''">
                AND status = #{status}
              </if>
              <if test="major != null and major != ''">
                AND major = #{major}
              </if>
              <if test="entryYear != null">
                AND entry_year = #{entryYear}
              </if>
              <if test="keyword != null and keyword != ''">
                AND (
                  username ILIKE '%' || #{keyword} || '%'
                  OR display_name ILIKE '%' || #{keyword} || '%'
                  OR coalesce(email, '') ILIKE '%' || #{keyword} || '%'
                  OR coalesce(department, '') ILIKE '%' || #{keyword} || '%'
                  OR coalesce(major, '') ILIKE '%' || #{keyword} || '%'
                )
              </if>
            </where>
            </script>
            """)
    long countAccounts(
            @Param("role") String role,
            @Param("status") String status,
            @Param("major") String major,
            @Param("entryYear") Integer entryYear,
            @Param("keyword") String keyword);
}
