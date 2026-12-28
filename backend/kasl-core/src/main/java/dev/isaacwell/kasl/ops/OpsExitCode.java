package dev.isaacwell.kasl.ops;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 서버 명령의 종료 코드. 실행 스크립트({@code kasl-cmd})와 복원 스크립트가 이 값으로 성공 여부를 판단한다.
 */
@ModuleApi
public final class OpsExitCode {

    /** 성공. */
    public static final int OK = 0;

    /** 명령이 실패했다. */
    public static final int FAILED = 1;

    /** 사용법이 틀렸다: 모르는 명령, 사유 없음, 모르는 인자, 빠진 인자. 아무것도 실행하지 않았다. */
    public static final int USAGE = 2;

    private OpsExitCode() {
    }
}
