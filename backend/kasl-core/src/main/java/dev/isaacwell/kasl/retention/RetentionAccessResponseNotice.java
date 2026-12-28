package dev.isaacwell.kasl.retention;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 개인정보 열람 요구에 대한 답변과 처리방침에 안내 문구를 어떻게 표시할지.
 *
 * <p>
 * 누구에게나 보이면 보전요청을 받은 사람에게도 받지 않은 사람에게도 같은 응답이 나가 개별 응답이 보전요청을 드러내지 않는다. 다만 이 문구가 사실과 다르거나 열람을 거절하는 응답으로 읽힐 수 있다(개인정보
 * 보호법 시행령 제42조 ②: 열람을 제한·거절하면 그 사유와 이의제기 방법을 알린다).
 */
@ModuleApi
public enum RetentionAccessResponseNotice {

    /** 아직 정하지 않았다(처리방침 초안에 작성할 자리가 남는다). */
    UNDECIDED,

    /** 열람을 요구한 누구에게나, 처리방침에도 보인다. */
    INCLUDE,

    /** 숨긴 내역이 있는 사람에게만 답변에 적는다. 처리방침과 회원의 내 정보에는 넣지 않는다. */
    OMIT
}
