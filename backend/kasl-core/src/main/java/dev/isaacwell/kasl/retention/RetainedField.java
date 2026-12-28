package dev.isaacwell.kasl.retention;

/**
 * 보류 시점 사본의 한 칸. 화면은 기능별 코드 없이 칸 이름(메시지 키)과 값으로 그린다.
 *
 * @param labelKey
 *            칸 이름의 메시지 키
 * @param value
 *            값(글자만. 화면은 HTML로 그리지 않는다)
 * @param secret
 *            보존 스키마에 평문으로 두지 않을 값인지(신고인 연락처 등). 참이면 코어가 사본의 파일과 같은 방식으로 암호화해 두고, 최고관리자가 열거나 내보낼 때만 푼다. 보류가 끝나 사본을 지우면
 *            감싼 키도 함께 지워져 다시 풀 수 없다
 */
public record RetainedField(String labelKey, String value, boolean secret) {

    /**
     * 평문으로 두는 칸.
     */
    public RetainedField(String labelKey, String value) {
        this(labelKey, value, false);
    }

    /**
     * 암호화해 두는 칸.
     */
    public static RetainedField secret(String labelKey, String value) {
        return new RetainedField(labelKey, value, true);
    }
}
