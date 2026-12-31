package dev.isaacwell.kasl.moderation;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 신고 기능의 바깥에서 쓰는 조회와 이름. 신고를 받는 기능(댓글 등)이 "이 글에 처리 중인 신고가 있는지"를 볼 때 쓴다: 신고가 걸린 글을 작성자가 고쳐 증거를 바꾸지 못하게 막고, 작성자가 지울 때 내용을
 * 비우지 않고 잠가 두는 데 쓴다.
 */
public interface ReportLookup {

    /** 신고 처리 메뉴의 키. */
    String MENU = "reports";

    /** 감사 기록에서 신고를 가리키는 대상 종류이자 정보주체 참조의 접두어({@code report:<id>}). */
    String SUBJECT_TYPE = "report";

    /** 신고 접수 주소. 로그인 없이 부른다(CSRF, IP별 횟수 제한). */
    String PUBLIC_PATH = "/api/public/reports";

    /**
     * 처리가 끝나지 않은 신고(접수, 차단: 임시조치·즉시 차단·심의 중)가 있는지.
     *
     * @param targetType
     *            콘텐츠의 종류({@link ReportTarget#type()})
     * @param targetId
     *            글의 id
     */
    boolean hasPendingReport(String targetType, long targetId);

    /**
     * 그 글에 걸린 처리가 끝나지 않은 신고 가운데 가장 최근 것의 id. 없으면 빈 값이다. 고치기를 막는 확인({@link ReportEdits})이 관리자를 신고 상세로 잇는 데 쓴다.
     *
     * @param targetType
     *            콘텐츠의 종류({@link ReportTarget#type()})
     * @param targetId
     *            글의 id
     */
    Optional<Long> pendingReportId(String targetType, long targetId);

    /**
     * 처리가 끝나지 않은 신고 가운데 불법촬영물 등의 신고(접수 사유이거나 관리자가 처리 중에 표시한 것)가 있는지. 이런 글은 제목도 피해일 수 있다: 기능이 가린 글의 제목을 글쓴이 본인에게 보일 때 이
     * 값이 참이면 보이지 않는다.
     *
     * @param targetType
     *            콘텐츠의 종류({@link ReportTarget#type()})
     * @param targetId
     *            글의 id
     */
    boolean hasPendingIllegalFilmingReport(String targetType, long targetId);

    /**
     * 그 종류에서 처리가 끝나지 않은 신고가 걸린 글의 id. 묶어서 지우는 일(글과 함께 지우는 댓글, 자리 행 정리)이 남길 것을 가릴 때 쓴다.
     *
     * @param targetType
     *            콘텐츠의 종류
     */
    Set<Long> pendingTargetIds(String targetType);

    /**
     * 처리가 끝나지 않은 신고의 당사자인 회원의 id: 그 신고를 한 회원과, 신고된 글을 쓴 회원({@link ReportTarget#authorMemberId}). 회원 모듈이 장기 미이용 회원의 자동
     * 파기에서 이 회원들을 건너뛰는 데 쓴다: 파기하면 신고인·게시자와의 연결과 조치를 알릴 주소가 사라진다. 처리가 끝나면 빠진다.
     */
    Set<Long> pendingPartyMemberIds();

    /**
     * 작성자 쪽의 삭제를 알린다. 기능은 <b>관리자 삭제·신고로 인한 삭제가 아닌 모든 삭제</b>(본인 삭제, 탈퇴하며 고른 "내 글 삭제", 글과 함께 지워지는 댓글)에서 내용을 비우기 전에, 지우는
     * 트랜잭션 안에서 부른다.
     *
     * <ul>
     * <li>거짓: 처리 중인 신고가 없다. 기능이 바로 비운다.
     * <li>참: 처리 중인 신고가 있다. <b>내용(본문·첨부·작성자 정보)을 비우지 않고 잠가 둔다</b>: 공개 화면과 작성자 화면에서는 일반 삭제와 똑같이 보이게 하고(응답 코드·모양, 자리 문구,
     * 목록 제외), 관리자에게는 {@link ReportTarget#heldContent}로만 보인다. 신고 처리가 모두 끝나면 신고 기능이 {@link ReportTarget#finishDeletion}을
     * 부르고, 그때 일반 삭제를 마무리한다. 그 전에는 저절로 비우지 않는다.
     * </ul>
     *
     * <p>
     * 참을 돌려줄 때 그 글의 처리 중인 신고에 요청 시각을 적고 버전을 올리며(관리자가 요청을 본 뒤에 처리하게 한다) 감사 기록 {@code report.delete-hold}를 남긴다(내용 없이
     * 대상·신고 id). 여러 번 불러도 결과가 같다(시각과 감사 기록은 처음 한 번). 신고 기능의 행을 잠그므로 <b>기능의 행을 잠그기 전에</b> 부른다(신고 처리와 잠그는 순서를 맞춘다).
     *
     * @param targetType
     *            콘텐츠의 종류
     * @param targetId
     *            글의 id
     * @param cause
     *            지우는 까닭
     * @return 처리 중인 신고가 있어 내용을 잠가 둬야 하면 참
     */
    boolean holdDeletion(String targetType, long targetId, DeletionCause cause);

    /**
     * 그 글을 기관 등의 요청이나 저작권 게시중단으로 가려 두고 있으면 그 근거의 이름(예: {@code ELECTION}, {@code COPYRIGHT_TAKEDOWN}). 기능이 글 자리에 임시조치 문구
     * 대신 근거별 안내(이의신청·재개 요청 방법)를 보이는 데 쓴다. 가려 두지 않았거나 일반 신고로 가렸으면 빈 값이다.
     *
     * @param targetType
     *            콘텐츠의 종류
     * @param targetId
     *            글의 id
     */
    default Optional<String> legalBlockBasis(String targetType, long targetId) {
        return Optional.empty();
    }

    /**
     * 게시자 본인에게 표시해도 되는 조치(최근 것부터). 사이트의 게시자 화면("내 글"의 조치 안내, 조치 내역)은 이것만 사용한다. 저장하지 않고 화면을 만들 때마다 조회한다.
     *
     * <ul>
     * <li>불법촬영물등에 대한 조치는 숨김 처리되었다는 사실만 돌려준다({@link AuthorMeasure#factOnly()}). 진행 중이면 그 한 건만 돌려주고 같은 글의 다른 조치는 돌려주지
     * 않는다.
     * <li>게시자에게 개별 통지를 하지 않기로 한 법적 요청도 근거와 함께 돌려준다({@link AuthorMeasure#notified()}가 거짓이다). 게시물 자리의 안내에도 같은 근거가 표시된다.
     * <li>처리하기 전의 신고와 조치하지 않기로 한 신고는 돌려주지 않는다: 신고가 있었다는 사실만 드러난다.
     * <li>신고 처리 기록이 남아 있는 동안만 조회된다. 보관 기간이 지나면 없어진다.
     * </ul>
     *
     * <p>
     * 요청한 사람이 게시자 본인인지는 부르는 쪽이 확인한다.
     *
     * @param targetType
     *            콘텐츠의 종류
     * @param targetId
     *            글의 id
     */
    default List<AuthorMeasure> authorMeasures(String targetType, long targetId) {
        return List.of();
    }

    /**
     * 사이트의 <b>관리자 화면</b>에 표시할 조치(최근 것부터). 부르는 쪽이 신고 처리 메뉴의 열람 권한({@code reports:VIEW})을 확인한다. 사유가 들어 있으므로 게시자나 방문자에게
     * 보내는 응답에는 사용하지 않는다. 처리하기 전의 신고가 있는지는 {@link #hasPendingReport}로 확인한다.
     *
     * @param targetType
     *            콘텐츠의 종류
     * @param targetId
     *            글의 id
     */
    default List<TargetMeasure> measures(String targetType, long targetId) {
        return List.of();
    }

    /**
     * 글쓴이가 이 글이 가려진 것을 이미 안다고 알린다. 기능이 스스로 가리고 글쓴이에게 알린 글의 가림을 풀 때, 신고로도 가려 두었으면 글은 계속 보이지 않는다: 그때 부르면 나중에 신고가 풀려 글이 다시
     * 공개될 때 글쓴이에게 알린다. 신고로 가려 둔 글이 아니면 아무 일도 하지 않는다. 신고 기능의 행을 잠그므로 <b>기능의 행을 잠그기 전에</b>, 가림을 푸는 트랜잭션 안에서 부른다.
     *
     * @param targetType
     *            콘텐츠의 종류
     * @param targetId
     *            글의 id
     */
    void authorKnowsHidden(String targetType, long targetId);

    /** 처리 중인 신고가 있는 콘텐츠를 지우려는 까닭. */
    enum DeletionCause {
        /** 작성자가 지웠다(본인 삭제, 삭제 확인 링크, 탈퇴하며 고른 "내 글 삭제"). */
        AUTHOR,
        /** 그 콘텐츠가 달린 글이 영구 삭제됐다(글과 함께 지워지는 댓글). */
        OWNER_PURGED,
        /** 그 글의 영구 삭제가 요청됐다(휴지통 비우기, 보관 기간 만료). 코어가 글을 남겨 둔다. */
        CONTENT_PURGE
    }
}
