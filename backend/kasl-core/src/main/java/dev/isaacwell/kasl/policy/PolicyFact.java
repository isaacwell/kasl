package dev.isaacwell.kasl.policy;

import java.util.regex.Pattern;

/**
 * 문서에 적히는, 사이트 구성에서 나온 사실 하나(켠 모듈, 공개 폼의 보유 기간, 기록 보관 기간, 위탁사 등).
 *
 * <p>
 * 본문을 만들거나 시행할 때의 사실을 버전에 함께 저장해 두고({@code generated_from}), 지금의 사실과 다르면 "갱신 필요"를 알린다. 값은 비교하기만 하므로 글자로 둔다. 개인정보와 비밀 값을
 * 넣지 않는다.
 *
 * @param key
 *            이름. 영역을 점으로 나눈다(예: {@code retention.audit-log}, {@code form.inquiry.retention}, {@code module.kasl-board})
 * @param value
 *            값(예: {@code P3Y}, {@code enabled})
 */
public record PolicyFact(String key, String value) {

    private static final Pattern KEY = Pattern.compile("[a-z0-9][a-z0-9._-]{0,99}");

    /**
     * 이름의 모양을 검증한다.
     */
    public PolicyFact {
        if (!KEY.matcher(key)
                .matches()) {
            throw new IllegalArgumentException("사실의 이름(key)은 소문자나 숫자로 시작하고 소문자, 숫자, 점, 붙임표, 밑줄만 사용할 수 있습니다: " + key);
        }
    }

    /**
     * 사실 하나를 만든다.
     */
    public static PolicyFact of(String key, String value) {
        return new PolicyFact(key, value);
    }
}
