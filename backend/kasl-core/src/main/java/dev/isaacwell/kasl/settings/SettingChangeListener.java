package dev.isaacwell.kasl.settings;

/**
 * 설정 값이 바뀐 것을 듣는 자리. {@link Settings#addChangeListener}로 더한다.
 *
 * <p>
 * 값을 바꾼 트랜잭션 안에서 감사 기록 다음에 불린다. 화면의 API든 서버 명령이든 {@link Settings}를 거친 변경은 모두 온다. 값이 그대로인 저장은 오지 않는다. 여기서 한 DB 작업(발송 대기의
 * 메일, 다른 설정의 변경)은 그 변경과 함께 커밋되거나 함께 되돌려진다.
 */
@FunctionalInterface
public interface SettingChangeListener {

    /**
     * 값이 바뀌었다.
     */
    void settingChanged(SettingChanged change);
}
