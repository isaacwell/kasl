package dev.isaacwell.kasl.devtools.core;

import java.util.Set;

/**
 * {@code ./kasl <경로> [인자…]}의 명령 하나. 경로는 낱말 1~3개를 빈칸 하나로 띄운 것이다(예: {@code check deploy}).
 *
 * <p>
 * 명령은 제공자({@link CommandProvider})의 목록 한 곳에 등록한다. 등록 키는 (경로, 작업 트리 종류)다: 같은 경로라도 {@link #workspaces()}가 겹치지 않으면 함께
 * 등록된다(KASL 저장소의 {@code pull images}와 사이트의 {@code pull images}). 디스패처는 지금 작업 트리의 종류에 맞는 것만 쓴다. 등록하는 법은 README의 "명령
 * 더하기"를 본다.
 */
public interface Command extends CommandAction {

    /** 명령 경로. 소문자 낱말 1~3개를 빈칸 하나로 띄운다. */
    String name();

    /** {@code ./kasl --list}와 {@code ./kasl help}에 찍는 한 줄 설명. */
    String summary();

    /** {@code ./kasl help <경로>}에 찍는 사용법(여러 줄이어도 된다). 기본은 {@link #summary()}다. */
    default String usage() {
        return summary();
    }

    /** {@code ./kasl help}에서 이 명령을 넣는 구역. */
    Section section();

    /**
     * 이 명령을 쓸 수 있는 작업 트리의 종류({@link Workspace.Kind#KASL}, {@link Workspace.Kind#SITE}). 비어 있거나
     * {@link Workspace.Kind#UNKNOWN}이 들어 있으면 디스패처가 시작하지 않는다. 기본값을 두지 않는다: 사이트 명령이 KASL 저장소에서 그대로 실행되는 실수를 등록에서 막는다.
     */
    Set<Workspace.Kind> workspaces();

    /** 목록({@code --list}, {@code help})에서 숨기는가. 숨겨도 실행되고 {@code help <명령 그룹>}에는 보인다. */
    default boolean hidden() {
        return false;
    }
}
