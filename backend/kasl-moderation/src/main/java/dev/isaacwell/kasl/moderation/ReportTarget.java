package dev.isaacwell.kasl.moderation;

import java.net.URI;
import dev.isaacwell.kasl.files.Owner;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.publishing.ContentVisibility;
import dev.isaacwell.kasl.retention.RetentionHoldTargetSearch;
import dev.isaacwell.kasl.retention.RetentionHoldType;

/**
 * 신고를 받을 수 있는 콘텐츠의 연결 지점. 게시물 테이블은 기능마다 다르므로, 방문자가 쓴 콘텐츠(회원 글, 댓글)를 가진 기능이 빈으로 등록한다.
 *
 * <p>
 * 신고 모듈이 신고 접수, 처리 기록, 임시조치의 기간, 알림을 맡고, 기능은 자기 글을 가리고 되돌리고 지우는 일만 한다. 모든 메소드는 신고 모듈의 트랜잭션 안에서 불린다. 가린 글의 자리에는 조치한
 * 사실("가려진 게시물입니다")을 보여 준다(정보통신망법 제44조의2 ②의 공시).
 */
public interface ReportTarget {

    /**
     * 콘텐츠의 종류. 신고 요청의 {@code targetType}이다. 소문자로 시작하고 소문자, 숫자, 붙임표만 쓴다.
     */
    String type();

    /**
     * 종류 이름의 메시지 키(신고 목록의 "회원 글" 등). 관리자 화면은 종류 키 대신 이 이름을 보인다. 없으면 {@code null}이고, 같은 종류 키의 다른 이름(콘텐츠 종류 등록, 자동 삭제 보류의
     * 종류)이나 문구 사전의 {@code kasl.type.<종류>}를 쓰며 그것도 없으면 종류 키가 그대로 보인다({@code TypeNames}).
     *
     * <p>
     * 신고 처리 결과와 기관 요청의 메일은 제목과 본문에서 대상을 "게시물"이라고 부른다. 댓글처럼 달리 불러야 하는 종류는 문구 사전에 {@code kasl.report.mail.noun.<종류>}를 둔다.
     *
     * <p>
     * 기본 구현은 {@code null}이다.
     */
    default @Nullable String nameKey() {
        return null;
    }

    /**
     * 글의 제목. 관리자 신고 목록에 짧게 보인다. 제목이 없는 콘텐츠(댓글)나 없는 글이면 {@code null}이다. 불법촬영물 등으로 신고된 글의 제목은 신고 기능이 언제나 가리고, 막은 글의 제목은
     * 사이트 설정에 따라 가리므로 기능은 가리지 않고 돌려준다.
     *
     * <p>
     * 기본 구현은 {@code null}이다(목록에 종류와 번호만 보인다).
     */
    default @Nullable String title(long targetId) {
        return null;
    }

    /**
     * 관리자가 대신 등록하는 요청(기관·개인 요청, 수사기관 등의 법적 요청)에서 이 종류의 글을 찾는 방법. 관리자는 글의 번호를 적지 않고 제목·닉네임 같은 말로 찾아 고른다.
     *
     * <p>
     * 기본 구현은 {@code null}이고, 같은 이름의 자동 삭제 보류 종류({@link RetentionHoldType}에 묶인 찾기)나 콘텐츠 종류의 제목 찾기를 쓴다. 둘 다 없는 종류는 이 메소드를
     * 재정의한다: 그렇지 않으면 웹 앱이 시작하지 않는다. SQL 한 줄이면 {@link RetentionHoldTargetSearch#sql}로 만든다.
     */
    default @Nullable RetentionHoldTargetSearch targetSearch() {
        return null;
    }

    /**
     * 신고할 수 있는 글인지(있고, 지워지지 않았는지).
     */
    boolean exists(long targetId);

    /**
     * 이 종류의 공개 범위: 누구나 보는 글인지, 회원만 보는 글인지. <b>기본 구현이 없다</b>: 고르지 않으면 컴파일되지 않는다.
     *
     * <ul>
     * <li>콘텐츠 종류가 아닌 방문자의 글(회원 글 등)은 <b>여기가 그 사실을 적는 한 곳</b>이다. 그 글에 댓글을 붙이면 댓글 대상({@code CommentTarget.of(이 신고 대상,
     * 메뉴)})이 이 값을 읽는다. 회원만 보는 글이면 글을 담은 테이블을 함께 적는다({@code ContentVisibility.membersOnly(권한 판단, "site.<테이블>")}): 코어가 공개
     * 노출 경로에서 그 테이블을 읽는 SQL을 막고, 이 종류와 같은 이름의 파일 소유자 종류의 파일을 공개하지 않는다.
     * <li>콘텐츠 종류({@link ContentType})의 글이면 그 종류의 값을 그대로 돌려준다({@code contentType.visibility()}). 다시 적지 않는다.
     * <li>한 종류 안에 공개 글과 회원만 보는 글이 섞인 대상(댓글)은 {@link ContentVisibility#publicContent()}를 돌려주고 글마다 {@link #reportableBy}로
     * 나눈다.
     * </ul>
     *
     * 회원만 보는 종류이면 비회원의 신고에서 대상이 있는지 없는지를 응답으로 드러내지 않는다: 없는 글이면 저장하지 않고 있는 글과 같은 모양의 201로 답한다. 회원은 그 종류의 글을 볼 수 있으므로 없는
     * 글의 신고는 400이다. 비회원의 신고는 막지 않는다.
     */
    ContentVisibility visibility();

    /**
     * 이 종류의 내용을 고치는 경로가 있는지. <b>기본 구현이 없다</b>: 고르지 않으면 컴파일되지 않는다.
     *
     * <ul>
     * <li>작성자 본인이나 관리자가 내용(본문·제목·첨부)을 고치는 경로가 하나라도 있으면 {@link ReportEditPolicy#guarded()}를 돌려주고, <b>모든 경로에서</b> 대상 행을
     * 잠근 뒤 덮어쓰기 전에 {@link ReportEdits#check}를 부른다. 처리 중인 신고가 있으면 409다: 관리자의 판단과 심의 요청에 쓸 내용이 처리 중에 바뀌지 않게 한다. 기능 테스트에서
     * 계약 테스트 {@code ReportEditContractTest}({@code kasl-test})를 상속해 경로마다 확인한다.
     * <li>고치는 경로가 없으면 {@link ReportEditPolicy#notEditable(String)}에 이유를 적는다. 나중에 경로를 더하면 {@code guarded()}로 바꾼다(바꾸지 않고
     * {@link ReportEdits#check}를 부르면 첫 호출에서 실패한다).
     * </ul>
     */
    ReportEditPolicy editPolicy();

    /**
     * 그 사람이 신고할 수 있는 글인지: 있고, 그 사람에게 보이는 글인지. 거짓이면 신고 모듈이 없는 글과 같은 400으로 답한다. 한 종류 안에 공개 글과 회원만 보는 글이 섞인 대상(회원만 보는 글에
     * 달린 댓글)이 글마다 나누는 데 쓴다. 종류 전체가 회원 전용이면 {@link #visibility}로 밝힌다(비회원 피해자의 신고를 받는다).
     *
     * <p>
     * 기본 구현은 {@link #exists}다(보는 사람을 따지지 않는다).
     *
     * @param targetId
     *            글의 id
     * @param reporterMemberId
     *            신고하는 회원의 id. 비회원이면 {@code null}
     */
    default boolean reportableBy(long targetId, @Nullable Long reporterMemberId) {
        return exists(targetId);
    }

    /**
     * 이 종류가 받는 신고 사유. 제외한 사유의 신고는 400으로 답하고 신고 화면의 선택 목록에도 나오지 않는다. 불법촬영물등과 권리침해는 제외할 수 없다({@link ReportReasons}).
     *
     * <p>
     * 기본 구현은 모든 사유를 받는다.
     */
    default ReportReasons reasons() {
        return ReportReasons.all();
    }

    /**
     * 불법촬영물등 신고를 접수했을 때의 처리. 차단하면 게시물 하나가 아니라 서비스 단위가 중단되는 종류만 {@link IllegalFilmingIntake#alertOnReceipt}를 돌려준다. 조건과
     * 근거(전기통신사업법 제22조의5 ①)는 그 메소드에 있다.
     *
     * <p>
     * 기본 구현은 접수하면서 바로 차단한다.
     */
    default IllegalFilmingIntake illegalFilmingIntake() {
        return IllegalFilmingIntake.blockOnReceipt();
    }

    /**
     * 비회원의 불법촬영물등 신고로 바로 차단하는 수를 따로 제한하는 묶음(고객 번호 등). 한 묶음에서 한 시간에 차단하는 수를 사이트 설정({@code
     * kasl.report.auto-block.guest-per-group-hour})으로 제한해, 한 고객에 대한 신고가 사이트 전체의 상한을 소진하지 못하게 한다. 종류 전체에 상한을 두려면 늘 같은 값을
     * 돌려준다.
     *
     * <p>
     * 값은 횟수 제한 표에 그대로 저장되므로 <b>개인정보(이메일, 이름 등)를 넣지 않는다.</b> 100자까지다.
     *
     * <p>
     * 기본 구현은 {@code null}이다(신고인마다의 상한과 사이트 전체의 상한만 적용한다).
     */
    default @Nullable String autoBlockGroup(long targetId) {
        return null;
    }

    /**
     * 글쓴 회원의 id. 탈퇴했거나 회원이 쓴 글이 아니면 {@code null}. 조치를 게시자에게 알리는 데 쓴다(회원 모듈이 있을 때, {@link ReportParticipants}).
     */
    @Nullable
    Long authorMemberId(long targetId);

    /**
     * 회원이 아닌 게시자가 조치 사실을 통지받을 이메일과 언어 태그 (정보통신망법 제44조의2 ①: 정보게재자가 미리 지정한 통지 수단). 비회원 댓글의 선택 이메일처럼 기능이 받아 둔 주소가 있으면
     * 돌려준다. 없으면 {@code null}이고 게시판의 공시(자리 문구)만 한다.
     *
     * <p>
     * 기본 구현은 {@code null}이다.
     */
    default @Nullable NoticeContact authorNoticeContact(long targetId) {
        return null;
    }

    /**
     * 접근을 막는다(임시조치, 불법촬영물 등의 즉시 차단). 이미 막혀 있으면 그대로 둔다. {@link #unblock}으로 되돌릴 수 있어야 한다.
     */
    void block(long targetId);

    /**
     * 접근을 막는다. 신고 모듈은 언제나 이 메소드를 부른다. 조치의 출처, 기한, 게시자에게 알려도 되는 범위에 따라 다르게 처리하는 기능만 재정의한다.
     *
     * <p>
     * 신고를 저장하기 전에 불릴 수 있으므로, 이 안에서 {@link ReportLookup}으로 같은 신고를 조회하지 않고 {@code context}를 읽는다. 기본 구현은
     * {@link #block(long)}이다.
     *
     * @param targetId
     *            글의 id
     * @param context
     *            조치의 내용
     */
    default void block(long targetId, ReportMeasureContext context) {
        block(targetId);
    }

    /**
     * 막은 것을 되돌린다.
     */
    void unblock(long targetId);

    /**
     * 막은 것을 되돌린다. 신고 모듈은 언제나 이 메소드를 부른다. 기본 구현은 {@link #unblock(long)}이다.
     *
     * @param targetId
     *            글의 id
     * @param context
     *            해제하는 조치의 내용
     */
    default void unblock(long targetId, ReportMeasureContext context) {
        unblock(targetId);
    }

    /**
     * 지금 다른 사람이 볼 수 있는 글인지: 글쓴이와 관리자가 아닌 사람이 이 글의 공개 화면(회원만 보는 글이면 회원의 화면)에서 내용을 볼 수 있으면 참이다. <b>기본 구현이 없다</b>: 고르지 않으면
     * 컴파일되지 않는다.
     *
     * <p>
     * 신고를 해제할 때 {@link #unblock} 뒤에 물어, 글쓴이와 신고인에게 보내는 메일과 관리자 화면이 "다시 볼 수 있게 했습니다"라고 할지 "해제했지만 계속 볼 수 없습니다"라고 할지 정한다.
     * 그래서 신고와 상관없는 까닭도 모두 본다: 관리자가 숨긴 글, 임시·예약 글, 휴지통의 글, 보호자 동의 대기, 개인정보 노출로 가린 글, 삭제를 요청받아 잠가 둔 글, 이 콘텐츠가 달린 원본 글이
     * 공개가 아닐 때. 신고로 막은 글, 지운 글, 없는 글은 거짓이다. 공개 화면의 읽기가 쓰는 조건을 그대로 쓴다. {@link #exists}는 막은 글과 가린 글도 참이므로 대신 쓰지 않는다.
     */
    boolean visibleToOthers(long targetId);

    /**
     * 지운다. 되돌릴 수 없다.
     *
     * <p>
     * 신고 처리의 삭제는 보류가 걸려 있어도 이것을 부른다: 영장·법원 명령, 법령상 보존 의무의 보류는 걸 때 뜬 사본이 보존 스키마에 남는다.
     */
    void remove(long targetId);

    /**
     * 지운다. 되돌릴 수 없다. 신고 모듈은 언제나 이 메소드를 부른다. 기본 구현은 {@link #remove(long)}이다.
     *
     * @param targetId
     *            글의 id
     * @param context
     *            조치의 내용
     */
    default void remove(long targetId, ReportMeasureContext context) {
        remove(targetId);
    }

    /**
     * 글의 파일이 연결된 소유자({@code StoredFiles}의 연결). 불법촬영물등 신고의 삭제에서 같은 이미지를 찾아 함께 격리하고 보류 사본의 열람 제한을 표시하는 데 쓴다.
     *
     * <p>
     * 기본 구현은 종류 이름과 글의 id다({@code Owner.of(type(), targetId)}). 파일을 다른 소유자 이름으로 연결하는 기능은 재정의한다.
     */
    default Owner fileOwner(long targetId) {
        return Owner.of(type(), targetId);
    }

    /**
     * 글을 보는 공개 화면의 경로(언어 접두어 없이, {@code /}로 시작). 불법촬영물 등 신고의 "유통 위치"로 신고 기록에 남는다(사이트 주소를 붙인다). 모르면 {@code null}이고 기록에는
     * 종류와 번호만 남는다.
     *
     * <p>
     * 기본 구현은 {@code null}이다.
     */
    default @Nullable String publicPath(long targetId) {
        return null;
    }

    /**
     * 글이 이 사이트가 아닌 다른 도메인(고객의 도메인 등)에 있을 때 그 글의 전체 주소. 값이 있으면 {@link #publicPath}보다 우선한다. 불법촬영물 등 신고의 "유통 위치"와 심의 요청에
     * 실제 게시 주소가 남아야 하기 때문이다.
     *
     * <p>
     * 허용한 호스트({@code kasl.report.location-hosts}나 {@link ReportLocationHosts} 빈)의 {@code https} 주소만 받는다. 사용자 정보,
     * 조각({@code #}), 포트가 있거나 2,000자를 넘으면 받지 않는다(운영 환경이 아니면 {@code http}와 포트를 허용한다). 받지 않은 주소의 신고는 위치 없이 접수하고 점검 알림에
     * 표시하며, 관리자의 등록과 직접 조치는 422로 거절한다.
     *
     * <p>
     * 기본 구현은 {@code null}이다.
     */
    default @Nullable URI publicAddress(long targetId) {
        return null;
    }

    /**
     * 메일을 받는 사람이 이 글을 열 화면의 언어. 조치를 알리는 메일은 {@link #publicPath} 앞에 이 언어의 접두어({@code /en})를 붙인 주소를 적는다. 다른 도메인의 전체
     * 주소({@link #publicAddress})에는 붙이지 않는다.
     *
     * <ul>
     * <li>글에 언어가 없어 어느 언어의 화면에서나 열리면(회원 글 등) {@code reader}를 그대로 돌려준다.
     * <li>글이 한 언어로 쓴 것이면(번역마다 글이 따로인 콘텐츠) 그 글의 언어를 돌려준다. 다른 언어의 주소에는 그 글이 없다.
     * </ul>
     *
     * <p>
     * 기본 구현은 {@code null}이다(접두어 없는 주소를 적는다).
     *
     * @param targetId
     *            글의 id
     * @param reader
     *            받는 사람의 언어. 사이트가 켠 언어다
     */
    default @Nullable Locale pageLocale(long targetId, Locale reader) {
        return null;
    }

    /**
     * 복원 뒤 다시 적용: 백업 뒤에 막았던 글을 다시 막는다 ({@code docs/recipes/README.md} "다시 적용 기록"). 신고 모듈이 신고 조치를 기록하고 다시 적용하므로 기능은 처리기를
     * 따로 등록하지 않는다. 여러 번 불려도 결과가 같아야 한다.
     *
     * <p>
     * 기본 구현은 글이 있으면 {@link #block}을 부른다. 이미 막힌 글에는 거짓("바뀐 것 없음")을 돌려주려면 재정의한다.
     *
     * @return 막았으면 참. 없는 글이거나 이미 막혔거나 지운 글이면 거짓
     */
    default boolean blockForReplay(long targetId) {
        if (!exists(targetId)) {
            return false;
        }
        block(targetId);
        return true;
    }

    /**
     * 복원 뒤 다시 적용: 백업 뒤에 막았던 글을 다시 막는다. 신고 모듈은 언제나 이 메소드를 부른다. 기본 구현은 {@link #blockForReplay(long)}이므로
     * {@link #block(long, ReportMeasureContext)}를 재정의한 기능은 이것도 재정의한다.
     *
     * @param targetId
     *            글의 id
     * @param context
     *            처음 조치할 때의 내용({@link ReportMeasureContext#replay()}가 참이다)
     * @return 막았으면 참. 없는 글이거나 이미 막혔거나 지운 글이면 거짓
     */
    default boolean blockForReplay(long targetId, ReportMeasureContext context) {
        return blockForReplay(targetId);
    }

    /**
     * 복원 뒤 다시 적용: 백업 뒤에 지웠던 글을 다시 지운다. 여러 번 불려도 결과가 같아야 한다.
     *
     * <p>
     * 기본 구현은 글이 있으면 {@link #remove}를 부른다.
     *
     * @return 지웠으면 참. 없는 글이거나 이미 지운 글이면 거짓
     */
    default boolean removeForReplay(long targetId) {
        if (!exists(targetId)) {
            return false;
        }
        remove(targetId);
        return true;
    }

    /**
     * 복원 뒤 다시 적용: 백업 뒤에 지웠던 글을 다시 지운다. 신고 모듈은 언제나 이 메소드를 부른다. 기본 구현은 {@link #removeForReplay(long)}이므로
     * {@link #remove(long, ReportMeasureContext)}를 재정의한 기능은 이것도 재정의한다.
     *
     * @param targetId
     *            글의 id
     * @param context
     *            처음 조치할 때의 내용({@link ReportMeasureContext#replay()}가 참이다)
     * @return 지웠으면 참. 없는 글이거나 이미 지운 글이면 거짓
     */
    default boolean removeForReplay(long targetId, ReportMeasureContext context) {
        return removeForReplay(targetId);
    }

    /**
     * 잠가 둔 삭제를 마무리한다. 그 글의 신고 처리가 <b>모두 끝난 트랜잭션</b>에서(결과가 삭제든 해제든 조치하지 않음이든) 신고 기능이 부른다. 신고 처리가 끝나기 전에는 부르지 않는다(보존 기한이
     * 없다). {@link ReportLookup#holdDeletion}이 참을 돌려줘 내용을 잠가 둔 글이면 일반 삭제(내용·첨부·작성자 정보 비우기)를 마무리한다: 작성자가 삭제를 요청했으므로 신고가
     * "해제"나 "조치하지 않음"으로 끝나도 공개로 되살리지 않는다. 잠가 둔 글이 아니면 아무것도 하지 않는다. 여러 번 불려도 결과가 같아야 한다.
     *
     * <p>
     * <b>기본 구현이 없다</b>: 구현하지 않으면 컴파일되지 않는다. 작성자·방문자가 지울 수 있는 콘텐츠의 기능은 {@link ReportLookup#holdDeletion}과 함께 반드시 구현한다.
     * 잠가 둘 것이 정말 없는 대상만 {@link #nothingToFinish()}를 부르는 한 줄로 그 사실을 밝힌다.
     */
    void finishDeletion(long targetId);

    /**
     * 잠가 둔 글의 내용. 관리자 신고 상세에만 나간다(신고 처리 메뉴의 열람 기록이 남는다). 잠가 둔 글이 아니면 {@code null}이다: 살아 있는 글은 기능의 화면에서 본다.
     *
     * <p>
     * <b>기본 구현이 없다</b>. 잠가 둘 것이 정말 없는 대상만 {@link #nothingHeld()}를 돌려준다. 코어의 휴지통으로만 지워지는 글이면
     * {@code ContentPurges.heldContent(owner)}의 값을 옮겨 담는다({@code docs/recipes/modules.md}).
     */
    @Nullable
    HeldContent heldContent(long targetId);

    /**
     * 관리자 신고 상세에 미리 보일 글의 본문과 이미지·첨부의 이름. 신고 처리 관리자({@code reports:VIEW})가 신고 상세에서 무엇을 보고 판단할지 알게 한다. 신고 기능은 저장하지 않고
     * 그때마다 읽는다.
     *
     * <ul>
     * <li>본문은 <b>글자만</b> 준다: HTML 본문이면 태그를 걷은 글자로 바꿔 담는다(화면은 HTML로 그리지 않는다). 이미지와 첨부는 열지 않고 이름과 종류만 링크로 보인다.
     * <li>신고할 수 있는 상태({@link #exists})가 아니거나 방문자에게서 가린 글(보호자 동의 대기, 개인정보 노출로 가림 등)이면 {@code null}이다. 신고로 막은 글은 미리보기를
     * 준다: 접어 둘지는 신고 기능이 정한다(불법촬영물 등 신고, 사이트 설정에 따라 막은 글).
     * <li>작성자가 지웠지만 잠가 둔 글은 여기가 아니라 {@link #heldContent}로 보인다. 보류 시점 사본은 이 화면에서 열지 않는다.
     * </ul>
     *
     * <p>
     * 기본 구현은 {@code null}이다(신고 상세에는 유통 위치의 링크만 보인다).
     */
    default @Nullable Preview preview(long targetId) {
        return null;
    }

    /**
     * 지금 잠가 둔 글의 id. {@link ReportLookup#holdDeletion}이 참을 돌려줘 내용을 잠가 뒀고 아직 {@link #finishDeletion}으로 마무리하지 않은 글이다. 신고
     * 기능의 매일 작업이 이 목록에서 <b>처리 중인 신고가 더는 없는 글</b>을 찾아 {@link #finishDeletion}을 다시 부른다: 신고가 끝나는 트랜잭션의 마무리를 놓쳤을 때(버그, 손으로
     * 고친 행) 지워 달라고 한 내용이 끝없이 남지 않게 하는 안전망이다. 그런 글이 나오면 운영 알림 메일로 알린다(나오지 않아야 정상이다).
     *
     * <p>
     * <b>기본 구현이 없다</b>({@link #finishDeletion}과 같은 까닭). 잠가 둘 것이 정말 없는 대상만 {@link #noHeldDeletions()}를 돌려준다. 코어의 휴지통으로만
     * 지워지는 글도 그렇다: 남겨 둔 글은 코어의 매시 작업({@code ContentPurges.releaseSettled})이 다시 본다.
     */
    List<Long> heldDeletionIds();

    /**
     * {@link #finishDeletion}의 "마무리할 것이 없다". 아래 가운데 하나일 때만 쓴다.
     *
     * <ul>
     * <li>작성자·방문자가 스스로 지울 수 없는 콘텐츠다(관리자만 지운다): 신고 처리 중에 내용이 사라질 길이 없다.
     * <li>코어의 휴지통으로만 지워지는 글이다: 영구 삭제의 보존과 마무리를 코어가 한다({@code ContentPurgeGuard}). 신고 기능이 처리가 끝날 때 코어에 알린다.
     * </ul>
     *
     * 작성자가 지울 수 있는 콘텐츠에서 이것을 쓰면 신고 직후 작성자가 지운 내용이 관리자의 판단 전에 사라진다.
     */
    static void nothingToFinish() {
        // 일부러 비웠다: 부르는 쪽이 "잠가 둘 것이 없는 대상"임을 코드로 밝히는 표시다
    }

    /**
     * {@link #heldContent}의 "잠가 둔 내용이 없다". {@link #nothingToFinish()}와 같은 때에만 쓴다.
     *
     * @return 늘 {@code null}
     */
    static @Nullable HeldContent nothingHeld() {
        return null;
    }

    /**
     * {@link #heldDeletionIds}의 "잠가 둔 글이 없다". {@link #nothingToFinish()}와 같은 때에만 쓴다.
     *
     * @return 늘 빈 목록
     */
    static List<Long> noHeldDeletions() {
        return List.of();
    }

    /**
     * 작성자가 삭제를 요청했지만 신고 처리가 끝날 때까지 잠가 둔 내용. 신고 기능은 이 값을 저장하지 않는다(사본을 만들지 않는다).
     *
     * @param author
     *            작성자의 표시 이름(닉네임). 없거나 탈퇴했으면 {@code null}
     * @param title
     *            제목. 제목이 없는 콘텐츠(댓글)면 {@code null}
     * @param body
     *            본문(글 그대로, HTML로 그리지 않는다)
     * @param files
     *            첨부(관리자만 여는 임시 주소)
     * @param context
     *            이 콘텐츠가 달린 원본 글의 남겨 둔 내용(댓글의 맥락). 원본 글이 살아 있거나(기능의 화면에서 본다) 원본이 없는 콘텐츠면 {@code null}
     */
    record HeldContent(@Nullable String author, @Nullable String title, @Nullable String body, List<HeldFile> files,
            @Nullable HeldContext context) {

        /**
         * 목록을 바뀌지 않게 복사한다.
         */
        public HeldContent {
            files = List.copyOf(files);
        }

        /**
         * 원본 글의 맥락이 없는 내용.
         */
        public HeldContent(@Nullable String author, @Nullable String title, @Nullable String body,
                List<HeldFile> files) {
            this(author, title, body, files, null);
        }
    }

    /**
     * 신고된 콘텐츠가 달린 원본 글의 남겨 둔 내용. 원본 글의 영구 삭제가 요청됐지만 그 글에 달린 콘텐츠(댓글)의 신고가 끝나지 않아 남겨 둔 것이다: 관리자가 맥락을 보고 판단한다.
     *
     * @param type
     *            원본 글의 종류
     * @param id
     *            원본 글의 id
     * @param title
     *            제목
     * @param body
     *            본문(글자만)
     */
    record HeldContext(String type, long id, @Nullable String title, @Nullable String body) {
    }

    /**
     * 잠가 둔 글의 첨부 하나.
     *
     * @param name
     *            파일 이름이나 설명
     * @param url
     *            관리자만 여는 주소(서명된 임시 주소 등)
     */
    record HeldFile(String name, String url) {
    }

    /**
     * 신고 상세의 미리보기.
     *
     * @param body
     *            본문(글자만). 본문이 없으면 빈 글
     * @param links
     *            이미지와 첨부(열지 않고 이름과 종류만 보인다)
     */
    record Preview(String body, List<PreviewLink> links) {

        /**
         * 목록을 바뀌지 않게 복사한다.
         */
        public Preview {
            links = List.copyOf(links);
        }
    }

    /**
     * 미리보기의 이미지나 첨부 하나.
     *
     * @param name
     *            파일 이름이나 설명. 없으면 빈 글
     * @param kind
     *            이미지인지 첨부인지
     * @param url
     *            관리자가 눌러 여는 주소(사이트 안 경로나 {@code http(s)} 주소). 없으면 {@code null}이고 이름만 보인다
     */
    record PreviewLink(String name, PreviewLinkKind kind, @Nullable String url) {
    }

    /**
     * 미리보기 링크의 종류.
     */
    enum PreviewLinkKind {

        /** 본문의 이미지. */
        IMAGE,

        /** 첨부 파일. */
        ATTACHMENT
    }

    /**
     * 게시자에게 조치를 알릴 주소.
     *
     * @param email
     *            이메일 주소
     * @param localeTag
     *            알림 메일의 언어 태그(예: {@code ko})
     */
    record NoticeContact(String email, String localeTag) {
    }
}
