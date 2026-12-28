package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.review.internal.CoreReviewAlertType;
import dev.isaacwell.kasl.security.PermissionAction;
import org.jspecify.annotations.Nullable;

/**
 * 점검 알림의 종류. 코어의 종류는 {@link CoreReviewAlertType}이고, 다른 영역과 선택 모듈은 자기 enum으로 이 인터페이스를 구현해 {@link ReviewAlertProvider}로
 * 알림을 더한다.
 *
 * <p>
 * 문구는 메시지 키로 둔다: 표시 이름은 {@code <messageKey>.label}, 알림의 글은 {@code <messageKey>.<사유>}다. 화면은 서버가 푼 글을 그대로 보여 주므로 새 종류가
 * 생겨도 화면을 고치지 않아도 된다.
 *
 * <p>
 * 이름이 겹치거나, 표시 이름의 문구가 없거나, {@link #menu()}가 등록되지 않은 메뉴이면 웹 앱이 시작하지 않는다.
 */
public interface ReviewAlertType {

    /**
     * 종류의 고정된 이름(소문자와 붙임표, 예: {@code access-review-due}). 응답의 {@code kind}로 나간다.
     */
    String code();

    /**
     * 문구의 메시지 키 앞부분(예: {@code kasl.review.alert.access-review-due}).
     */
    String messageKey();

    /**
     * 알림에서 바로 갈 화면을 가리키는 키(예: {@code access-review}). 주소가 아니라 화면이 자기 라우트로 바꾸는 이름이다. 갈 화면이 없으면 {@code null}이고 할 일은 알림의
     * 글에 적는다(예: 서버 작업 문제는 서버에서 {@code server-check}).
     */
    @Nullable
    String link();

    /**
     * 이 알림을 최고관리자 밖에서도 볼 관리자의 메뉴 키. 그 메뉴의 조회 권한이 있는 관리자의 대시보드에도 같은 알림이 나온다(신고처럼 맡은 담당자가 기한 안에 처리해야 하는 일).
     * {@code null}(기본)이면 최고관리자의 "점검 알림"에만 나온다.
     */
    default @Nullable String menu() {
        return null;
    }

    /**
     * 메뉴 담당자가 이 알림을 보는 데 필요한 그 메뉴의 권한. 기본은 조회({@code VIEW})다. 고칠 수 있는 사람만 끝낼 수 있는 일이면 수정({@code UPDATE})으로 좁힌다.
     */
    default PermissionAction menuAction() {
        return PermissionAction.VIEW;
    }
}
