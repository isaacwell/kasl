package dev.isaacwell.kasl.privacy;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.privacy.PrivacyProvision.Visibility;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * 제공받는 자 목록의 항목 하나 ({@code kasl.privacy_recipient}). 정기·약정 제공을 한 번 적어 두고 처리방침의 "제3자 제공" 절, 회원 동의 항목, 대장의 회차, 본인 열람이 함께
 * 읽는다. 개인정보가 아닌 약정 수준의 사실이다.
 *
 * @param id
 *            id
 * @param revision
 *            버전. 제17조 ② 1~5호의 사항(받는 자, 연락처, 목적, 항목, 보유 기간, 거부에 따른 불이익)이 바뀌면 오른다. 회원 동의 항목의 버전이다
 * @param name
 *            제공받는 자(명칭. "○○ 등"으로 줄이지 않는다)
 * @param contact
 *            제공받는 자의 연락처(동의 근거면 꼭 있다, 표준지침 제7조 ③)
 * @param purpose
 *            제공받는 자의 이용 목적
 * @param items
 *            제공하는 항목
 * @param recipientRetention
 *            제공받는 자의 보유·이용 기간(동의 근거면 꼭 있다, 제17조 ② 4호)
 * @param basisArticle
 *            근거 조문
 * @param basisItem
 *            근거의 호(제17조 ① 2호면 제15조 ①의 호, 제18조 ②면 그 항의 호)
 * @param legalBasisNote
 *            근거 조문(다른 법률의 조문)
 * @param basisJudgement
 *            판단 글(제15조 ① 6호의 정당한 이익, 제17조 ④의 네 고려 사항). 없으면 빈 값
 * @param basisReason
 *            이 근거를 고른 사유
 * @param consentSource
 *            동의 근거면 동의를 받는 곳
 * @param consentOutsideNote
 *            사이트 밖에서 받은 동의면 동의서가 있는 곳
 * @param refusalDisadvantage
 *            동의 근거면 거부에 따른 불이익(없으면 {@code null}, 제17조 ② 5호)
 * @param subjectType
 *            대상 정보주체 종류. 사이트 기록 밖의 사람이면 {@code null}
 * @param delivery
 *            제공 방식(회차마다 적음·계속 제공)
 * @param deliveryReason
 *            제공 방식을 고른 사유
 * @param overseas
 *            국외 제공인지(처리방침의 국외 이전 절에도 적는다)
 * @param visibility
 *            본인 열람에서 보일지
 * @param hiddenBasis
 *            숨기는 법적 근거
 * @param startedOn
 *            시작일
 * @param endedOn
 *            끝난 날. 쓰는 중이면 {@code null}
 * @param endReason
 *            끝낸 사유
 * @param roundCount
 *            이 항목으로 적은 대장의 회차 수
 * @param createdByName
 *            적은 관리자
 * @param createdAt
 *            적은 시각
 * @param updatedByName
 *            고친 관리자
 * @param updatedAt
 *            고친 시각
 * @param version
 *            행의 버전(고칠 때 비교한다)
 */
@ModuleApi
public record ProvisionRecipient(long id, int revision, String name, @Nullable String contact, String purpose,
        String items, @Nullable String recipientRetention, BasisArticle basisArticle, @Nullable Integer basisItem,
        @Nullable String legalBasisNote, Map<String, String> basisJudgement, String basisReason,
        @Nullable ConsentSource consentSource, @Nullable String consentOutsideNote,
        @Nullable String refusalDisadvantage, @Nullable String subjectType, Delivery delivery, String deliveryReason,
        boolean overseas, Visibility visibility, @Nullable String hiddenBasis, LocalDate startedOn,
        @Nullable LocalDate endedOn, @Nullable String endReason, int roundCount, String createdByName,
        Instant createdAt, @Nullable String updatedByName, @Nullable Instant updatedAt, long version) {

    /** 회원 동의 항목 이름의 앞부분. */
    public static final String CONSENT_ITEM_PREFIX = "provision-";

    /** 고칠 수 없게 복사한다. */
    public ProvisionRecipient {
        basisJudgement = Map.copyOf(basisJudgement);
    }

    /** 이 항목의 동의 항목 이름({@code provision-<id>}). */
    public String consentItem() {
        return CONSENT_ITEM_PREFIX + id;
    }

    /** 버전의 동의 항목 버전 이름({@code r<버전>}). */
    public static String consentVersion(int revision) {
        return "r" + revision;
    }

    /** 지금 버전의 동의 항목 버전 이름. */
    public String consentVersion() {
        return consentVersion(revision);
    }

    /** 끝내지 않았는지. */
    public boolean active() {
        return endedOn == null;
    }

    /** 동의를 이 사이트의 정보주체 종류(회원 가입·내 정보)에서 받는지. */
    public boolean siteConsent() {
        return basisArticle == BasisArticle.A17_1_1 && consentSource == ConsentSource.MEMBER_ITEM;
    }

    /** 동의를 받는 곳. */
    public enum ConsentSource {

        /** 이 사이트의 회원 가입·내 정보에서 받는다(목록이 동의 항목을 만든다). */
        MEMBER_ITEM,

        /** 종이 동의서, 다른 시스템 등 사이트 밖에서 받는다. 동의서가 있는 곳을 적는다. */
        OUTSIDE
    }

    /** 제공 방식 (법이 기록의 정밀도를 정하지 않아 항목마다 기본값 없이 고른다). */
    public enum Delivery {

        /** 한 번에 묶어 넘길 때마다 대장에 회차로 적는다(그날의 명단을 고정한다). */
        PER_ROUND,

        /** 연동처럼 계속 제공한다. 회차를 적지 않고 시작일·끝난 날과 동의 기록이 현황이다. */
        CONTINUOUS
    }
}
