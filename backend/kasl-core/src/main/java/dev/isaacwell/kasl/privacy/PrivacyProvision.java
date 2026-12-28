package dev.isaacwell.kasl.privacy;

import dev.isaacwell.kasl.core.ModuleApi;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * 제공 기록·대장의 한 행 (개인정보 보호법 제17조·제18조, 시행령 제15조, 표준지침 별지 제6호). 열은 {@code kasl.privacy_provision}의 설명을 따른다.
 *
 * @param id
 *            id
 * @param holdId
 *            이어진 자동 삭제 보류
 * @param requestedOn
 *            요청을 받은 날
 * @param requester
 *            요청한 곳
 * @param useType
 *            목적 외 이용인지 제3자 제공인지
 * @param status
 *            제공함·영장 요구·거절
 * @param requestType
 *            수사기관 요청이면 영장·임의제출
 * @param recipientOrg
 *            받은 기관
 * @param recipientContact
 *            받은 기관의 담당자
 * @param purpose
 *            목적
 * @param basisArticle
 *            근거 조문. 제공하지 않은 행(거절·영장 요구)은 {@code null}이다: 제18조 ②의 근거는 제공할 때의 것이라, 없어서 거절한 근거를 적게 하지 않는다
 * @param basisItem
 *            근거의 호: 제17조 ① 2호이면 그 정보를 모은 제15조 ①의 호, 제18조 ②이면 그 항의 호. 다른 조문은 {@code null}
 * @param legalBasisNote
 *            근거 조문(다른 법률의 조문)
 * @param basisJudgement
 *            판단 글(제15조 ① 6호의 정당한 이익, 제17조 ④의 네 고려 사항). 없으면 빈 값
 * @param items
 *            항목과 범위
 * @param providedOn
 *            제공한 날
 * @param periodNote
 *            주기·기간
 * @param form
 *            제공 형태
 * @param limitationRequest
 *            받는 자에게 요청한 제한·안전 조치
 * @param scopes
 *            대상 구역. 등록 순서
 * @param seriesOf
 *            정기 제공이면 첫 회차의 id(첫 회차 자신은 {@code null})
 * @param recipientId
 *            제공받는 자 목록에서 적은 회차이면 그 항목의 id. 받는 자·목적·항목·근거는 그때의 값을 복사해 둔다. 목록 항목이 파기되면 {@code null}
 * @param recipientRevision
 *            복사한 목록 항목의 버전
 * @param visibility
 *            본인 열람에서 보일지
 * @param hiddenBasis
 *            숨기는 법적 근거
 * @param choiceReason
 *            고른 까닭
 * @param createdByName
 *            적은 관리자
 * @param createdAt
 *            적은 시각
 * @param updatedByName
 *            고친 관리자
 * @param updatedAt
 *            고친 시각
 * @param version
 *            버전
 */
@ModuleApi
public record PrivacyProvision(long id, @Nullable Long holdId, @Nullable LocalDate requestedOn,
        @Nullable String requester, UseType useType, ProvisionStatus status, @Nullable RequestType requestType,
        String recipientOrg, @Nullable String recipientContact, String purpose,
        @Nullable BasisArticle basisArticle, @Nullable Integer basisItem, @Nullable String legalBasisNote,
        Map<String, String> basisJudgement, String items, @Nullable LocalDate providedOn,
        @Nullable String periodNote, @Nullable String form, @Nullable String limitationRequest,
        List<Scope> scopes, @Nullable Long seriesOf, @Nullable Long recipientId, @Nullable Integer recipientRevision,
        @Nullable Visibility visibility,
        @Nullable String hiddenBasis, @Nullable String choiceReason, String createdByName, Instant createdAt,
        @Nullable String updatedByName, @Nullable Instant updatedAt,
        long version) {

    /**
     * 목록을 고칠 수 없게 복사한다.
     */
    public PrivacyProvision {
        scopes = List.copyOf(scopes);
        basisJudgement = Map.copyOf(basisJudgement);
    }

    /** 대상 구역만 바꾼 행(저장소가 구역을 따로 읽어 붙인다). */
    public PrivacyProvision withScopes(List<Scope> replaced) {
        return new PrivacyProvision(id, holdId, requestedOn, requester, useType, status, requestType,
                recipientOrg, recipientContact, purpose, basisArticle, basisItem, legalBasisNote, basisJudgement, items,
                providedOn, periodNote, form, limitationRequest, replaced, seriesOf, recipientId, recipientRevision,
                visibility, hiddenBasis, choiceReason, createdByName, createdAt, updatedByName, updatedAt, version);
    }

    /** 제공한 행의 근거 조문. 제공한 행에는 늘 있다(표의 제약). */
    public BasisArticle providedBasis() {
        return Objects.requireNonNull(basisArticle, "제공하지 않은 행에서 근거 조문을 읽었습니다. 제공한 행에서만 호출하세요");
    }

    /** 사이트 기록 밖의 사람 구역이 있는지(열람 요구 처리에서 원본 명단을 확인해야 한다). */
    public boolean hasUnlisted() {
        return scopes.stream()
                .anyMatch(scope -> scope.method() == ScopeMethod.UNLISTED);
    }

    /** 대상을 고르는 방법. */
    public enum ScopeMethod {

        /** 고른 사람: 찾기로 고른 기록. */
        PICKED,

        /** 묶음: 종류의 조건과 기준일로 만든 고정 명단. */
        GROUP,

        /** 사이트 기록 밖의 사람: 누구인지와 원본 명단이 있는 곳만(이름·연락처는 받지 않는다). */
        UNLISTED
    }

    /**
     * 대상 구역 하나.
     *
     * @param id
     *            구역 id
     * @param method
     *            고르는 방법
     * @param subjectType
     *            정보주체 종류(사이트 기록 밖의 사람은 {@code null})
     * @param condition
     *            묶음의 조건 값(다른 방법은 빈 값)
     * @param conditionSummary
     *            묶음의 사람이 읽는 요약(등록 때의 글)
     * @param asOf
     *            묶음 명단의 기준일
     * @param description
     *            사이트 기록 밖의 사람: 누구인지
     * @param sourceLocation
     *            사이트 기록 밖의 사람: 원본 명단이 있는 곳
     * @param countAtRecord
     *            등록(다시 만든) 때의 인원. 사이트 기록 밖의 사람은 대략의 인원(없으면 {@code null})
     * @param countNow
     *            지금 이어진 인원(원천이 파기된 연결은 지워진다). 사이트 기록 밖의 사람은 0
     * @param subjectRefs
     *            고른 사람의 참조(고른 사람 구역만, 지금 남은 것). 묶음 명단은 싣지 않는다
     */
    public record Scope(long id, ScopeMethod method, @Nullable String subjectType, Map<String, String> condition,
            @Nullable String conditionSummary, @Nullable LocalDate asOf, @Nullable String description,
            @Nullable String sourceLocation, @Nullable Integer countAtRecord, int countNow, List<String> subjectRefs) {

        /** 고칠 수 없게 복사한다. */
        public Scope {
            condition = Map.copyOf(condition);
            subjectRefs = List.copyOf(subjectRefs);
        }
    }

    /** 이용·제공의 구분. */
    public enum UseType {

        /** 목적 외 이용(처리자 안에서 다른 목적으로 씀). */
        PURPOSE_OUT_USE,

        /** 제3자 제공. */
        THIRD_PARTY
    }

    /** 요청마다 가능 여부를 확인해 남긴 처리(표준지침 제59조). */
    public enum ProvisionStatus {

        /** 제공(이용)했다. */
        PROVIDED,

        /** 수사기관의 임의제출 요청에 영장을 요구했다(아직 주지 않았다). 다른 요청에는 쓰지 않는다. */
        WARRANT_REQUESTED,

        /** 거절했다. */
        REFUSED
    }

    /** 수사기관 요청의 종류. */
    public enum RequestType {

        /** 영장. */
        WARRANT,

        /** 임의제출. 근거 조문이 꼭 있다. */
        VOLUNTARY
    }

    /** 본인 열람에서 보일지. */
    public enum Visibility {

        /** 보인다. */
        SHOWN,

        /** 숨긴다. 법적 근거가 꼭 있다. */
        HIDDEN
    }
}
