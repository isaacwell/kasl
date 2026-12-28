package dev.isaacwell.kasl.exposure.internal;

import dev.isaacwell.kasl.exposure.ExposureFeature;
import dev.isaacwell.kasl.review.ReviewAlertType;

/**
 * 노출 점검의 점검 알림 종류.
 */
public enum ExposureReviewAlertType implements ReviewAlertType {

    /** "확실" 등급의 행이 처리되지 않고 남아 있다(건수). 노출 점검 메뉴의 담당자도 본다. */
    FINDINGS("exposure-findings"),

    /** 밤마다의 점검이 어떤 종류에서 오류로 멈췄다(종류 수). 다음 실행이 끝까지 보면 사라진다. */
    SCAN_FAILED("exposure-scan-failed"),

    /** 작성자가 고쳐 관리자의 확인을 기다리는 가린 글·댓글이 있다(건수). */
    AUTHOR_EDITED("exposure-author-edited"),

    /** 숨긴 글·댓글의 처리 기한이 다가왔다(건수, 알리기 시작하는 날 수, 기한의 날 수). */
    HIDE_DEADLINE_SOON("exposure-hide-deadline-soon"),

    /** 숨긴 글·댓글의 처리 기한이 지났다(건수, 기한의 날 수). 저절로 공개하거나 지우지 않는다. */
    HIDE_OVERDUE("exposure-hide-overdue");

    private final String code;

    ExposureReviewAlertType(String code) {
        this.code = code;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String messageKey() {
        return "kasl.exposure.review." + code;
    }

    @Override
    public String link() {
        return ExposureFeature.MENU;
    }

    @Override
    public String menu() {
        return ExposureFeature.MENU;
    }
}
