package cc.shturl.wa.demo.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("public_daily_portraits")
public class PublicDailyPortraits extends BaseEntity {
    private Long customerTypeId;
    private String imagePath;
    private Long createdBy;
    private LocalDate bizDate;
}
