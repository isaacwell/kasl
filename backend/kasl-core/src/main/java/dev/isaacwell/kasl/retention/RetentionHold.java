package dev.isaacwell.kasl.retention;

import dev.isaacwell.kasl.i18n.KstTime;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * 자동 삭제 보류 하나 ({@code kasl.retention_hold}).
 *
 * @param id
 *            보류의 id
 * @param targetType
 *            대상의 종류({@link RetentionHoldType#type})
 * @param targetId
 *            대상의 id. 접속 로그 보전({@link RetentionHoldOperations#ACCESS_LOG_TYPE})은 0
 * @param periodFrom
 *            회원 보류에서 그 회원이 쓴 것을 함께 보류하는 기간의 시작(한국 시간 날짜, 포함). 없으면 처음부터
 * @param periodTo
 *            기간의 끝(포함). 없으면 끝없이
 * @param basis
 *            근거(영장·법원 명령, 법령상 보존 의무, 기타). 앞의 둘은 보류를 걸 때 대상의 사본을 뜬다
 * @param reason
 *            까닭
 * @param reference
 *            근거 문서의 번호(공문 번호, 영장 번호 등). 없으면 {@code null}
 * @param expiresOn
 *            보류가 끝나는 날(한국 시간, 이날까지 보류한다)
 * @param createdBy
 *            등록한 관리자의 id
 * @param createdByName
 *            등록한 관리자의 그때 이름
 * @param createdAt
 *            등록한 시각
 * @param extendedAt
 *            마지막으로 만료일을 바꾼 시각
 * @param releasedAt
 *            만료 전에 해제한 시각
 * @param releasedByName
 *            해제한 관리자의 그때 이름
 * @param version
 *            동시 수정을 막는 값
 * @param legal
 *            근거의 세부(사유 유형, 근거 법령, 발부일, 비밀유지, 영장에 포함된 동의 항목)
 * @param notice
 *            본인 통지의 기록
 * @param logScope
 *            접속 로그 보전의 범위. 다른 종류는 {@code null}
 * @param investigation
 *            수사기관과 맞춘 것과 운영자의 선택(영장·법원 명령, 법령상 보존 의무)
 */
public record RetentionHold(long id, String targetType, long targetId, @Nullable LocalDate periodFrom,
        @Nullable LocalDate periodTo, RetentionHoldBasis basis, String reason, @Nullable String reference,
        LocalDate expiresOn,
        @Nullable Long createdBy, String createdByName, Instant createdAt, @Nullable Instant extendedAt,
        @Nullable Instant releasedAt, @Nullable String releasedByName, long version, Legal legal, Notice notice,
        @Nullable LogScope logScope, Investigation investigation, AgencyNotice agencyNotice) {

    /**
     * 그날(한국 시간)에 보류가 살아 있는지: 해제하지 않았고 만료일이 지나지 않았다.
     */
    public boolean activeOn(LocalDate today) {
        return releasedAt == null && !expiresOn.isBefore(today);
    }

    /**
     * 그 날짜가 회원 보류의 기간 안인지. 기간을 두지 않았으면 늘 참이다.
     */
    public boolean coversDate(LocalDate date) {
        return (periodFrom == null || !date.isBefore(periodFrom)) && (periodTo == null || !date.isAfter(periodTo));
    }

    /**
     * 그 시각에 쓴 것이 회원 보류가 덮는 것인지: 기간(한국 날짜) 안이고 보류를 등록한 시각 이전이다. 보류는 등록 뒤에 쓴 것을 덮지 않는다(그 뒤의 자료는 새 보류로 건다).
     */
    public boolean coversWritten(Instant writtenAt) {
        return coversDate(KstTime.toDate(writtenAt)) && !writtenAt.isAfter(createdAt);
    }

    /**
     * 본인 통지의 기록이 비어 있는지: 비밀유지 요청이 없다고 고른 보류인데 수사기관의 답도, 통지 기록도, 화면에서 보낸 통지도 없다. 목록이 표시한다.
     */
    public boolean noticeMissing() {
        return Boolean.FALSE.equals(legal.secrecy()) && notice.record() == null && notice.sentAt() == null;
    }

    /**
     * 보류가 끝난 뒤에 본인에게 알릴 것으로 정한 보류인지: 비밀유지 요청이 없다고 골랐거나, 법령상 보존 의무의 공개 여부를 "숨김(보전 중만)"이나 "본인에게 알림"으로 골랐다. 이런 보류가 끝나면
     * 본인에게 알리거나 알리지 않은 까닭을 적는다.
     */
    public boolean noticeExpectedAfterEnd() {
        RetentionDisclosure disclosure = investigation.disclosure();
        return Boolean.FALSE.equals(legal.secrecy()) || disclosure == RetentionDisclosure.HIDE_WHILE_HELD
                || disclosure == RetentionDisclosure.NOTIFY;
    }

    /**
     * 끝난(해제·만료) 보류인데 본인에게 알릴 것으로 정했고 통지 기록이 없는지. 점검 알림이 센다.
     */
    public boolean noticeMissingAfterEnd(LocalDate today) {
        return !activeOn(today) && noticeExpectedAfterEnd() && notice.record() == null && notice.sentAt() == null;
    }

    /**
     * 근거의 세부.
     *
     * @param reasonType
     *            근거가 "기타"일 때의 사유 유형. 다른 근거는 {@code null}
     * @param legalBasis
     *            근거 법령("기타" 보류에 적을 수 있다). 없으면 {@code null}
     * @param issuedOn
     *            영장·법원 명령의 발부일. 없으면 {@code null}
     * @param secrecy
     *            비밀유지 요청이 있는지(영장·법원 명령, 법령상 보존 의무). "기타"는 {@code null}
     * @param consentItems
     *            영장·요청서에 포함됐다고 표시한 동의 기반 항목(회원 보류)
     */
    public record Legal(@Nullable RetentionHoldReasonType reasonType, @Nullable String legalBasis,
            @Nullable LocalDate issuedOn, @Nullable Boolean secrecy, Set<RetentionConsentItem> consentItems) {

        /**
         * 근거의 세부를 받는다. 동의 항목은 바뀌지 않는 사본으로 둔다.
         */
        public Legal {
            consentItems = Set.copyOf(consentItems);
        }

        /**
         * 세부가 없는 것.
         */
        public static Legal none() {
            return new Legal(null, null, null, null, Set.of());
        }
    }

    /**
     * 본인 통지의 기록.
     *
     * @param answer
     *            본인에게 알려도 되는지에 대한 수사기관의 답. 없으면 {@code null}
     * @param permitted
     *            "수사기관이 통지해도 된다고 확인함"
     * @param record
     *            통지의 기록(보냈는지, 보내지 않은 까닭). 없으면 {@code null}
     * @param sentAt
     *            화면에서 통지 메일을 보낸 시각. 보내지 않았으면 {@code null}
     * @param sentByName
     *            보낸 관리자의 그때 이름
     */
    public record Notice(@Nullable String answer, boolean permitted, @Nullable String record,
            @Nullable Instant sentAt, @Nullable String sentByName) {

        /**
         * 아무것도 적지 않은 기록.
         */
        public static Notice none() {
            return new Notice(null, false, null, null, null);
        }
    }

    /**
     * 수사기관과 맞춘 것과 운영자의 선택. 영장·법원 명령과 법령상 보존 의무에서 등록할 때 꼭 받는다. "기타"는 모두 비어 있다.
     *
     * @param scope
     *            요청서·영장의 보전 범위("필요한 정보의 범위")
     * @param accessHandling
     *            수사기관이 원하는 열람·탈퇴 요구의 처리 방법
     * @param noticePlan
     *            수사기관이 본인에게 알릴 예정 시기
     * @param releaseContactRequested
     *            끝나면 알려 달라고 수사기관에 요청했는지
     * @param disclosure
     *            보류를 본인에게 드러낼지(법령상 보존 의무에서 꼭 고른다)
     * @param consentNotice
     *            동의 항목을 보관하는 중의 동의 철회에 제37조 ④의 사유를 알릴지(법령상 보존 의무에서 동의 항목을 표시했을 때 꼭 고른다)
     * @param choiceReason
     *            위 선택의 까닭
     */
    public record Investigation(@Nullable String scope, @Nullable String accessHandling, @Nullable String noticePlan,
            boolean releaseContactRequested, @Nullable RetentionDisclosure disclosure,
            @Nullable RetentionConsentNotice consentNotice, @Nullable String choiceReason) {

        /**
         * 아무것도 적지 않은 것(근거가 "기타"인 보류).
         */
        public static Investigation none() {
            return new Investigation(null, null, null, false, null, null, null);
        }
    }

    /**
     * 보전조치의 결과를 수사기관에 통보한 기록. 형사소송법 제215조의2 ⑤에 따라 보전요청을 받으면 보전조치(보류를 걸 때 뜬 사본)를 즉시 취한 뒤 그 결과를 검사나 사법경찰관에게 통보한다. 근거가 법령상
     * 보존 의무인 보류에만 적는다.
     *
     * @param notifiedOn
     *            통보한 날(한국 시간). 적지 않았으면 {@code null}
     * @param note
     *            통보 방법과 받은 기관 같은 짧은 메모. 없으면 {@code null}
     */
    public record AgencyNotice(@Nullable LocalDate notifiedOn, @Nullable String note) {

        /**
         * 아무것도 적지 않은 기록.
         */
        public static AgencyNotice none() {
            return new AgencyNotice(null, null);
        }
    }

    /**
     * 접속 로그 보전의 범위.
     *
     * @param from
     *            이 시각부터(포함)
     * @param to
     *            이 시각 전까지(제외)
     * @param ip
     *            방문자 IP. 없으면 그 기간의 모든 줄
     */
    public record LogScope(Instant from, Instant to, @Nullable String ip) {
    }
}
