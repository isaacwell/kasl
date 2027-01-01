package dev.isaacwell.kasl.exposure;

import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * 자기 표를 가진 모듈(댓글 등)이 밤마다의 노출 점검에 글을 내주는 연결 지점. 코어의 콘텐츠 종류 ({@code ContentType})는 코어가 제목 열과 HTML 열을 직접 읽으므로 등록하지 않는다.
 * 모양은 {@code ReportTarget}에 맞췄다. 이름이 규칙에 맞지 않거나 겹치거나, 표시 이름의 문구가 없으면 앱이 시작하지 않는다.
 *
 * <pre>
 * &#64;Bean
 * ExposureSource commentExposureSource(CommentRepository repository, CommentAdmin admin) {
 *     return new CommentExposureSource(repository, admin);
 * }
 * </pre>
 */
public interface ExposureSource {

    /** 종류 이름(감사 기록·파일 소유자와 같은 값, 예: {@code comment}). */
    String type();

    /** 종류 이름의 메시지 키(점검 화면에 보인다). */
    String nameKey();

    /**
     * 점검할 글을 id 순서로 {@code limit}개까지 읽는다. 공개됐거나 곧 공개될 글(공개, 회원 공개, 승인 대기)만 내주고 지운 것·가린 것은 내주지 않는다.
     *
     * @param afterId
     *            이 id보다 큰 것부터(처음은 0)
     * @param limit
     *            최대 수
     */
    List<Item> scan(long afterId, int limit);

    /**
     * 그 글을 가린다(되돌릴 수 있게). 관리자가 "개인정보 노출 점검"에서 [가리기]를 눌렀을 때 부른다. 감사 기록은 노출 점검이 남기므로 모듈은 자기 기록만 남긴다.
     *
     * <p>
     * 회원이나 방문자가 쓴 글이면 다른 사람의 목록과 상세에 글의 자리를 남겨 관리자가 숨긴 사실을 알린다(정보통신망법 제44조의3 ②). 없는 글(404)이라고 하지 않고, 그 자리에 제목·내용·글쓴이와
     * 가린 까닭을 싣지 않는다. 사이트의 종류는 계약 테스트 {@code ExposureHiddenContractTest}({@code kasl-test})를 상속해 확인한다.
     *
     * @return 가리기 전의 상태(50자까지, 예: 승인 대기 댓글의 {@code PENDING}). 코어가 행에 적어 두었다가 {@link #unhide}에 돌려준다. 돌려줄 것이 없으면
     *         {@code null}
     * @throws dev.isaacwell.kasl.core.NotFoundException
     *             없는 글
     * @throws dev.isaacwell.kasl.core.ConflictException
     *             가릴 수 없는 상태
     */
    @Nullable
    String hide(long id);

    /**
     * 가린 것을 가리기 전의 상태로 되돌린다. 승인 대기였던 글은 승인 대기로 돌린다(되돌리기가 승인을 대신하지 않는다). 가린 뒤 다른 처리(삭제, 다른 사유의 숨김 등)가 있었으면 되돌리지 않는다.
     *
     * @param before
     *            {@link #hide}가 돌려준 값
     * @throws dev.isaacwell.kasl.core.ConflictException
     *             가린 상태가 아니거나 가린 뒤 바뀌었음
     */
    void unhide(long id, @Nullable String before);

    /**
     * 그 글의 지금 상태. 밤마다의 점검이 가린 행을 대상과 맞출 때 부른다: 없어졌으면 행을 지우고, 다른 경로로 다시 보이면 행을 처리 전으로 돌리고, 아직 가려져 있으면 그대로 둔다. 가린 행은 대상이
     * 가려져 있는 동안 남는다(작성자가 이유를 보고 고칠 수 있게).
     *
     * @return 없거나 지운 글은 {@link TargetState#GONE}, 가려진 글(노출로 가린 것, 다른 사유로 숨긴 것)은 {@link TargetState#HIDDEN}, 그 밖은
     *         {@link TargetState#VISIBLE}
     */
    TargetState state(long id);

    /**
     * 숨긴 글을 관리자가 지우는 방법. 지울 수 있는 관리 화면이 있으면 {@link ExposureDeletion#onScreen}, 없으면 {@link ExposureDeletion.OnFindings}를
     * 구현해 돌려준다. 늘 같은 값을 돌려준다.
     */
    ExposureDeletion deletion();

    /**
     * 관리자가 {@link ExposureDeletion#onScreen}의 화면에서 글의 내용(제목·본문)을 고쳐 다시 공개할 수 있는지. 숨긴 글의 처리에서 "수정한 뒤 공개"를 그 화면으로 이을지
     * 정한다. 거짓이면 작성자가 고친 뒤에만 고를 수 있다. 볼 수만 있거나 숨김·삭제만 하는 화면이면 거짓이다.
     */
    boolean adminEditable();

    /** 가린 행의 대상이 지금 어떤 상태인지. */
    enum TargetState {

        /** 가려져 있다(휴지통에 있는 것도). 행을 남긴다. */
        HIDDEN,

        /** 가리지 않은 상태다(공개, 승인 대기, 다른 상태로 바뀜). 행을 처리 전으로 돌린다. */
        VISIBLE,

        /** 없거나 지웠다. 행을 지운다. */
        GONE
    }

    /**
     * 점검할 글 하나.
     *
     * @param id
     *            글의 id
     * @param label
     *            목록에 보일 이름(제목 등). 없으면 {@code null}. 코어가 개인정보 패턴을 가려 저장한다
     * @param fields
     *            자리 이름 → 글(HTML이어도 된다)
     */
    record Item(long id, @Nullable String label, Map<String, String> fields) {

        /** 고칠 수 없게 복사한다. */
        public Item {
            fields = Map.copyOf(fields);
        }
    }
}
