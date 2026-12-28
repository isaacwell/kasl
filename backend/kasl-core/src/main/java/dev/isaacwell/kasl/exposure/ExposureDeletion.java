package dev.isaacwell.kasl.exposure;

import java.time.Instant;
import java.util.function.LongFunction;
import org.jspecify.annotations.Nullable;

/**
 * 숨긴 글을 관리자가 지우는 방법({@link ExposureSource#deletion}). 둘 중 하나를 꼭 고른다.
 * <ul>
 * <li>{@link #onScreen}: 지울 수 있는 관리 화면이 있으면 그 화면으로 보낸다.
 * <li>{@link OnFindings}: 그런 화면이 없으면 노출 점검 화면에서 바로 지운다.
 * </ul>
 *
 * <p>
 * "없음"은 고를 수 없다. 지울 방법이 없으면, 작성자가 고치지 않은 글은 개인정보를 둔 채 다시 공개하는 선택만 남는다.
 */
public sealed interface ExposureDeletion {

    /**
     * 그 글의 관리 화면에서 지운다. 노출 점검 화면은 그 화면으로 보낸다.
     *
     * @param path
     *            글의 id → 그 글을 지울 수 있는 관리 화면의 주소(관리자 주소 아래, 예: {@code /comments/3})
     */
    static ExposureDeletion onScreen(LongFunction<String> path) {
        return new OnScreen(path);
    }

    /**
     * 관리 화면이 있는 종류. {@link #onScreen}으로 만든다.
     *
     * @param path
     *            글의 id → 관리 화면의 주소
     */
    record OnScreen(LongFunction<String> path) implements ExposureDeletion {
    }

    /**
     * 관리 화면이 없는 종류: 노출 점검 화면에서 바로 지운다.
     *
     * <p>
     * 지우기 전의 확인은 코어가 한다. 구현은 묻지 않는다: 관리자의 권한({@link #menu}), 이 글이나 이 글의 댓글에 처리 중인 신고가 있으면 거부(409), 근거가 "기타"인 자동 삭제 보류가
     * 덮으면 사유를 보류의 감사 기록에도 남기기, 지운 뒤 정말 없어졌는지({@link ExposureSource#state}가 {@code GONE}), 점검 행 지우기, 쓴 회원에게
     * 알리기({@link ExposureAuthorNotifier}), 감사 기록.
     */
    non-sealed interface OnFindings extends ExposureDeletion {

        /**
         * 이 글을 다루는 관리자 메뉴. 그 메뉴의 삭제 권한이 있어야 지운다(노출 점검 메뉴의 수정 권한만으로는 지우지 못한다). 메뉴가 없는 기능은 {@code null}이고 최고관리자만 지운다.
         * 등록되지 않았거나 삭제 동작이 없는 메뉴면 앱이 시작하지 않는다.
         */
        @Nullable
        String menu();

        /** 지운 뒤에 되돌릴 수 있는지(휴지통 등). 확인 창이 그대로 알린다. */
        boolean restorable();

        /**
         * 무엇이 함께 지워지는지(첨부, 댓글 등), 되돌릴 수 있으면 어떻게 되돌리는지를 알리는 문장의 메시지 키. 확인 창에 보인다. 문구가 없으면 앱이 시작하지 않는다.
         */
        String noticeKey();

        /**
         * 그 글의 지금 제목과 본문. 관리 화면이 없는 글은 관리자가 내용을 확인할 자리가 노출 점검 화면의 [내용 보기]뿐이다. 숨긴 글도 돌려준다(작성자가 고친 내용을 보고 다시 공개할지 정한다).
         * 없는 글이거나 다른 까닭(신고에 따른 조치, 보호자 동의 대기 등)으로 닫은 글이면 {@code null}이고, 화면은 이미 보이지 않는 글이라 열 수 없다고 알린다. 목록을 그릴 때도 부른다.
         */
        @Nullable
        Content content(long id);

        /** 그 글을 쓴 회원과 쓴 때(쓴 회원에 걸린 자동 삭제 보류가 이 글을 덮는지 보고, 지운 뒤 그 회원에게 알린다). 회원이 쓴 글이 아니거나 없는 글이면 {@code null}. */
        @Nullable
        Author author(long id);

        /**
         * 지운다. 기능의 기존 삭제 경로를 그대로 부른다: 첨부 연결을 풀고, 글에 딸린 것이 지워지게 알리고({@code ContentPurges.purged}), 다시 적용 기록을 남긴다. 부른 쪽의
         * 트랜잭션 안에서 돈다.
         *
         * @throws dev.isaacwell.kasl.core.NotFoundException
         *             없는 글
         * @throws dev.isaacwell.kasl.core.ConflictException
         *             노출로 숨긴 글이 아니거나 기능의 사정으로 지울 수 없을 때. 문구가 관리자에게 보인다
         */
        void delete(long id);
    }

    /**
     * 관리자가 확인할 글의 내용.
     *
     * @param title
     *            제목. 제목이 없는 종류면 {@code null}
     * @param body
     *            본문. 글자만 담는다(HTML 본문이면 글자로 바꿔 담는다)
     */
    record Content(@Nullable String title, String body) {
    }

    /**
     * 글을 쓴 회원과 쓴 때.
     *
     * @param memberId
     *            회원의 id
     * @param writtenAt
     *            쓴 때
     */
    record Author(long memberId, Instant writtenAt) {
    }
}
