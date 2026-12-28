package dev.isaacwell.kasl.repotools;

import dev.isaacwell.kasl.devtools.KaslDevtools;

/**
 * {@code ./kasl-repo <경로> [인자…]}. KASL 저장소 루트의 실행 스크립트({@code kasl-repo}, Windows는 {@code kasl-repo.cmd})가 부른다.
 * kasl-devtools의 명령(site, ops)에 이 저장소의 명령({@link RepoCommands})을 잇는다. 같은 경로는 작업 트리 종류로 나뉜다.
 */
public final class KaslDev {

    /** 사용법과 안내에 찍는 프로그램 이름. */
    public static final String PROGRAM = "./kasl-repo";

    private KaslDev() {
    }

    public static void main(String[] args) {
        System.exit(KaslDevtools.run(PROGRAM, RepoCommands.all(), args));
    }
}
