package dev.isaacwell.kasl.privacy;

import dev.isaacwell.kasl.publishing.AdminPurgeCheck;
import java.time.Instant;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * 탈퇴한 회원이 남긴 글을 정보주체 요구로 지우는 자리. 회원 글을 가진 기능({@code MemberContentHandler}를 구현한 기능)이 함께 구현한다.
 *
 * <p>
 * 회원이 탈퇴하며 "글 남기기"를 고르거나 관리자가 강제 탈퇴·가입 거절·자동 파기로 글을 남기면 작성자와의 연결이 그 자리에서 지워진다. 그래서 나중에 그 사람이 "남긴 글을 지워 달라"고 해도 KASL은
 * 본인이 쓴 글인지 확인할 기록을 갖고 있지 않다(확인용 연결 정보를 남기는 것은 근거 없는 보관이라 남기지 않는다). 이 요구는 관리자가 정보주체 요구 화면에서 받아, 지울지와 그 까닭을 직접 고르고 지울 글을
 * 지정한다. 지우는 일은 이 구현이 한다: 관리자가 그 글을 지울 때와 같은 확인을 거친다.
 *
 * <ul>
 * <li>근거가 "기타"인 자동 삭제 보류가 덮는 글은 까닭을 꼭 받아 감사 로그에 남긴다. 영장·법원 명령, 법령상 보존 의무의 보류는 걸 때 사본을 떠 두었으므로 막지 않는다.
 * <li>처리 중인 신고가 있는 글(그 글의 댓글 포함)은 지운 것으로 보이게 하되 내용을 잠가 두고 신고 처리가 끝나면 지운다.
 * </ul>
 * 감사 로그 {@code privacy.request.content-erase}는 코어가 남긴다. 구현은 그 기능의 다시 적용 기록만 남긴다.
 */
public interface WithdrawnContent {

    /**
     * 콘텐츠 종류(신고·보류의 대상 종류와 같은 이름). 소문자, 숫자, 붙임표.
     */
    String type();

    /**
     * 종류 이름의 메시지 키(관리자 화면의 "댓글", "회원 글" 등).
     */
    String labelKey();

    /**
     * 글 하나. <b>탈퇴한 회원이 쓴 글</b>(회원이 썼는데 지금은 작성자 연결이 없는 글)만 돌려준다. 회원이 아직 있는 글, 비회원·관리자의 글, 없는 글은 비어 있다. 이미 지운 글도 돌려준다(
     * {@link Item#erased()}).
     */
    Optional<Item> find(long id);

    /**
     * 공개 주소(경로와 {@code #} 뒤 조각, 사이트 주소는 뺀다)가 이 종류의 글을 가리키면 그 id. 예: {@code /member-posts/12},
     * {@code /notices/3#comment-45}.
     */
    Optional<Long> idFromPath(String path);

    /**
     * 관리자가 이 글을 지우려 할 때 자동 삭제 보류의 답. 화면이 고르기 전에 보인다.
     */
    AdminPurgeCheck eraseCheck(long id);

    /**
     * 지운다. 정보주체 요구의 결정과 <b>같은 트랜잭션</b>에서 불린다. 이미 지운 글이면 {@link Erasure#ERASED}.
     *
     * @param holdReason
     *            근거가 "기타"인 자동 삭제 보류가 덮을 때 관리자가 적은 까닭
     * @return 지웠는지, 처리 중인 신고 때문에 내용을 잠가 뒀는지
     * @throws dev.isaacwell.kasl.core.InvalidInputException
     *             근거가 "기타"인 보류가 덮는데 까닭이 없을 때(400)
     */
    Erasure erase(long id, @Nullable String holdReason);

    /**
     * 글 하나의 요약. 내용 전체가 아니라 관리자가 요청한 글이 맞는지 알아볼 만큼만 싣는다.
     *
     * @param id
     *            id
     * @param title
     *            제목이나 본문의 앞부분(지운 글이면 빈 글자)
     * @param publicPath
     *            공개 주소. 없으면 {@code null}
     * @param writtenAt
     *            쓴 시각
     * @param menu
     *            이 글을 다루는 관리자 메뉴. 그 메뉴의 삭제 권한이 있어야 지운다. 메뉴가 없는 기능은 {@code null}이고 최고관리자만 지운다
     * @param erased
     *            이미 지웠는지
     */
    record Item(long id, String title, @Nullable String publicPath, Instant writtenAt, @Nullable String menu,
            boolean erased) {
    }

    /** 지운 결과. */
    enum Erasure {

        /** 지웠다. */
        ERASED,

        /** 처리 중인 신고 때문에 내용을 잠가 뒀다. 신고 처리가 끝나면 지워진다. */
        HELD
    }
}
