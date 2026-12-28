package dev.isaacwell.kasl.privacy;

import dev.isaacwell.kasl.core.ModuleApi;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * 정보주체 요구 하나 (개인정보 보호법 제35~38조). 열은 {@code kasl.privacy_request}의 설명을 따른다.
 *
 * @param id
 *            id
 * @param receivedOn
 *            받은 날
 * @param channel
 *            받은 경로
 * @param kinds
 *            요구 종류
 * @param relation
 *            요구한 사람
 * @param requestDetail
 *            무엇을 요구했는지
 * @param identityCheck
 *            본인·대리인 확인 방법
 * @param representativeProof
 *            대리인이면 대리권을 확인한 서류의 종류(본인이면 {@code null})
 * @param representativeProofNote
 *            확인 서류가 "그 밖"이면 그 방법
 * @param subjectRef
 *            정보주체 참조(회원이면 {@code member:<id>})
 * @param requesterName
 *            결과를 알릴 이름(종결하면 비운다)
 * @param requesterContact
 *            결과를 알릴 연락처(같음)
 * @param holdId
 *            이어진 자동 삭제 보류
 * @param dueOn
 *            기한(받은 날 + 10일)
 * @param deferredReason
 *            열람 연기의 사유
 * @param deferredNotifiedOn
 *            연기를 알린 날
 * @param outcome
 *            결과
 * @param refusalBasis
 *            거절·일부 제한의 근거
 * @param refusalNote
 *            근거의 설명
 * @param objectionMethod
 *            이의제기 방법
 * @param actionNote
 *            한 조치
 * @param notifiedOn
 *            결과를 알린 날
 * @param noticeMethod
 *            알린 방법
 * @param closedAt
 *            종결 시각
 * @param createdByName
 *            적은 관리자
 * @param createdAt
 *            적은 시각
 * @param updatedByName
 *            마지막으로 고친 관리자
 * @param updatedAt
 *            마지막으로 고친 시각
 * @param version
 *            버전
 * @param withdrawn
 *            탈퇴한 회원이 남긴 글의 삭제 요구이면 그 처리. 아니면 {@code null}
 * @param unverified
 *            결과가 {@link Outcome#UNVERIFIED}이면 확인을 요청한 기록과 확인되지 않은 까닭. 아니면 {@code null}
 */
@ModuleApi
public record PrivacyRequest(long id, LocalDate receivedOn, Channel channel, List<Kind> kinds, Relation relation,
        @Nullable String requestDetail, @Nullable String identityCheck,
        @Nullable RepresentativeProof representativeProof, @Nullable String representativeProofNote,
        @Nullable String subjectRef,
        @Nullable String requesterName, @Nullable String requesterContact, @Nullable Long holdId, LocalDate dueOn,
        @Nullable String deferredReason, @Nullable LocalDate deferredNotifiedOn, @Nullable Outcome outcome,
        @Nullable RefusalBasis refusalBasis, @Nullable String refusalNote, @Nullable String objectionMethod,
        @Nullable String actionNote, @Nullable LocalDate notifiedOn, @Nullable String noticeMethod,
        @Nullable Instant closedAt, String createdByName, Instant createdAt, @Nullable String updatedByName,
        @Nullable Instant updatedAt, long version, @Nullable WithdrawnRecord withdrawn,
        @Nullable UnverifiedRecord unverified) {

    /**
     * 목록을 고칠 수 없게 복사한다.
     */
    public PrivacyRequest {
        kinds = List.copyOf(kinds);
    }

    /** 보류만 바꾼 요구. 저장된 보류 대신 지금 이 요구를 묶는 보류를 담을 때 쓴다. */
    PrivacyRequest withHoldId(@Nullable Long current) {
        return new PrivacyRequest(id, receivedOn, channel, kinds, relation, requestDetail, identityCheck,
                representativeProof, representativeProofNote, subjectRef, requesterName, requesterContact, current,
                dueOn, deferredReason, deferredNotifiedOn, outcome, refusalBasis, refusalNote, objectionMethod,
                actionNote, notifiedOn, noticeMethod, closedAt, createdByName, createdAt, updatedByName, updatedAt,
                version, withdrawn, unverified);
    }

    /** 종결했는지(결과를 알렸다). */
    public boolean closed() {
        return closedAt != null;
    }

    /** 열람을 연기한 채로 종결하지 않았는지. */
    public boolean deferred() {
        return deferredReason != null && closedAt == null;
    }

    /** 받은 경로 (시행령 제41조 ②). */
    public enum Channel {

        /** 홈페이지(온라인 접수, 회원의 문의 등). */
        ONLINE,

        /** 전자우편. */
        EMAIL,

        /** 전화. */
        PHONE,

        /** 서면(우편·팩스). */
        LETTER,

        /** 방문. */
        VISIT,

        /** 그 밖의 경로. */
        OTHER,

        /** 기록하지 않음. 자동 삭제 보류 화면에서 경로 없이 적은 열람 요구에 쓴다. 접수 화면에서는 고를 수 없다. */
        UNRECORDED
    }

    /** 요구 종류. 전송 요구(제35조의2)와 자동화된 결정(제37조의2)은 "그 밖의 요구"로 받는다. */
    public enum Kind {

        /** 열람(제35조). */
        ACCESS,

        /** 정정(제36조). */
        CORRECTION,

        /** 삭제(제36조). */
        DELETION,

        /** 처리정지(제37조). */
        SUSPENSION,

        /** 동의 철회(제37조). */
        CONSENT_WITHDRAWAL,

        /** 그 밖의 요구. */
        OTHER
    }

    /** 요구한 사람. */
    public enum Relation {

        /** 본인. */
        SELF,

        /** 만 14세 미만 아동의 법정대리인(제38조 ②). */
        LEGAL_REPRESENTATIVE,

        /** 그 밖의 법정대리인(성년후견인 등, 시행령 제45조 ① 1호). */
        OTHER_LEGAL_REPRESENTATIVE,

        /** 위임받은 대리인(제38조 ①, 시행령 제45조 ① 2호·② 위임장). */
        DELEGATE;

        /** 법정대리인인지(확인 서류를 사례마다 고른다). */
        public boolean legalRepresentative() {
            return this == LEGAL_REPRESENTATIVE || this == OTHER_LEGAL_REPRESENTATIVE;
        }

        /** 대리권을 확인한 서류가 결정 전에 있어야 하는지(본인이 아니면). */
        public boolean needsProof() {
            return this != SELF;
        }
    }

    /**
     * 대리인의 대리권을 확인한 서류의 종류 (시행령 제45조 ②). 서류의 원문이나 번호는 남기지 않는다(표준 개인정보 보호지침 제11조 ⑤, 제34조). 위임받은 대리인은 늘
     * {@link #POWER_OF_ATTORNEY}다. 법정대리인은 제45조 ②를 글자대로 읽으면 위임장이지만 법에 따라 대리권을 가져 위임자 서명을 받기 어려울 수 있고 판례·해석이 없어 사례마다 고른다.
     */
    public enum RepresentativeProof {

        /** 위임장(「개인정보 처리 방법에 관한 고시」 별지 제11호서식). */
        POWER_OF_ATTORNEY,

        /** 법정대리인임을 증명하는 서류(가족관계증명서, 후견 등기사항증명서 등). */
        LEGAL_REPRESENTATION_DOCUMENT,

        /** 그 밖의 방법(방법을 적는다). */
        OTHER;

        /** 그 요구한 사람에게 고를 수 있는지. */
        public boolean allowedFor(Relation relation) {
            if (relation == Relation.SELF) {
                return false;
            }
            return relation.legalRepresentative() || this == POWER_OF_ATTORNEY;
        }
    }

    /** 결과. */
    public enum Outcome {

        /** 요구대로 처리했다. */
        DONE,

        /** 일부를 제한했다(열람). */
        PARTIAL,

        /** 거절했다. */
        REFUSED,

        /** 처리하는 정보가 없다. 보류에 이어진 요구에는 고를 수 없다. */
        NO_DATA,

        /** 요구한 사람이 거둬들였다. */
        WITHDRAWN,

        /**
         * 본인(대리인) 확인이 되지 않아 처리하지 못했다. 거절이 아니다: 거절 근거를 쓰지 않고 근거는 시행령 제46조 ①(대리인이면 제45조 ②도)로 정해져 있다. 결정 단계가 아니라
         * {@code PrivacyRequests.closeUnverified}로만 정하고 바로 종결한다.
         */
        UNVERIFIED
    }

    /** 본인(대리인) 확인이 되지 않은 까닭. */
    public enum UnverifiedReason {

        /** 확인을 요청했지만 응답이 없었다. */
        NO_RESPONSE,

        /** 낸 자료로는 확인할 수 없었다(대리인의 위임장을 내지 않은 때 포함). */
        INSUFFICIENT,

        /** 낸 자료가 처리하는 정보와 맞지 않았다. */
        MISMATCH
    }

    /** 확인을 요청한 연락 경로. */
    public enum ContactChannel {

        /** 전화. */
        PHONE,

        /** 문자 메시지. */
        TEXT_MESSAGE,

        /** 전자우편. */
        EMAIL,

        /** 우편. */
        LETTER,

        /** 방문 요청. */
        VISIT,

        /** 그 밖의 경로. */
        OTHER
    }

    /**
     * 본인(대리인) 확인을 요청한 기록 하나. 받은 서류의 사본이나 번호는 남기지 않는다.
     *
     * @param requestedOn
     *            요청한 날
     * @param channel
     *            연락 경로
     * @param method
     *            요청한 확인 방법(200자)
     */
    public record VerificationRequest(LocalDate requestedOn, ContactChannel channel, String method) {
    }

    /**
     * 본인(대리인) 확인이 되지 않아 닫은 요구의 기록.
     *
     * @param reason
     *            확인되지 않은 까닭
     * @param requests
     *            확인을 요청한 기록(요청한 날 순서, 하나 이상)
     */
    public record UnverifiedRecord(UnverifiedReason reason, List<VerificationRequest> requests) {

        /**
         * 목록을 고칠 수 없게 복사한다.
         */
        public UnverifiedRecord {
            requests = List.copyOf(requests);
        }
    }

    /**
     * 거절·일부 제한의 근거. 공공기관 전용 호는 목록에 남기되 늘 고를 수 없다(공공기관은 KASL의 지원 대상이 아니다).
     */
    public enum RefusalBasis {

        /** 제35조 ④ 1호: 법률에 따라 열람이 금지·제한된다. */
        A35_4_1(false),

        /** 제35조 ④ 2호: 다른 사람의 생명·신체를 해하거나 재산·이익을 부당하게 침해할 우려. */
        A35_4_2(false),

        /** 제35조 ④ 3호: 공공기관의 조세·성적·시험·보상금·감사 업무에 중대한 지장. */
        A35_4_3(true),

        /** 제36조 ① 단서: 다른 법령에서 수집 대상으로 명시돼 삭제를 요구할 수 없다. */
        A36_1(false),

        /** 제37조 ② 1호: 법률의 특별한 규정, 법령상 의무 준수에 불가피. */
        A37_2_1(false),

        /** 제37조 ② 2호: 다른 사람의 생명·신체·재산·이익 침해 우려. */
        A37_2_2(false),

        /** 제37조 ② 3호: 공공기관이 다른 법률의 소관 업무를 수행할 수 없다. */
        A37_2_3(true),

        /** 제37조 ② 4호: 계약 이행이 곤란하고 해지 의사를 명확히 밝히지 않았다. */
        A37_2_4(false),

        /** 그 밖의 법적 근거(설명에 조문을 적는다). */
        OTHER_LAW(false),

        /**
         * 탈퇴한 회원이 남긴 글을 지우지 않기로 했다. 까닭은 관리자가 적은 처리 기록이다. 탈퇴 회원 글의 결정({@link WithdrawnChoice#KEEP})만 쓰고 거절 근거 목록에서 고를 수
         * 없다.
         */
        WITHDRAWN_KEPT(false);

        private final boolean publicOnly;

        RefusalBasis(boolean publicOnly) {
            this.publicOnly = publicOnly;
        }

        /** 거절 근거 목록에서 고를 수 있는지. {@link #WITHDRAWN_KEPT}는 탈퇴 회원 글의 결정만 적는다. */
        public boolean selectable() {
            return this != WITHDRAWN_KEPT;
        }

        /** 공공기관만 쓸 수 있는지. */
        public boolean publicOnly() {
            return publicOnly;
        }

        /** 이 근거를 쓸 수 있는 요구 종류. */
        public Set<Kind> kinds() {
            return switch (this) {
                case A35_4_1, A35_4_2, A35_4_3 -> Set.of(Kind.ACCESS);
                case A36_1, WITHDRAWN_KEPT -> Set.of(Kind.DELETION);
                case A37_2_1, A37_2_2, A37_2_3, A37_2_4 -> Set.of(Kind.SUSPENSION, Kind.CONSENT_WITHDRAWAL);
                case OTHER_LAW -> Set.of(Kind.values());
            };
        }
    }

    /**
     * 탈퇴한 회원이 남긴 글의 삭제 요구에서 관리자가 고른 처리. 작성자와의 연결이 남지 않으므로 KASL이 답을 정하지 않고 관리자가 기본값 없이 고른다.
     */
    public enum WithdrawnChoice {

        /** 요청자를 알아볼 수 있는 내용이 있는 글이라 지운다(개인정보 보호법 제36조의 삭제 요구로 처리). */
        IDENTIFIABLE,

        /** 본인임을 확인할 수 없지만 지운다. */
        UNVERIFIED,

        /** 지우지 않는다(까닭과 이의제기 방법을 알린다, 시행령 제43조 ③). */
        KEEP;

        /** 글을 지우는 선택인지. */
        public boolean erases() {
            return this != KEEP;
        }
    }

    /** 지정한 글 하나의 처리 결과. */
    public enum ContentResult {

        /** 지웠다. */
        ERASED,

        /** 처리 중인 신고 때문에 내용을 잠가 뒀다. 신고 처리가 끝나면 지워진다. */
        HELD,

        /** 지우지 않았다. */
        KEPT
    }

    /**
     * 탈퇴한 회원이 남긴 글의 삭제 요구의 처리.
     *
     * @param choice
     *            고른 처리. 결정 전에는 {@code null}
     * @param reason
     *            근거·까닭. 결정 전에는 {@code null}
     * @param contents
     *            지정한 글
     */
    public record WithdrawnRecord(@Nullable WithdrawnChoice choice, @Nullable String reason,
            List<ContentEntry> contents) {

        /**
         * 목록을 고칠 수 없게 복사한다.
         */
        public WithdrawnRecord {
            contents = List.copyOf(contents);
        }
    }

    /**
     * 지정한 글 하나.
     *
     * @param type
     *            콘텐츠 종류
     * @param contentId
     *            글의 id
     * @param result
     *            처리 결과
     */
    public record ContentEntry(String type, long contentId, ContentResult result) {
    }
}
