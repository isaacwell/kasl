package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.policy.PolicyAnswer;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.policy.TermsAudience;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * 초안 작성 도우미의 질문 ({@link PolicyQuestions}): 이 사이트의 이 문서에 해당하는 질문과 사이트에 저장한 답, 다시 묻지 않는 이미 정한 값.
 *
 * @param kind
 *            문서의 종류
 * @param questions
 *            질문(화면에 보일 차례). 이 사이트의 초안에 그 자리가 없으면 빠진다
 * @param known
 *            다른 곳에서 정한 값(사이트 설정, 설정 파일). 다시 묻지 않고 보인다
 * @param planAgency
 *            내부 관리계획의 "홈페이지 운영을 외부에 맡겼는지"({@code plan-agency})에 저장한 답. 처리방침의 도우미에는 그 질문이 없어 따로 보낸다: 수탁자가 없다는 답과 어긋나면 두
 *            문서의 화면이 모두 알린다. 답하지 않았으면 {@code null}
 * @param version
 *            읽은 값의 표시. 저장할 때 그대로 돌려준다
 * @param updatedAt
 *            이 문서의 질문에 답을 마지막으로 저장한 시각(다른 문서와 함께 쓰는 질문의 답도 센다). 답한 적이 없으면 {@code null}
 */
public record PolicyQuestionsView(PolicyKind kind, List<PolicyQuestion> questions, PolicyKnownValues known,
        @Nullable String planAgency, long version,
        @Nullable Instant updatedAt) {

    /** 목록을 고칠 수 없게 복사한다. */
    public PolicyQuestionsView {
        questions = List.copyOf(questions);
    }

    /**
     * 질문 하나. 문구(제목, 묻는 이유, 칸·선택지 이름, 바뀐 내용)는 화면의 문구 사전에 질문·칸 이름으로 있다.
     *
     * @param id
     *            질문 이름(바뀌지 않는다)
     * @param rev
     *            질문의 버전. 답의 뜻이 바뀌는 변경에서만 오른다
     * @param lawGap
     *            법령에 정해진 기준이 없어 사이트가 정하는 질문인지. 답할 때 사유를 꼭 적는다
     * @param fields
     *            입력 칸(화면에 보일 차례)
     * @param state
     *            답의 상태: "unanswered"(답하지 않음), "incomplete"(일부만 답함. 빈 필수 칸은 초안에 작성할 자리로 남는다), "answered"(모두 답함),
     *            "confirm"(질문이 바뀌어 확인 필요. 확인하기 전에는 초안에 쓰지 않는다)
     * @param changes
     *            확인 필요이면 그 뒤에 바뀐 질문의 버전들(화면이 버전마다의 바뀐 내용을 보인다). 아니면 빈 목록
     * @param added
     *            답을 마지막으로 저장한 뒤에 새로 생긴 질문인지
     * @param kinds
     *            이 질문을 함께 쓰는 문서의 종류(둘 이상이면 공유 질문: 답 하나를 함께 쓴다)
     * @param derivedFrom
     *            이 질문의 답을 미리 채우는 다른 문서의 질문 이름(아동용 안내의 파생 질문). 없으면 {@code null}
     * @param derivedAnswer
     *            그 질문의 지금 답(초안에 쓰는 답일 때만). 이 질문에 답하지 않았으면 화면이 이 답으로 미리 채우고 쉬운 말로 고쳐 쓰게 한다
     * @param answer
     *            저장한 답. 없으면 {@code null}
     * @param examples
     *            되풀이 목록을 업체 예시로 채우는 목록. 관리자가 누를 때만 채우고 답이 아니다. 없으면 빈 목록
     */
    public record PolicyQuestion(String id, int rev, boolean lawGap, List<PolicyField> fields,
            String state, List<Integer> changes, boolean added, List<PolicyKind> kinds, @Nullable String derivedFrom,
            @Nullable PolicyAnswer derivedAnswer, @Nullable PolicyAnswer answer,
            List<PolicyVendorExamples> examples) {

        /** 목록을 고칠 수 없게 복사한다. */
        public PolicyQuestion {
            fields = List.copyOf(fields);
            changes = List.copyOf(changes);
            kinds = List.copyOf(kinds);
            examples = List.copyOf(examples);
        }
    }

    /**
     * 되풀이 목록 하나를 채우는 업체 예시들.
     *
     * @param field
     *            채우는 목록의 칸 이름
     * @param maxRows
     *            그 목록에 적을 수 있는 행의 수
     * @param items
     *            예시들
     */
    public record PolicyVendorExamples(String field, int maxRows, List<PolicyVendorExample> items) {

        /** 목록을 고칠 수 없게 복사한다. */
        public PolicyVendorExamples {
            items = List.copyOf(items);
        }
    }

    /**
     * 업체 예시 하나: 업체가 공개한 문서에서 확인한 사실로 채우는 한 행.
     *
     * @param id
     *            예시 이름(그 목록에서 하나)
     * @param vendor
     *            업체 이름. 예시 목록이 보이기 전에 어느 업체의 예시가 있는지 알릴 때 쓴다
     * @param label
     *            선택하는 자리에 보일 이름
     * @param cells
     *            채우는 칸(이름마다의 값). 이 화면에 없는 칸(영어를 켜지 않은 사이트의 영어 칸)은 화면이 뺀다
     * @param notes
     *            관리자가 직접 적거나 확인할 칸과, 그 값을 어디에서 보는지
     * @param choice
     *            저장소의 위치처럼 이 예시를 선택한 뒤 더 고르는 것. 없으면 {@code null}
     * @param sources
     *            근거로 본 업체의 공개 문서 주소
     * @param checkedOn
     *            그 문서를 확인한 날
     */
    public record PolicyVendorExample(String id, String vendor, String label, Map<String, String> cells,
            List<PolicyExampleNote> notes, @Nullable PolicyExampleChoice choice, List<String> sources,
            LocalDate checkedOn) {

        /** 목록을 고칠 수 없게 복사한다. */
        public PolicyVendorExample {
            cells = Map.copyOf(cells);
            notes = List.copyOf(notes);
            sources = List.copyOf(sources);
        }
    }

    /**
     * 예시로 채운 행에서 관리자가 볼 칸 하나.
     *
     * @param column
     *            칸 이름
     * @param text
     *            무엇을 적고 어디에서 보는지
     */
    public record PolicyExampleNote(String column, String text) {
    }

    /**
     * 예시를 선택한 뒤 더 고르는 것. 고른 값에 따라 채우는 칸이 다르다.
     *
     * @param label
     *            고르는 칸의 이름
     * @param help
     *            어느 것을 고르는지 알리는 글
     * @param options
     *            선택지들
     */
    public record PolicyExampleChoice(String label, String help, List<PolicyExampleOption> options) {

        /** 목록을 고칠 수 없게 복사한다. */
        public PolicyExampleChoice {
            options = List.copyOf(options);
        }
    }

    /**
     * 더 고르는 것의 선택지 하나.
     *
     * @param id
     *            선택지 이름(그 예시에서 하나)
     * @param label
     *            보일 이름
     * @param cells
     *            예시의 값에 더해 채우는 칸 이름과 값
     */
    public record PolicyExampleOption(String id, String label, Map<String, String> cells) {

        /** 목록을 고칠 수 없게 복사한다. */
        public PolicyExampleOption {
            cells = Map.copyOf(cells);
        }
    }

    /**
     * 입력 칸 하나. 선택지 {@code other}("그 밖에(직접 입력)")를 고르면 {@code <칸>-other} 글 칸(200자)이 함께 나타난다.
     *
     * @param id
     *            칸 이름(질문 안에서 하나, 오류의 칸 이름은 {@code answers.<질문>.<칸>})
     * @param kind
     *            종류: {@code text}(한 줄 글), {@code choice}(라디오), {@code checks}(체크박스 목록), {@code select}(선택 상자),
     *            {@code rows}(되풀이 목록)
     * @param options
     *            선택지 이름(차례대로). 선택지가 없는 종류는 빈 목록
     * @param required
     *            보일 때 꼭 답해야 하는지. 비어도 저장은 되고 초안에 작성할 자리로 남는다("일부만 답함")
     * @param showWhen
     *            이 칸이 보이는 조건. 없으면 늘 보인다. 숨은 칸의 값은 저장하지 않는다
     * @param max
     *            글의 최대 길이. 쓰지 않는 종류는 0
     * @param columns
     *            {@code rows}의 칸들. 아니면 빈 목록
     */
    public record PolicyField(String id, String kind, List<String> options, boolean required,
            @Nullable PolicyShowWhen showWhen, int max, List<PolicyFieldColumn> columns) {

        /** 목록을 고칠 수 없게 복사한다. */
        public PolicyField {
            options = List.copyOf(options);
            columns = List.copyOf(columns);
        }
    }

    /**
     * 되풀이 목록({@code rows})의 칸 하나.
     *
     * @param id
     *            칸 이름(오류의 칸 이름은 {@code answers.<질문>.<목록>[<행>].<칸>})
     * @param kind
     *            {@code text}, {@code url}, {@code trustee}, {@code choice}(라디오), {@code select}(선택 상자)
     * @param options
     *            {@code choice}·{@code select}의 선택지
     * @param required
     *            보이는 행마다 꼭 적어야 하는지
     * @param max
     *            글의 최대 길이
     * @param showWhen
     *            이 칸이 보이는 조건(같은 행의 칸). 없으면 늘 보인다. 숨은 칸의 값은 저장하지 않는다. 값에 빈 글이 있으면 그 칸을 적지 않은 것을 뜻한다
     * @param alsoWhen
     *            {@code showWhen}과 함께 맞아야 하는 둘째 조건. 없으면 {@code null}
     * @param auto
     *            이 칸을 비워 두면 문서에 적히는 문장. 화면은 이 문장을 보이고 관리자가 고칠 때만 입력란을 연다. 그런 칸이 아니면 {@code null}
     */
    public record PolicyFieldColumn(String id, String kind, List<String> options, boolean required, int max,
            @Nullable PolicyShowWhen showWhen, @Nullable PolicyShowWhen alsoWhen, @Nullable String auto) {

        /** 목록을 고칠 수 없게 복사한다. */
        public PolicyFieldColumn {
            options = List.copyOf(options);
        }
    }

    /**
     * 칸이 보이는 조건: 같은 질문(또는 다른 질문)의 칸이 이 값들 가운데 하나일 때(여러 개 고르는 칸은 하나라도 골랐을 때).
     *
     * @param question
     *            다른 질문의 칸이면 그 질문 이름. 같은 질문이면 {@code null}
     * @param field
     *            칸 이름
     * @param values
     *            값들
     * @param negate
     *            값들 가운데 하나가 <b>아닐</b> 때(답하지 않았을 때 포함) 보인다
     */
    public record PolicyShowWhen(@Nullable String question, String field, List<String> values, boolean negate) {

        /** 목록을 고칠 수 없게 복사한다. */
        public PolicyShowWhen {
            values = List.copyOf(values);
        }
    }

    /**
     * 다시 묻지 않는 값. 없으면 {@code null}(초안에 작성할 자리로 남는다).
     *
     * @param processorName
     *            개인정보처리자의 이름(사이트 설정)
     * @param officer
     *            개인정보 보호책임자의 성명과 직위(사이트 설정). 직위를 적지 않았으면 성명만, 성명이 없으면 담당부서의 이름. 모두 없으면 {@code null}
     * @param officerTitleMissing
     *            성명은 있는데 직위를 적지 않았는지
     * @param accessRequest
     *            열람 청구 접수 부서의 이름(사이트 설정). 보호책임자(담당부서)의 연락처로 함께 받으면 {@code null}(빠진 것이 아니다)
     * @param accessContactMissing
     *            열람 청구 접수 부서는 있는데 그 연락처를 적지 않았는지. 비어도 초안은 만들어진다(부서 이름만 적힌다)
     * @param backupDays
     *            백업 보관 날수(설정 파일 {@code kasl.legal.backup-retention-days})
     * @param privacyRecords
     *            정보주체 요구·유출 통지·제공 기록의 보관 기간(ISO 8601, 설정 파일)
     * @param reportRecords
     *            신고 기록의 보관 기간(ISO 8601, 설정 파일. 신고 모듈이 없으면 {@code null})
     * @param accessLogDays
     *            방문자 접속 로그의 보관 날수(설정 파일)
     * @param aiProvider
     *            AI 공급자의 설정 이름({@code kasl.ai.provider}). AI 모듈이 없으면 {@code null}이고 아래 세 값도 보이지 않는다. 읽는 사람이 모르는 값이라 화면에
     *            적지 않는다
     * @param aiRecipient
     *            AI 서비스 제공 업체의 법인 이름(설정 파일 {@code kasl.ai.transfer.recipient}). 적지 않았으면 {@code null}
     * @param aiTraining
     *            AI 서비스 제공 업체가 입력을 학습에 쓰는지(설정 파일 {@code kasl.ai.transfer.training}: {@code used}·{@code not-used})
     * @param aiRetention
     *            AI 서비스 제공 업체의 입력 보존 기간(설정 파일 {@code kasl.ai.transfer.retention}, 사이트가 적은 글)
     * @param trustees
     *            시스템이 아는 수탁자(AI 서비스 제공 업체, 본인확인 업체). 재수탁자 질문이 수탁자 질문에 적은 업체와 함께 고르게 한다. 없으면 빈 목록
     * @param terms
     *            이용약관 초안이 채우는 값. 이용약관을 만들 수 없는 사이트는 {@code null}
     * @param plan
     *            내부 관리계획 초안이 채우는 값. 다른 문서의 도우미에는 {@code null}
     */
    public record PolicyKnownValues(@Nullable String processorName, @Nullable String officer,
            boolean officerTitleMissing, @Nullable String accessRequest, boolean accessContactMissing,
            @Nullable String backupDays, @Nullable String privacyRecords, @Nullable String reportRecords,
            @Nullable String accessLogDays, @Nullable String aiProvider, @Nullable String aiRecipient,
            @Nullable String aiTraining,
            @Nullable String aiRetention, List<PolicyKnownTrustee> trustees,
            @Nullable TermsValues terms, @Nullable PlanValues plan) {
    }

    /**
     * 내부 관리계획 초안이 설정에서 채우는 값.
     *
     * @param adminAccounts
     *            쓰는 중인 관리자 계정의 수. 초안에는 적지 않고, 혼자 운영하는지 답할 때 보인다
     * @param sessionIdleTimeout
     *            업무 처리가 없으면 관리자를 자동으로 로그아웃시키는 시간(ISO 8601, 설정 파일)
     * @param domesticOnly
     *            "관리자 접속은 국내 IP만" 설정을 켰는지. 알 수 없으면 {@code null}
     * @param allowOnly
     *            관리자 화면의 전용 허용 IP 목록을 쓰는지. 알 수 없으면 {@code null}
     * @param workHours
     *            운영 주체의 근무 시간(글). 알 수 없으면 {@code null}
     * @param trainingInterval
     *            개인정보취급자의 정기 교육 주기({@code YEARLY}·{@code HALF_YEARLY}). 알 수 없으면 {@code null}
     * @param trainingStart
     *            새 관리자의 첫 교육 시기({@code BEFORE_ACCESS}·{@code WITHIN_7_DAYS}·{@code WITHIN_30_DAYS}). 알 수 없으면
     *            {@code null}
     * @param trainingMethods
     *            교육 방법({@code ONLINE}·{@code HANDOUT}·{@code IN_PERSON}·{@code EXTERNAL}). 알 수 없으면 빈 목록
     * @param incidentReport
     *            침해사고(해킹 등)를 신고할 의무가 있는지(운영 주체의 법적 성격). 알 수 없으면 {@code null}
     * @param incidentReportReason
     *            신고 대상이 아닌 사유. 신고 대상이면 {@code null}
     */
    public record PlanValues(int adminAccounts, @Nullable String sessionIdleTimeout, @Nullable Boolean domesticOnly,
            @Nullable Boolean allowOnly, @Nullable String workHours, @Nullable String trainingInterval,
            @Nullable String trainingStart, List<String> trainingMethods, @Nullable Boolean incidentReport,
            @Nullable String incidentReportReason) {
    }

    /**
     * 시스템이 아는 수탁자.
     *
     * @param name
     *            업체 이름
     * @param question
     *            수탁자인지를 정하는 질문(고르는 칸 {@code choice}). 늘 수탁자면 {@code null}
     * @param unless
     *            그 질문의 답이 이 값이면 수탁자가 아니다. 늘 수탁자면 {@code null}
     */
    public record PolicyKnownTrustee(String name, @Nullable String question, @Nullable String unless) {
    }

    /**
     * 이용약관 초안이 설정에서 채우는 값.
     *
     * @param siteName
     *            사이트 이름(사이트 설정). 정하지 않았으면 {@code null}
     * @param signupMode
     *            가입 방식(설정 파일): {@code open}, {@code approval}, {@code invite}, {@code closed}. 회원 모듈이 없으면
     *            {@code null}이고, 아래의 회원 값도 없다
     * @param under14
     *            만 14세 미만 가입(설정 파일): {@code block}(받지 않음), {@code guardian-consent}(법정대리인의 동의로 받음)
     * @param approvalRetention
     *            승인을 기다리는 가입 신청의 보관 기간(ISO 8601, 설정 파일). 승인제일 때만 있다
     * @param dormantPurge
     *            장기 미이용 계정을 삭제하기까지의 기간(ISO 8601, 설정 파일). 삭제하지 않으면 {@code off}
     * @param comments
     *            회원이 댓글을 쓰는 사이트인지
     * @param guestComments
     *            비회원이 댓글을 쓰는 사이트인지
     * @param uploads
     *            회원이 이미지를 올리는 사이트인지
     * @param audience
     *            약관이 누구에게 적용되는지
     * @param sales
     *            판매의 값. 물건이나 유료 서비스를 팔지 않으면 {@code null}
     */
    public record TermsValues(@Nullable String siteName, @Nullable String signupMode, @Nullable String under14,
            @Nullable String approvalRetention, @Nullable String dormantPurge, boolean comments,
            boolean guestComments, boolean uploads, TermsAudience audience,
            @Nullable SalesValues sales) {
    }

    /**
     * 문서의 초안이 채우는 판매의 값.
     *
     * @param kinds
     *            파는 것(설정 파일): {@code goods}, {@code digital}, {@code service}
     * @param buyers
     *            주문할 수 있는 사람(설정 파일): {@code members}, {@code anyone}
     * @param recurring
     *            정기 결제(설정 파일): {@code none}, {@code prorated-refund}, {@code period-end-or-refund}
     * @param escrow
     *            구매안전서비스(사업자 정보): {@code deposit}, {@code insurance}, {@code not-applicable}, {@code unset}. 배송하는 물건을
     *            팔지 않으면 {@code null}
     * @param contact
     *            구매자의 문의를 받는 연락처(사업자 정보). 사업자 정보를 다 적지 않았으면 {@code null}
     */
    public record SalesValues(List<String> kinds, String buyers, String recurring, @Nullable String escrow,
            @Nullable String contact) {

        /** 목록을 고칠 수 없게 복사한다. */
        public SalesValues {
            kinds = List.copyOf(kinds);
        }
    }
}
