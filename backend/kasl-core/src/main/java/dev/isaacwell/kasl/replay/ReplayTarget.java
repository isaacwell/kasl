package dev.isaacwell.kasl.replay;

/**
 * 다시 적용 기록의 대상.
 *
 * @param type
 *            대상의 종류(예: {@code notice}, {@code admin}, {@code ip-rule})
 * @param id
 *            대상의 id. DB의 id나 규칙의 키처럼 복원된 DB에서 대상을 다시 찾을 수 있는 값. 이메일·이름 같은 정보주체 식별 값은 쓰지 않는다
 */
public record ReplayTarget(String type, String id) {

    /**
     * 숫자 id로 만든다.
     */
    public static ReplayTarget of(String type, long id) {
        return new ReplayTarget(type, Long.toString(id));
    }
}
