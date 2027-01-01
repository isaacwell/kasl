package dev.isaacwell.kasl.legal;

import dev.isaacwell.kasl.core.ModuleApi;
import org.jspecify.annotations.Nullable;

/**
 * 운영 주체의 법적 성격에서 끌어낸, 다른 화면이 안내에 쓰는 값. 모든 관리자가 읽는다({@code GET /api/admin/legal-profile/notices}): 신고 처리, 댓글 설정, 유출 통지,
 * 처리방침 화면이 이 값으로 문구를 고른다. 답 자체(기관 이름 같은 것)는 없고 판단만 있다.
 *
 * @param provider
 *            정보통신서비스 제공자로 다루는지. 침해사고 신고와 이용자 통지(정보통신망법 제48조의3), 임시조치(제44조의2)를 의무로 표시한다
 * @param providerAnswersConflict
 *            제공자가 아니라는 답(질문 6)이 다른 답과 어긋나면 그 이유. 침해사고 화면이 왜 의무로 안내하는지를 이 값으로 알린다
 * @param childProtectionReporter
 *            아청법 제34조 ②의 신고의무 기관인지
 * @param sensitive
 *            회원 정보를 민감정보로 다루는지(유출 신고 기준이 1명)
 * @param communicationsSecrecyBasis
 *            방문자 접속 로그의 보관 근거를 통신비밀보호법으로 적는지
 * @param damageGuaranteeDuty
 *            손해배상책임 보장(개인정보 보호법 제39조의7)의 보험·공제 가입이나 준비금 적립을 안내하고 이행했는지 묻는지(대상)
 * @param cisoDuty
 *            정보보호 최고책임자의 지정·신고(정보통신망법 제45조의3)를 안내하고 이행했는지 묻는지(지정·신고 대상)
 * @param preventiveMeasureDuty
 *            사전조치의무사업자라 불법촬영물등 신고 기록 3년 하한과 댓글 폼의 사전 안내를 시작 검사로 강제하는지
 * @param illegalFilmingReview
 *            신고된 글이 불법촬영물등인지 판단하기 어려울 때 방송미디어통신심의위원회에 심의를 요청할 수 있는지(부가통신사업자)
 */
@ModuleApi
public record LegalNotices(boolean provider, @Nullable ProviderAnswersConflict providerAnswersConflict,
        boolean childProtectionReporter, boolean sensitive,
        boolean communicationsSecrecyBasis,
        boolean damageGuaranteeDuty, boolean cisoDuty, boolean preventiveMeasureDuty, boolean illegalFilmingReview) {

    /**
     * 답으로 만든다.
     *
     * @param profile
     *            지금의 답
     */
    public static LegalNotices of(SiteLegalProfile profile) {
        return new LegalNotices(profile.informationServiceProvider(), profile.providerAnswersConflict(),
                profile.childProtectionReporter(), profile.sensitive(),
                profile.communicationsSecrecyBasis(), profile.damageGuaranteeDuty(), profile.cisoReportDuty(),
                profile.preventiveMeasureDuty(), profile.illegalFilmingReview());
    }
}
