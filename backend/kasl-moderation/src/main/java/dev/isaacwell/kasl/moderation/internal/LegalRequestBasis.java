package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.moderation.ReportReason;
import java.util.List;

/**
 * 기관 등의 게시물 삭제 요청의 근거. 근거마다 고를 수 있는 요청 내용, 게시자 통지의 규칙, 꼭 받는 칸이 다르다. 불법촬영물 등의 기관 요청은 여기가 아니라 신고
 * 등록({@link Reports#registerAgency})으로 받는다.
 */
public enum LegalRequestBasis {

    /** 공직선거법 제82조의4 ④·⑤: 각급 선거관리위원회(읍·면·동 위원회 제외)의 요청. 지체 없이 따른다. 게시자 통지(⑦). */
    ELECTION(List.of(LegalMeasure.DELETE, LegalMeasure.RESTRICT), AuthorNotice.ALWAYS, false, false, true,
            ReportReason.ILLEGAL_CONTENT),

    /** 공직선거법 제82조의4 ④: 후보자(후보자가 되려는 사람 포함)의 요청(규칙 별지 제32호의3서식 (가)). 따를 의무가 없다. */
    CANDIDATE(List.of(LegalMeasure.DELETE, LegalMeasure.RESTRICT), AuthorNotice.ALWAYS, true, false, false,
            ReportReason.ILLEGAL_CONTENT),

    /** 정보통신망법 제44조의7 ③·④: 방송미디어통신위원회의 처리 거부·정지·제한 명령. */
    KCC_ORDER(List.of(LegalMeasure.RESTRICT), AuthorNotice.CHOOSE, false, true, false, ReportReason.ILLEGAL_CONTENT),

    /**
     * 방송미디어통신위원회의 설치 및 운영에 관한 법률 제22조 4호·같은 법 시행령 제7조 ②·③, 정보통신에 관한 심의규정 제16조: 방송미디어통신심의위원회의 시정요구.
     */
    KCSC_CORRECTION(List.of(LegalMeasure.DELETE_OR_BLOCK, LegalMeasure.SUSPEND_USER, LegalMeasure.TERMINATE_USER,
            LegalMeasure.YOUTH_LABEL), AuthorNotice.CHOOSE, false, true, false, ReportReason.ILLEGAL_CONTENT),

    /** 개인정보 보호법 제34조의2 ②: 개인정보보호위원회·한국인터넷진흥원(시행령 제40조의2)의 노출된 개인정보 삭제·차단 요청. */
    EXPOSED_DATA(List.of(LegalMeasure.DELETE_OR_BLOCK), AuthorNotice.CHOOSE, false, false, false,
            ReportReason.RIGHTS_INFRINGEMENT),

    /** 저작권법 제133조의2: 문화체육관광부장관의 명령(① 경고, 삭제·전송 중단, 접속차단 ② 계정 정지 ④ 게시판 서비스 정지). */
    COPYRIGHT_ORDER(List.of(LegalMeasure.WARNING, LegalMeasure.DELETE_OR_STOP, LegalMeasure.BLOCK_ACCESS,
            LegalMeasure.SUSPEND_ACCOUNT, LegalMeasure.SUSPEND_BOARD), AuthorNotice.CHOOSE, false, false, false,
            ReportReason.RIGHTS_INFRINGEMENT),

    /** 저작권법 제133조의3: 한국저작권보호원의 시정권고. 따를지 고른다. */
    COPYRIGHT_RECOMMENDATION(List.of(LegalMeasure.WARNING, LegalMeasure.DELETE_OR_STOP, LegalMeasure.BLOCK_ACCESS,
            LegalMeasure.SUSPEND_ACCOUNT), AuthorNotice.CHOOSE, true, false, false, ReportReason.RIGHTS_INFRINGEMENT),

    /** 저작권법 제133조의4(2026-02-10 신설): 문화체육관광부장관의 긴급차단 명령. */
    COPYRIGHT_EMERGENCY(List.of(LegalMeasure.BLOCK_ACCESS), AuthorNotice.CHOOSE, false, false, false,
            ReportReason.RIGHTS_INFRINGEMENT),

    /** 저작권법 제103조의3: 문화체육관광부장관의 복제·전송자 정보 제공 명령. 글은 가리지 않는다. */
    COPYRIGHT_INFO_ORDER(List.of(LegalMeasure.PROVIDE_INFO), AuthorNotice.ALWAYS, false, false, false,
            ReportReason.RIGHTS_INFRINGEMENT),

    /** 저작권법 제103조: 권리주장자의 복제·전송 중단 요청(시행규칙 별지 제40호서식). 즉시 중단하고 통보한다. */
    COPYRIGHT_TAKEDOWN(List.of(LegalMeasure.STOP), AuthorNotice.ALWAYS, false, false, false,
            ReportReason.RIGHTS_INFRINGEMENT);

    // List.of로 만든 바뀌지 않는 목록이다
    @SuppressWarnings("ImmutableEnumChecker")
    private final List<LegalMeasure> measures;

    private final AuthorNotice authorNotice;

    private final boolean optional;

    private final boolean opinion;

    private final boolean dueRequired;

    private final ReportReason reason;

    LegalRequestBasis(List<LegalMeasure> measures, AuthorNotice authorNotice, boolean optional, boolean opinion,
            boolean dueRequired, ReportReason reason) {
        this.measures = measures;
        this.authorNotice = authorNotice;
        this.optional = optional;
        this.opinion = opinion;
        this.dueRequired = dueRequired;
        this.reason = reason;
    }

    /** 고를 수 있는 요청 내용. */
    public List<LegalMeasure> measures() {
        return measures;
    }

    /**
     * 게시자 통지의 규칙. 경고와 계정 정지는 근거와 관계없이 늘 알리고(시행령 제72조의3 ④), 막지 않는 요청 내용은 글 때문에 알리지 않는다({@link #noticeFor}).
     */
    public AuthorNotice authorNotice() {
        return authorNotice;
    }

    /**
     * 법이 통지를 정하지 않았지만 화면이 "알림 권장"과 이유를 보이는지 (미리 고르지는 않는다). 긴급차단은 게시자가 차단된 날부터 5일 안에 이의를 제기할 수 있어(저작권법 제133조의4 ③) 알리지
     * 않으면 그 기회를 놓치기 쉽다.
     */
    public boolean noticeRecommended(LegalMeasure measure) {
        return this == COPYRIGHT_EMERGENCY && noticeFor(measure) == AuthorNotice.CHOOSE;
    }

    /**
     * 그 요청 내용일 때의 게시자 통지 규칙. 법이 게시자 통지를 정한 것은 선관위 요청(공직선거법 제82조의4 ⑦), 저작권 계정 정지(제133조의2 ③, 시행령 제72조의3 ④ 서면), 게시중단(제103조
     * ②), 정보 제공(시행령 제44조의4 ④)이다. 경고는 전달 자체가 명령·권고의 내용이다. 그 밖의 명령·권고(제133조의2 ① 2호·3호, 제133조의3 ① 2호·4호, 제133조의4, 제44조의7,
     * 시정요구, 노출된 개인정보)는 법이 정하지 않아(빈틈) 관리자가 기본값 없이 고르고 이유를 적는다. 시정권고의 계정 정지(제133조의3 ① 3호)에 7일 전 통지를 하는 것은 법이 정하지 않은, 법보다
     * 높은 수준이다: 명령(제133조의2 ③)과 같은 절차로 한다.
     */
    public AuthorNotice noticeFor(LegalMeasure measure) {
        if (measure == LegalMeasure.WARNING || measure == LegalMeasure.SUSPEND_ACCOUNT) {
            return AuthorNotice.ALWAYS;
        }
        if (!measure.blocks() && measure != LegalMeasure.PROVIDE_INFO) {
            return AuthorNotice.NONE;
        }
        return authorNotice;
    }

    /** 따를 의무가 없어 "따름/따르지 않음"과 이유를 꼭 받는지(후보자 요청, 보호원 시정권고). */
    public boolean optional() {
        return optional;
    }

    /** 의견제출·의견진술 기회를 받았는지 꼭 받는지(제44조의7 ⑤, 방송미디어통신위원회의 설치 및 운영에 관한 법률 제26조 ②). */
    public boolean opinion() {
        return opinion;
    }

    /** 요청서의 이행기간이 꼭 있는지(선관위 요청: 공직선거관리규칙 제45조의3 ① 4호). */
    public boolean dueRequired() {
        return dueRequired;
    }

    /** 신고 행에 적는 사유. */
    public ReportReason reason() {
        return reason;
    }

    /** 저작권 근거인지. */
    public boolean copyright() {
        return name().startsWith("COPYRIGHT_");
    }

    /** 게시자 통지의 규칙. */
    public enum AuthorNotice {
        /** 법이 통지를 정했다: 늘 알린다. */
        ALWAYS,
        /** 법이 정하지 않았다: 관리자가 "알림/알리지 않음"을 기본값 없이 고르고 이유를 적는다. */
        CHOOSE,
        /** 글을 가리지 않는 요청이라 글 때문에 알리지 않는다. */
        NONE
    }

    /** 요청 내용. */
    public enum LegalMeasure {
        /** 삭제(선관위·후보자 요청). 선관위 요청은 이의신청 기간 동안 가려 두고 그 뒤에 지운다. */
        DELETE(true),
        /** 취급(처리)의 거부·정지·제한. 철회될 때까지 가린다. */
        RESTRICT(true),
        /** 삭제 또는 접속차단(시정요구 1호, 노출된 개인정보). */
        DELETE_OR_BLOCK(true),
        /** 이용정지(시정요구 2호). 시정요구에 적힌 대로 회원 관리에서 한다. */
        SUSPEND_USER(false),
        /** 이용해지(시정요구 2호). */
        TERMINATE_USER(false),
        /** 청소년유해정보 표시 등(시정요구 3호). */
        YOUTH_LABEL(false),
        /** 복제·전송자에 대한 경고(저작권법 제133조의2 ① 1호, 제133조의3 ① 1호). */
        WARNING(false),
        /** 삭제 또는 전송 중단(제133조의2 ① 2호, 제133조의3 ① 2호). */
        DELETE_OR_STOP(true),
        /** 접속차단(제133조의2 ① 3호, 제133조의3 ① 4호, 제133조의4). */
        BLOCK_ACCESS(true),
        /** 계정 정지(제133조의2 ②, 제133조의3 ① 3호). */
        SUSPEND_ACCOUNT(false),
        /** 게시판 서비스 정지(제133조의2 ④). */
        SUSPEND_BOARD(false),
        /** 복제·전송자의 정보 제공(제103조의3). */
        PROVIDE_INFO(false),
        /** 복제·전송의 중단(제103조 ②). */
        STOP(true);

        private final boolean blocks;

        LegalMeasure(boolean blocks) {
            this.blocks = blocks;
        }

        /** 등록할 때 대상 글을 가리는지. */
        public boolean blocks() {
            return blocks;
        }
    }
}
