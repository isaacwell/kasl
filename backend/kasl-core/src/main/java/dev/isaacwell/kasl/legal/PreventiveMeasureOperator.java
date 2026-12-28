package dev.isaacwell.kasl.legal;

/**
 * 사전조치의무사업자인지 (질문 7). 전기통신사업법 시행령 제30조의6 ①: 부가통신사업을 신고한 자(신고 면제 포함)로서 별표 3의2의 서비스(SNS·온라인 커뮤니티·대화방, 개인방송, 검색)를 제공하고 전년도
 * 부가통신 매출 10억 원 이상이거나 전년도 말 기준 직전 3개월 하루 평균 이용자 10만 명 이상인 자(2호), 또는 특수유형부가통신사업자 중 법 제2조 14호 가목(1호)이다.
 *
 * <p>
 * "예"면 불법촬영물등 유통방지 고시의 의무를 시작 검사로 지킨다: 신고 모듈을 켰으면 불법촬영물등 신고 기록을 3년 이상 두고(제5조 ④,
 * {@code ComplianceDefaults.PREVENTIVE_REPORT_RECORDS_YEARS}), 댓글 모듈을 켰으면 댓글 폼의 불법촬영물 사전 안내를 끌 수 없다(제8조). 정식 신고의 처리 결과
 * 통지 기한은 한 차례만 연장할 수 있다(제5조 ③, {@code ComplianceDefaults.PREVENTIVE_RESULT_NOTICE_EXTENSIONS}). "아니요"면 사이트가 고른 값을 그대로
 * 쓴다. 질문 4(부가통신사업)가 "아니요"면 2호에 해당할 수 없어 묻지 않고 "아니요"다.
 */
public enum PreventiveMeasureOperator {

    /** 사전조치의무사업자다. */
    YES,

    /** 아니다. */
    NO;

    /** 사전조치의무사업자의 의무를 시작 검사로 강제하는지("예"만). */
    public boolean enforced() {
        return this == YES;
    }
}
