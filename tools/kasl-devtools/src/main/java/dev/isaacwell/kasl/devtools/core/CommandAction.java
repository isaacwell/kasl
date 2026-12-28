package dev.isaacwell.kasl.devtools.core;

import java.util.List;

/**
 * 명령이 하는 일. 등록하는 명령({@link Command})이 이것을 갖고, 한 클래스를 여러 경로에 고정 인자로 나눠 등록할 때({@link Alias})는 대상 클래스가 이것만 구현해도 된다.
 */
@FunctionalInterface
public interface CommandAction {

    /**
     * 명령을 실행한다.
     *
     * @param args
     *            명령 경로 뒤의 인자
     * @return 종료 코드({@link Exit})
     * @throws DevToolException
     *             알림과 종료 코드로 멈출 때
     */
    int run(Context context, List<String> args) throws Exception;
}
