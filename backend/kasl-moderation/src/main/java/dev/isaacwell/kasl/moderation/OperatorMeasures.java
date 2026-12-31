package dev.isaacwell.kasl.moderation;

import dev.isaacwell.kasl.auth.AdminPrincipal;

/**
 * 신고나 요청 없이 운영자가 판단해 하는 조치. 사이트가 만든 관리자 화면에서 사용한다. 신고 처리 메뉴의 "직접 조치"와 같은 코드로 처리하므로 신고 처리 기록, 감사 기록, 게시자 통지, 30일 상한, 복원한
 * 뒤 다시 적용이 같다.
 *
 * <p>
 * <b>권한은 이 인터페이스가 확인한다.</b> 전달받은 관리자에게 신고 처리 메뉴({@link ReportLookup#MENU})의 수정 권한이 없으면
 * {@link dev.isaacwell.kasl.core.ForbiddenException}이다. 조치가 신고 처리 기록에 남고 해제도 그 메뉴에서 하기 때문이다.
 *
 * <p>
 * 불법촬영물등은 받지 않는다: 세부 사유, 불법촬영물이 아님의 확인, 심의 절차가 필요해 신고 처리 메뉴에서만 조치한다.
 *
 * <p>
 * 처리 중인 신고가 있는 콘텐츠에는 조치할 수 없다({@link dev.isaacwell.kasl.core.ConflictException}, 문구에 신고 번호가 있다). 이 인터페이스로 한 임시조치도 처리 중인
 * 신고로 남으므로, 임시조치한 콘텐츠를 삭제하려면 신고 처리 메뉴에서 삭제하거나 먼저 {@link #release}로 해제한다.
 */
public interface OperatorMeasures {

    /**
     * 정한 날수 동안 다른 사람이 볼 수 없게 한다. 게시자에게 조치의 종류와 사유의 종류, 기한을 이메일로 알린다.
     *
     * @param targetType
     *            콘텐츠의 종류({@link ReportTarget#type()})
     * @param targetId
     *            글의 id
     * @param reason
     *            사유. {@link ReportReason#ILLEGAL_FILMING}이면 {@link IllegalArgumentException}이다
     * @param days
     *            날수(1~30)
     * @param note
     *            판단의 근거(1,000자까지). 처리 기록에만 남기고 게시자에게 보내지 않는다
     * @param admin
     *            조치하는 관리자
     * @return 한 조치
     */
    TargetMeasure temporaryBlock(String targetType, long targetId, ReportReason reason, int days, String note,
            AdminPrincipal admin);

    /**
     * 삭제한다. 게시자에게 삭제한 사실과 사유의 종류를 이메일로 알린다.
     *
     * @param targetType
     *            콘텐츠의 종류
     * @param targetId
     *            글의 id
     * @param reason
     *            사유. {@link ReportReason#ILLEGAL_FILMING}이면 {@link IllegalArgumentException}이다
     * @param note
     *            판단의 근거(1,000자까지)
     * @param admin
     *            조치하는 관리자
     * @return 한 조치
     */
    TargetMeasure remove(String targetType, long targetId, ReportReason reason, String note, AdminPrincipal admin);

    /**
     * 운영자가 직접 한 임시조치를 해제한다. 신고나 요청에 따른 차단은 해제하지 않는다: 그런 차단만 있으면 {@link dev.isaacwell.kasl.core.ConflictException}이고, 함께
     * 있으면 콘텐츠는 계속 가려진다.
     *
     * @param targetType
     *            콘텐츠의 종류
     * @param targetId
     *            글의 id
     * @param note
     *            해제하는 이유(1,000자까지)
     * @param admin
     *            조치하는 관리자
     * @return 해제한 조치
     */
    TargetMeasure release(String targetType, long targetId, String note, AdminPrincipal admin);
}
