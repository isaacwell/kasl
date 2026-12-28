package dev.isaacwell.kasl.test;

/**
 * 자동 삭제 보류 등록 요청({@code POST /api/admin/retention-holds})에서 근거마다 꼭 받는 칸. 모듈과 사이트의 테스트가 보류를 걸 때 요청 JSON에 붙인다.
 *
 * <pre>
 * admin.postJson("/api/admin/retention-holds", "{\"targetType\":\"member\",\"targetId\":7,\"basis\":\"COURT_ORDER\","
 *         + "\"reason\":\"영장\",\"reference\":\"시험-1\",\"expiresOn\":\"2026-03-01\""
 *         + RetentionHoldRequests.requiredFields("COURT_ORDER") + "}");
 * </pre>
 */
public final class RetentionHoldRequests {

    /** 영장·법원 명령과 법령상 보존 의무에서 꼭 받는, 수사기관과 맞춘 것. */
    private static final String INVESTIGATION = ",\"scope\":\"시험 범위\",\"accessHandling\":\"수사관에게 먼저 연락\","
            + "\"noticePlan\":\"수사 종결 뒤\",\"releaseContactRequested\":true";

    private RetentionHoldRequests() {
    }

    /**
     * 근거마다 꼭 받는 칸을 앞에 쉼표를 붙인 JSON 조각으로 낸다. 기타: 사유 유형(수사·조사). 영장·법원 명령: 비밀유지 요청 있음과 수사기관과 맞춘 것. 법령상 보존 의무: 수사기관과 맞춘 것과
     * "숨김(보전 중만)", 그 이유. 법령상 보존 의무는 요청의 {@code reference}(요청서 번호)도 있어야 한다.
     *
     * @param basis
     *            {@code OTHER}, {@code COURT_ORDER}, {@code STATUTORY}
     */
    public static String requiredFields(String basis) {
        return switch (basis) {
            case "OTHER" -> ",\"reasonType\":\"INVESTIGATION\"";
            case "COURT_ORDER" -> ",\"secrecy\":true" + INVESTIGATION;
            case "STATUTORY" -> INVESTIGATION + ",\"disclosure\":\"HIDE_WHILE_HELD\",\"choiceReason\":\"비밀유지 요청이 있음\"";
            default -> throw new IllegalArgumentException("모르는 근거: " + basis);
        };
    }
}
