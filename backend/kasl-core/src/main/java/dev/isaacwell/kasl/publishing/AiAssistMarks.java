package dev.isaacwell.kasl.publishing;

import dev.isaacwell.kasl.files.Owner;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * 글마다 AI 도움 여부를 기록하고 읽는 연결 지점. 구현은 AI 모듈({@code kasl-ai})이 빈으로 내놓는다. <b>모듈을 넣지 않은 사이트에는 이 빈이 없으므로</b> 기능은
 * {@code ObjectProvider}로 받는다. 코어는 AI 모듈의 테이블을 참조하지 않는다(선택 모듈이라 없을 수 있다).
 *
 * <p>
 * 기능의 사용법:
 *
 * <ul>
 * <li>저장 요청의 {@code aiAssist}({@link AiAssistClaim})를 {@link #claim}에 넘긴다(저장하는 트랜잭션 안에서).
 * <li>관리자 목록·상세 응답에는 {@link #find}·{@link #findAll}의 값을 싣는다.
 * <li>공개 응답에는 {@link #publicLabel}의 값을 싣는다(사이트 설정에 따라 비어 있을 수 있다).
 * <li>영구 삭제는 코어의 휴지통이 {@link #clear}를 부른다.
 * </ul>
 */
public interface AiAssistMarks {

    /**
     * 그 글이 AI 도움을 받았다고 기록한다. 이미 AI 번역으로 기록된 글은 작성 보조로 낮추지 않는다.
     */
    void mark(Owner owner, AiAssistKind kind);

    /** 그 글이 받은 AI 도움. 없으면 빈 값. */
    Optional<AiAssistKind> find(Owner owner);

    /** 같은 종류 글 여럿의 AI 도움(목록용). 도움이 없는 글은 담지 않는다. */
    Map<Long, AiAssistKind> findAll(String ownerType, Collection<Long> ids);

    /**
     * 공개 응답에 싣는 표시. AI 번역({@code kasl.ai.disclose-translation})과 작성 보조({@code kasl.ai.disclose-writing})는 사이트가 켠 경우에만
     * 나온다(둘 다 기본 끔).
     */
    Optional<AiAssistKind> publicLabel(Owner owner);

    /** 기록을 지운다(글을 영구 삭제할 때). */
    void clear(Owner owner);

    /** 작성 보조 기록만 지운다(사람이 전부 다시 썼을 때). AI 번역 기록은 그대로 둔다. */
    void clearWriting(Owner owner);

    /**
     * 저장 요청의 {@code aiAssist}를 반영한다. {@code null}이면 아무것도 하지 않는다.
     */
    default void claim(Owner owner, @Nullable AiAssistClaim claim) {
        if (claim == AiAssistClaim.WRITING) {
            mark(owner, AiAssistKind.WRITING);
        } else if (claim == AiAssistClaim.NONE) {
            clearWriting(owner);
        }
    }
}
