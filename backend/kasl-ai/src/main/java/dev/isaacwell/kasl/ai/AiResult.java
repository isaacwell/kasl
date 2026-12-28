package dev.isaacwell.kasl.ai;

import dev.isaacwell.kasl.html.PersonalDataKind;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * 작업의 결과. <b>제안일 뿐이다</b>: 게이트웨이는 아무것도 저장하거나 공개하지 않는다. 사람이 고르고 고쳐서 저장한다.
 *
 * @param task
 *            작업의 이름
 * @param promptVersion
 *            프롬프트의 버전
 * @param text
 *            글로 답하는 작업의 결과(HTML 작업이면 정화를 거친 HTML). 구조화 출력이면 {@code null}
 * @param data
 *            구조화 출력(스키마로 검증됨). HTML 항목은 정화를 거쳤고 그 밖의 글은 꾸밈 없는 글이다
 * @param provider
 *            공급자
 * @param model
 *            모델
 * @param maskedPersonalData
 *            보내기 전에 가린 개인정보의 종류({@link AiPersonalDataRule#MASK} 작업)
 * @param confirmedPersonalData
 *            사람이 확인하고 보낸 개인정보의 종류
 */
public record AiResult(String task, String promptVersion, @Nullable String text, @Nullable Map<String, Object> data,
        String provider, String model, List<PersonalDataKind> maskedPersonalData,
        List<PersonalDataKind> confirmedPersonalData) {

    public AiResult {
        data = data == null ? null : Collections.unmodifiableMap(new LinkedHashMap<>(data));
        maskedPersonalData = List.copyOf(maskedPersonalData);
        confirmedPersonalData = List.copyOf(confirmedPersonalData);
    }
}
