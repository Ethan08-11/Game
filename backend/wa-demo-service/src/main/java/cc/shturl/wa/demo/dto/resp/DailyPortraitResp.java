package cc.shturl.wa.demo.dto.resp;

import java.time.LocalDate;

public record DailyPortraitResp(Long portraitId, Long customerTypeId, String customerCode, String customerName,
                                String imageUrl, String effectType, Integer effectValue, Integer triggerChance,
                                LocalDate bizDate) {
}
