package dev.isaacwell.kasl.review;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 사이트 공개 준비 단계 하나의 판정 결과.
 *
 * @param state
 *            상태
 * @param noteKey
 *            상태 글의 메시지 키(예: "작성할 자리 3곳 남음"). 없으면 {@code null}
 * @param noteArguments
 *            상태 글에 끼워 넣을 값. 날짜는 {@code LocalDate} 그대로 준다(화면과 같은 날짜 표기로 바뀐다)
 * @param linkId
 *            갈 화면의 대상 id(예: 초안 문서의 id). 없으면 {@code null}
 */
public record LaunchStepStatus(LaunchStepState state, @Nullable String noteKey, List<Object> noteArguments,
        @Nullable Long linkId) {

    /**
     * 목록을 고칠 수 없게 복사한다.
     */
    public LaunchStepStatus {
        noteArguments = List.copyOf(noteArguments);
    }

    /** 끝낸 단계. */
    public static LaunchStepStatus done() {
        return new LaunchStepStatus(LaunchStepState.DONE, null, List.of(), null);
    }

    /** 할 일인 단계. */
    public static LaunchStepStatus open() {
        return new LaunchStepStatus(LaunchStepState.OPEN, null, List.of(), null);
    }

    /** 기다리는 단계(상태 글 없음). 상태 배지와 이유가 이미 무엇을 기다리는지 말할 때 쓴다 */
    public static LaunchStepStatus waiting() {
        return new LaunchStepStatus(LaunchStepState.WAITING, null, List.of(), null);
    }

    /** 상태 글이 있는 결과. */
    public static LaunchStepStatus of(LaunchStepState state, String noteKey, Object... noteArguments) {
        return new LaunchStepStatus(state, noteKey, List.of(noteArguments), null);
    }

    /** 갈 화면의 대상 id를 붙인 결과. */
    public LaunchStepStatus withLinkId(@Nullable Long id) {
        return new LaunchStepStatus(state, noteKey, noteArguments, id);
    }
}
