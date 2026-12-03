package cc.shturl.wa.demo.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("users")
public class User extends BaseEntity {
    private String username;
    private String passwordHash;
    private String email;
    private String phone;
    private String avatarUrl;
    private Integer status;
    private String audience;
    /** 1 可生成今日顾客。只发给这次改动前已经存在的对外版账号。 */
    private Integer portraitCreator;
    private LocalDateTime lastLoginAt;
}

