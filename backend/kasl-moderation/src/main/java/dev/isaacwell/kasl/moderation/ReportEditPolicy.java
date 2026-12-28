package dev.isaacwell.kasl.moderation;

/**
 * 신고를 받는 종류의 내용을 고치는 경로가 있는지. {@link ReportTarget#editPolicy()}가 돌려준다. 기본값이 없어 신고 대상을 만드는 기능은 둘 가운데 하나를 꼭 고른다.
 *
 * <ul>
 * <li>{@link #guarded()}: 고치는 경로(작성자 본인, 관리자)가 있고 <b>모든 경로가</b> 내용을 덮어쓰기 전에 {@link ReportEdits#check}를 부른다. 처리 중인 신고가
 * 있으면 409다. 계약 테스트({@code ReportEditContractTest}, {@code kasl-test})의 하위 클래스로 경로마다 확인한다.
 * <li>{@link #notEditable(String)}: 내용을 고치는 경로가 없다. 이유를 적는다. 이 종류로 {@link ReportEdits#check}를 부르면 신고가 없어도 개발 중 첫 호출에서
 * 실패한다 ({@link IllegalStateException}): 고치는 경로를 더했으면 {@link #guarded()}로 바꾼다.
 * </ul>
 */
public sealed interface ReportEditPolicy permits ReportEditPolicy.Guarded, ReportEditPolicy.NotEditable {

    /**
     * 고치는 경로가 있고 모두 {@link ReportEdits#check}를 거친다.
     */
    static ReportEditPolicy guarded() {
        return new Guarded();
    }

    /**
     * 고치는 경로가 없다.
     *
     * @param reason
     *            고칠 수 없는 이유(코드를 읽는 사람용, 화면에 나가지 않는다). 예: "관리자만 쓰고 고치지 않는 기록이다"
     */
    static ReportEditPolicy notEditable(String reason) {
        return new NotEditable(reason);
    }

    /** 고치는 경로가 있고 모두 확인을 거친다. */
    record Guarded() implements ReportEditPolicy {
    }

    /**
     * 고치는 경로가 없다.
     *
     * @param reason
     *            그 이유
     */
    record NotEditable(String reason) implements ReportEditPolicy {

        /**
         * 이유가 비었으면 거부한다.
         */
        public NotEditable {
            if (reason.isBlank()) {
                throw new IllegalArgumentException("고칠 수 없는 이유를 적어야 합니다");
            }
        }
    }
}
