package dev.isaacwell.kasl.retention;

import java.util.Locale;

/**
 * 근거가 "기타"({@link RetentionHoldBasis#OTHER})인 보류의 사유 유형. 개인정보 보호법 제15조 ① 6호(처리자의 정당한 이익)는 구체적이고 명확한 목적만 인정한다(통합 안내서
 * 51쪽): <b>실제로 진행 중인</b> 수사·조사나 분쟁만 받고, 앞으로 생길지 모르는 분쟁에 대비하는 용도는 받지 않는다. 처리방침 작성지침 32쪽의 예외("관계 법령 위반에 따른 수사·조사 등이 진행 중인
 * 경우")와 같은 틀이다.
 */
public enum RetentionHoldReasonType {

    /** 관계 법령 위반에 따른 수사·조사가 진행 중이다(영장 없는 협조 요청 포함). */
    INVESTIGATION(false),

    /** 이용자와의 소송이 진행 중이다. */
    LITIGATION(true),

    /** 이용자와의 조정이나 민원이 진행 중이다. */
    MEDIATION_COMPLAINT(true),

    /** 권리침해 신고(명예훼손, 저작권 등)를 처리하고 있다. */
    RIGHTS_INFRINGEMENT(true);

    private final boolean dispute;

    RetentionHoldReasonType(boolean dispute) {
        this.dispute = dispute;
    }

    /**
     * 이용자와의 분쟁인지. 화면이 "이 보류는 작성자 본인의 삭제를 막지 않는다"를 안내한다.
     */
    public boolean dispute() {
        return dispute;
    }

    /**
     * 표시 이름의 메시지 키.
     */
    public String labelKey() {
        return "kasl.retention.reason-type." + name().toLowerCase(Locale.ROOT)
                .replace('_', '-');
    }
}
