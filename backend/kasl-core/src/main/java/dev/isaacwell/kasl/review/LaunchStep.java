package dev.isaacwell.kasl.review;

import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 사이트 공개 준비 단계 하나. 대시보드의 "사이트 공개 준비"에 차례대로 보인다.
 *
 * <p>
 * 법정 의무({@link LaunchStepDuty#statutory()})는 조문 근거가 없으면 만들 수 없다: 근거 없는 단계를 "미룰 수 없음"으로 두지 않게 구조로 막는다.
 *
 * @param code
 *            단계의 고정된 이름(소문자와 붙임표, 예: {@code privacy-policy-draft}). 미루기의 저장과 API 주소에 쓴다
 * @param order
 *            차례(작은 것이 앞). 코어는 100 간격으로 쓴다
 * @param duty
 *            구분
 * @param messageKey
 *            문구의 메시지 키 앞부분. 이름은 {@code <messageKey>.label}, 이유는 {@code <messageKey>.reason}이다
 * @param basisKey
 *            조문 근거의 메시지 키(예: "개인정보 보호법 제30조 ①"). 법정 의무이면 꼭 있다. 권장이면 {@code null}
 * @param link
 *            갈 화면을 가리키는 키. 주소가 아니라 화면이 자기 라우트로 바꾸는 이름이다. 갈 화면이 없으면(저절로 끝나는 단계) {@code null}. 화면이 모르는 이름이면 링크 없이 보인다.
 *            사이트가 만든 화면은 가리킬 수 없다
 * @param alertKinds
 *            이 단계가 대신하는 점검 알림의 종류. 이 단계가 목록에 있으면 최고관리자의 할 일에서 이 알림을 뺀다(같은 일이 두 곳에 나오지 않게)
 * @param check
 *            지금 상태의 판정
 * @param reasonKey
 *            이유의 메시지 키. 따로 주지 않으면 {@code <messageKey>.reason}이다. 사이트의 구성에 따라 이유가 다른 단계만 {@link #withReason(String)}으로
 *            바꾼다
 * @param alertsOutsideList
 *            이 단계를 끝냈거나 목록이 접혔을 때 {@code alertKinds}의 알림을 다시 내는지. 단계의 완료와 알림의 조건이 같은 단계는 거짓이다. 처음 한 번만 단계로 안내하고 그 뒤는
 *            알림이 맡는 일만 {@link #withAlertsOutsideList()}로 바꾼다
 */
public record LaunchStep(String code, int order, LaunchStepDuty duty, String messageKey, @Nullable String basisKey,
        @Nullable String link, List<ReviewAlertType> alertKinds, LaunchStepCheck check, String reasonKey,
        boolean alertsOutsideList) {

    private static final Pattern CODE = Pattern.compile("[a-z][a-z0-9-]{0,63}");

    /**
     * 값을 검사하고 목록을 고칠 수 없게 복사한다.
     *
     * @throws IllegalArgumentException
     *             이름의 모양이 틀렸거나, 법정 의무인데 조문 근거가 없을 때
     */
    public LaunchStep {
        if (!CODE.matcher(code)
                .matches()) {
            throw new IllegalArgumentException("단계 이름의 형식이 잘못됐습니다: " + code);
        }
        if (messageKey.isBlank()) {
            throw new IllegalArgumentException("단계의 메시지 키가 비었습니다: " + code);
        }
        if (duty.statutory() && (basisKey == null || basisKey.isBlank())) {
            throw new IllegalArgumentException("법정 의무인 단계에는 조문 근거가 있어야 합니다: " + code);
        }
        alertKinds = List.copyOf(alertKinds);
        Objects.requireNonNull(check, "check");
        Objects.requireNonNull(reasonKey, "reasonKey");
    }

    /** 이유의 메시지 키가 {@code <messageKey>.reason}인 단계. */
    public LaunchStep(String code, int order, LaunchStepDuty duty, String messageKey, @Nullable String basisKey,
            @Nullable String link, List<ReviewAlertType> alertKinds, LaunchStepCheck check) {
        this(code, order, duty, messageKey, basisKey, link, alertKinds, check, messageKey + ".reason", false);
    }

    /**
     * 이유만 바꾼 같은 단계. 이유의 메시지 키는 {@code <messageKey>.reason.<variant>}가 된다.
     *
     * @param variant
     *            이유의 종류(소문자와 붙임표)
     */
    public LaunchStep withReason(String variant) {
        return new LaunchStep(code, order, duty, messageKey, basisKey, link, alertKinds, check, messageKey
                + ".reason." + variant, alertsOutsideList);
    }

    /**
     * 목록에 할 일로 있는 동안만 알림을 대신하는 같은 단계. 단계를 끝냈거나, 이 단계를 미뤄 남은 할 일이 없는 목록이 접히면 알림이 나온다.
     */
    public LaunchStep withAlertsOutsideList() {
        return new LaunchStep(code, order, duty, messageKey, basisKey, link, alertKinds, check, reasonKey, true);
    }

    /** 이름의 메시지 키. */
    public String labelKey() {
        return messageKey + ".label";
    }

    /** [나중에 하기]로 미룰 수 있는지. */
    public boolean deferrable() {
        return duty.deferrable();
    }
}
