package cc.shturl.wa.demo.dto.req;

import jakarta.validation.constraints.NotBlank;

public record TutorialStepReq(@NotBlank String step) {
}
