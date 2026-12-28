package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;
import java.time.Instant;
import java.util.Map;

/**
 * 시행 중인 처리방침에서 꺼낸 항목의 본문. 개인정보 이용·제공 내역 통지의 문안을 미리 채울 때 쓴다.
 *
 * @param version
 *            처리방침의 버전 번호
 * @param effectiveFrom
 *            그 버전의 시행 시각
 * @param sections
 *            항목 이름 → 태그를 뗀 본문(찾지 못했으면 빈 글자)
 */
@ModuleApi
public record PrivacyPolicyExcerpt(int version, Instant effectiveFrom, Map<String, String> sections) {

    /**
     * 맵을 바뀌지 않게 복사한다.
     */
    public PrivacyPolicyExcerpt {
        sections = Map.copyOf(sections);
    }
}
