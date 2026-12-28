package dev.isaacwell.kasl.publishing;

/**
 * 영구 삭제를 부른 까닭. 영구 삭제를 묻는 쪽({@link ContentPurges#hold})이 꼭 밝히고, 확인 장치({@link ContentPurgeGuard})가 받는다. 남겨 둔 글에는 까닭을 함께
 * 적어 두어, 장치가 풀린 뒤 다시 물을 때({@link ContentPurges#release})도 같은 까닭으로 묻는다.
 *
 * <p>
 * 장치는 본인의 삭제({@link #AUTHOR})와 그 밖의 삭제를 가른다: 개인정보의 처리는 늘 법적 근거가 있어야 하므로, 자동 삭제 보류 가운데 근거가 "기타"인 것(영장이나 법령상 의무가 없는 요청)은
 * 본인의 삭제를 막지 않는다. 영장·법원 명령, 법령상 보존 의무의 보류는 걸 때 사본을 떠 두므로 어떤 까닭의 삭제도 막지 않는다. 처리 중인 신고는 까닭과 상관없이 남긴다.
 */
public enum ContentPurgeCause {

    /**
     * 정보주체 본인의 삭제: 작성자가 자기 글을 지웠다(본인 삭제, 탈퇴하며 고른 "내 글 삭제", 그 다시 적용과 야간 정리).
     */
    AUTHOR,

    /**
     * 관리자의 삭제: 휴지통의 영구 삭제처럼 관리자가 요청한 영구 삭제.
     */
    ADMIN,

    /**
     * 자동 삭제: 휴지통 보관 기간 만료처럼 예약 작업이 기간이 지나 하는 영구 삭제. 백업에서 복원한 뒤 며칠은 하지 않고 남겨
     * 둔다({@link ContentPurgeGuard#pausesAutoPurge}).
     */
    SYSTEM,

    /**
     * 복원 뒤 다시 적용: 백업 뒤에 이미 한 영구 삭제를 되살아난 글에 다시 한다. 보류는 자동 삭제처럼 보되, 복원한 뒤의 며칠을 기다리지 않는다.
     */
    REPLAY;

    /**
     * 정보주체 본인의 삭제인지.
     */
    public boolean byAuthor() {
        return this == AUTHOR;
    }
}
