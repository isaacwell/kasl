package dev.isaacwell.kasl.member;

import dev.isaacwell.kasl.member.internal.MemberStatus;
import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * 회원이 쓴 콘텐츠를 가진 기능이 탈퇴 처리를 구현하는 자리.
 *
 * <p>
 * 게시물 테이블은 사이트마다 다르므로 회원 콘텐츠를 가진 기능(회원 게시판, 댓글 등)이 빈으로 등록한다. 회원을 가리키는 열은 {@code kasl.member (id)}를 외래 키로 참조해야 한다: 회원 파기
 * 검사({@link MemberPurgeInspector})가 DB 카탈로그에서 그 참조를 찾아, 탈퇴 뒤에 그 회원의 행이 남아 있으면 실패한다.
 */
public interface MemberContentHandler {

    /**
     * 기능의 이름(감사 기록과 실패 알림에 쓴다). 소문자, 숫자, 붙임표.
     */
    String key();

    /**
     * 탈퇴하는 회원의 콘텐츠에서 회원과의 연결을 끊는다. <b>탈퇴와 같은 트랜잭션</b>에서 불리고, 끝나면 이 기능의 테이블에 그 회원을 가리키는 행이 없어야 한다.
     *
     * <ul>
     * <li>{@link MemberContentChoice#KEEP}: 작성자를 비운다(화면은 "탈퇴한 회원"으로 보인다).
     * <li>{@link MemberContentChoice#DELETE}: 작성자를 비우고, 그 글을 <b>바로 공개 API에서 빼고</b> 야간 정리 대상으로 표시한다.
     * </ul>
     *
     * <p>
     * 본인이 고르지 않은 파기(가입 거절, 자동 파기, 장기 미이용)는 {@code KEEP}이다. 기한 안에 보호자 동의가 없는 "보호자 동의 필요" 계정의 파기만 {@code DELETE}이고, 그때는
     * {@link #purgeDetached}가 야간을 기다리지 않고 바로 불린다.
     *
     * <p>
     * <b>신고 처리 중인 글</b>: 이 기능의 글이 신고 대상({@code ReportTarget})이면 {@code DELETE}일 때 글마다
     * {@code ReportLookup.holdDeletion(종류, id, AUTHOR)}을 부른다. 참이면 처리 중인 신고가 있는 글이다: 작성자는 지금 비우고 공개에서도 빼되, 내용과 파일은
     * {@link #purgeDetached}가 지우지 않게 잠가 두고 신고 모듈이 부르는 {@code ReportTarget.finishDeletion}에서 지운다. 글에 달린 댓글의 신고까지 보려면 이어서
     * 코어의 {@code ContentPurges.hold(owner)}를 묻고 {@code HeldPurgeHandler}로 마무리한다({@code docs/recipes/modules.md} "신고 처리
     * 중의 삭제").
     *
     * @param memberId
     *            탈퇴하는 회원
     * @param choice
     *            회원이 고른 처리
     */
    void detach(long memberId, MemberContentChoice choice);

    /**
     * 회원이 쓴 글을 공개 화면에서 가린다. 관리자가 회원을 "만 14세 미만 확인됨"으로 표시해 상태가 {@link MemberStatus#GUARDIAN_REQUIRED}("보호자 동의 필요")가 될 때,
     * 상태를 바꾸는 <b>같은 트랜잭션</b>에서 불린다(복원 뒤 다시 적용 포함).
     *
     * <p>
     * 끝나면 그 회원이 쓴 글이 다른 사람이 보는 <b>모든 경로</b>(목록, 상세, 검색, sitemap, RSS, 공개 검색 등)에서 빠져야 한다. 글과 회원의 연결, 내용, 파일은 그대로 둔다(보관만
     * 한다). 신고 조치·탈퇴 삭제처럼 다른 까닭으로 가린 표시와 따로 둔다: {@link #showAuthorContent}가 이 표시만 거둔다. 여러 번 불려도 결과가 같아야 한다.
     *
     * @param memberId
     *            "보호자 동의 필요"가 된 회원
     */
    void hideAuthorContent(long memberId);

    /**
     * {@link #hideAuthorContent}로 가린 글을 다시 보인다. 보호자가 동의해 회원이 정상으로 돌아올 때, 관리자가 표시를 되돌릴 때(복원 뒤 다시 적용 포함), 회원을 파기하기 직전에 같은
     * 트랜잭션에서 불린다. 파기 때 부르는 까닭은 본인이 고르지 않은 파기의 "글을 남기고 작성자만 지운다"를 지키기 위해서다: 이어지는 {@link #detach}가 작성자를 비운다. 다른 까닭으로 가린
     * 글은 그대로 둔다. 가린 글이 없어도 불린다(여러 번 불려도 결과가 같아야 한다).
     *
     * <p>
     * 단, 기한 안에 보호자 동의가 없어 "보호자 동의 필요" 계정을 파기할 때는 이어지는 {@link #detach}가 {@link MemberContentChoice#DELETE}로 불려 글도 함께
     * 파기한다. 같은 트랜잭션이라 가린 글이 그 사이에 보이는 일은 없다.
     *
     * @param memberId
     *            다시 보일 회원
     */
    void showAuthorContent(long memberId);

    /**
     * 정리 대상으로 표시한 글의 제목·본문을 "삭제된 게시물입니다"로 바꾸고 첨부·이미지 파일을 지운다. 행은 남겨 댓글·답글 구조를 유지한다. 야간 작업이 부르고, 예외를 던지면 관리자 화면에 경고가 뜨고
     * 다음 날 다시 불린다. 처리 중인 신고가 있어 잠가 둔 글({@link #detach})은 건너뛴다.
     *
     * @return 정리한 글의 수
     */
    int purgeDetached();

    /**
     * 회원에게 보이는 이 기능의 글 이름의 메시지 키("댓글", "동호회 게시글" 등). 켠 언어마다 문구가 있어야 한다.
     */
    String ownContentNameKey();

    /**
     * {@link #withdrawalNotices}가 돌려줄 수 있는 안내의 메시지 키 전부. 앱이 시작할 때 활성화한 언어마다 문구가 있는지 확인하고, 없으면 시작하지 않는다.
     */
    default Set<String> withdrawalNoticeKeys() {
        return Set.of();
    }

    /**
     * 이 회원의 탈퇴 화면에 표시할 이 기능의 안내. 내 정보의 탈퇴와 이용이 정지된 회원의 탈퇴 화면, 마지막 확인 대화상자에 표시된다.
     *
     * <p>
     * 회원이 "모두 삭제"를 선택해도 남기는 내용이 있으면 반드시 {@link WithdrawalNotice#keptRegardless}로 알리고, {@link #detach}가 같은 내용을 남긴다. 회원
     * 개인의 글이 아닌 것(단체의 이름으로 게시한 글 등)에만 사용한다: 회원 자신의 글은 본인이 삭제를 요구할 수 있다(개인정보 보호법 제36조). 읽기만 한다. 탈퇴하는 트랜잭션에서
     * {@link #detach}보다 먼저 한 번 더 불린다(감사 기록의 건수).
     *
     * @param memberId
     *            탈퇴하려는 회원
     * @return 안내. 없으면 빈 목록
     */
    default List<WithdrawalNotice> withdrawalNotices(long memberId) {
        return List.of();
    }

    /**
     * 그 회원이 쓴 것 가운데 본인이 지울 수 있는 것을 최근 것부터 돌려준다. 이용이 정지되어 기능의 화면을 쓸 수 없는 회원이 로그인 화면에서 자기 글을 찾아 지우는 데 쓴다. 신고 조치나 개인정보 노출로
     * 가린 글도 본인이 지울 수 있으면 넣고, 이미 지운 글(신고 처리 중이라 내용을 잠가 둔 글 포함)은 뺀다. 다른 사람의 글 내용은 싣지 않는다.
     *
     * @param memberId
     *            글을 쓴 회원
     * @param offset
     *            건너뛸 수
     * @param limit
     *            가장 많이 돌려줄 수
     */
    List<OwnContent> ownContent(long memberId, int offset, int limit);

    /**
     * 그 회원이 쓴 글 하나를 지운다. 기능의 <b>기존 본인 삭제 경로를 그대로</b> 부른다: 신고 처리 중인 글의 보관({@link #detach}의 설명), 복원 뒤 다시 적용 기록이 기능의 화면에서
     * 지울 때와 같아야 한다. 글쓴이가 {@code memberId}인지는 구현이 확인하고, 트랜잭션도 구현이 연다.
     *
     * @throws dev.isaacwell.kasl.core.NotFoundException
     *             없는 글이거나 남의 글일 때
     */
    void deleteOwn(long memberId, long id);

    /**
     * 회원이 쓴 글 하나.
     *
     * @param id
     *            기능 안의 id
     * @param summary
     *            제목이나 본문의 앞부분({@link OwnContent#summarize}). 조치되어 본인에게도 내용을 보이지 않는 글이면 빈 문자열
     * @param writtenAt
     *            쓴 시각
     */
    record OwnContent(long id, String summary, Instant writtenAt) {

        private static final int SUMMARY_LENGTH = 80;

        /**
         * 제목이나 본문을 한 줄로 줄인다: 이어진 공백과 줄바꿈은 한 칸으로, 80자가 넘으면 앞 80자와 줄임표.
         */
        public static String summarize(String text) {
            String line = text.strip()
                    .replaceAll("\\s+", " ");
            return line.codePointCount(0, line.length()) <= SUMMARY_LENGTH
                    ? line
                    : line.substring(0, line.offsetByCodePoints(0, SUMMARY_LENGTH)) + "…";
        }
    }
}
