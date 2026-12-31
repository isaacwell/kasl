package dev.isaacwell.kasl.moderation;

/**
 * 방문자·회원의 불법촬영물등 신고를 접수했을 때의 처리. {@link ReportTarget#illegalFilmingIntake()}가 돌려준다. 기본은 {@link #blockOnReceipt()}다.
 *
 * <ul>
 * <li>{@link #blockOnReceipt()}: 관리자의 판단을 기다리지 않고 접수하면서 바로 차단한다. 게시물과 댓글처럼 하나를 가리키는 종류는 모두 이것이다.
 * <li>{@link #alertOnReceipt(String)}: 차단하지 않고 접수한 직후 운영 알림 메일로 알려 관리자가 판단하게 한다.
 * </ul>
 */
public sealed interface IllegalFilmingIntake
        permits
        IllegalFilmingIntake.BlockOnReceipt,
        IllegalFilmingIntake.AlertOnReceipt {

    /**
     * 접수하면서 바로 차단한다.
     */
    static IllegalFilmingIntake blockOnReceipt() {
        return new BlockOnReceipt();
    }

    /**
     * 차단하지 않고 접수한 직후 운영 알림 메일로 알린다. 정식 신고서를 받아도 차단하지 않고 한 번 더 알리며, 처리할 때까지 한 시간마다 다시 알린다.
     *
     * <p>
     * <b>차단하면 게시물 하나가 아니라 서비스 단위(고객의 사이트 전체, 상점 전체 등)가 중단되는 종류에만 사용한다.</b> 게시물·댓글처럼 하나를 가리키는 종류에는 사용하지 않는다. 불법촬영물등은
     * 인식하면 지체 없이 삭제·접속차단 등의 조치를 해야 하므로(전기통신사업법 제22조의5 ①), 이 종류의 신고는 관리자가 바로 확인해야 한다. 운영 알림을 받는 사람이 없는 사이트에서는 이 선언과 관계없이
     * 접수하면서 바로 차단한다: 아무도 모르는 접수로는 "지체 없이"를 지킬 수 없다.
     *
     * <p>
     * 관리자가 대신 등록하는 기관·단체와 개인의 요청, 심의 요청은 이 종류에서도 차단한다.
     *
     * @param reason
     *            차단하면 중단되는 범위와 이유. 신고 처리 설정과 이 종류의 신고 상세에 그대로 표시하므로 관리자가 읽을 문장으로 적는다
     * @throws IllegalArgumentException
     *             이유가 비었을 때. 신고 대상을 확인하는 시작 단계에서 드러난다
     */
    static IllegalFilmingIntake alertOnReceipt(String reason) {
        return new AlertOnReceipt(reason);
    }

    /** 접수하면서 바로 차단한다. */
    record BlockOnReceipt() implements IllegalFilmingIntake {
    }

    /**
     * 차단하지 않고 바로 알린다.
     *
     * @param reason
     *            그 이유
     */
    record AlertOnReceipt(String reason) implements IllegalFilmingIntake {

        /**
         * 이유가 비었으면 거부한다.
         */
        public AlertOnReceipt {
            if (reason.isBlank()) {
                throw new IllegalArgumentException("불법촬영물등 신고를 접수하면서 차단하지 않는 이유를 적어야 합니다");
            }
        }
    }
}
