package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.core.ModuleApi;
import org.jspecify.annotations.Nullable;

/**
 * 올해 개인정보 이용·제공 내역을 알릴 의무가 있는지의 답 (개인정보 보호법 제20조의2, 시행령 제15조의3 ①).
 *
 * @param forYear
 *            화면이 물은 해(한국 시간). 저장할 때의 해와 다르면 409
 * @param target
 *            답. 꼭 있다
 */
@ModuleApi
public record UsageNoticeTargetRequest(int forYear, @Nullable UsageNoticeTarget target) {
}
