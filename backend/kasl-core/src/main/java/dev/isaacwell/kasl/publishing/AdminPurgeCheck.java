package dev.isaacwell.kasl.publishing;

/**
 * 관리자가 직접 영구 삭제하려 할 때 확인 장치가 내는 답. 관리 화면은 버튼을 누르기 전에 이 답을 보고 까닭을 받는다. 막는 답은 없다: 근거가 영장·법원 명령, 법령상 보존 의무인 자동 삭제 보류는 걸 때
 * 사본을 떠 두므로 관리자의 삭제를 막지 않는다.
 */
public enum AdminPurgeCheck {

    /** 막을 까닭이 없다. */
    FREE,

    /** 지울 수는 있지만 경고를 보이고 까닭을 받아 감사 로그에 남긴다(근거가 "기타"인 자동 삭제 보류). */
    REASON_REQUIRED;

    /**
     * 둘 가운데 더 강한 답.
     */
    public AdminPurgeCheck strongest(AdminPurgeCheck other) {
        if (this == REASON_REQUIRED || other == REASON_REQUIRED) {
            return REASON_REQUIRED;
        }
        return FREE;
    }
}
