package dev.isaacwell.kasl.publishing;

import dev.isaacwell.kasl.files.Owner;
import org.jspecify.annotations.Nullable;

/**
 * 보존한 글을 가진 쪽. 확인 장치({@link ContentPurgeGuard})가 막아 남겨 둔 글의 영구 삭제를 마무리하고, 그동안 관리자에게 보일 내용을 내준다.
 *
 * <p>
 * 휴지통을 쓰는 종류({@code Trashable})는 코어의 휴지통이 맡으므로 기능이 할 일이 없다. <b>휴지통 없이 글을 직접 지우는 기능</b>(회원 글 등)만 빈으로 등록한다: 그런 기능은 지우기 전에
 * {@link ContentPurges#hold}를 부르고, 참이면 글을 지운 것처럼 보이게만 하고 내용을 남긴 뒤 여기서 마무리한다.
 */
public interface HeldPurgeHandler {

    /**
     * 이 종류의 글을 맡는지.
     *
     * @param type
     *            콘텐츠 종류({@code Owner.type})
     */
    boolean handles(String type);

    /**
     * 남겨 둔 글의 영구 삭제를 마무리한다. 확인 장치가 모두 풀린 트랜잭션에서 불린다. 지운 뒤 {@link ContentPurges#purged}를 부른다(직접 지울 때와 같다). 이미 없는 글이면
     * 아무것도 하지 않는다. 여러 번 불려도 결과가 같아야 한다.
     *
     * <p>
     * 파기 기록용 감사 기록({@code content.purge}, {@code hold-released})은 참을 돌려받은 {@link ContentPurges}가 남긴다. 여기서 따로 남기지 않는다.
     *
     * @param owner
     *            남겨 둔 글
     * @return 이번에 지웠으면 참. 이미 없거나 지울 것이 없었으면 거짓
     */
    boolean finishPurge(Owner owner);

    /**
     * 남겨 둔 글의 내용. 그 글을 봐야 판단할 수 있는 관리자 화면(신고 상세)에만 나간다. 내용을 낼 수 없으면 {@code null}.
     *
     * @param owner
     *            남겨 둔 글
     */
    @Nullable
    HeldPurgeContent heldContent(Owner owner);

    /**
     * 남겨 둔 글의 내용.
     *
     * @param title
     *            제목. 없으면 {@code null}
     * @param body
     *            본문(글자만. HTML로 그리지 않는다). 없으면 {@code null}
     */
    record HeldPurgeContent(@Nullable String title, @Nullable String body) {
    }
}
