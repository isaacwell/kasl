package dev.isaacwell.kasl.devtools.core;

import java.util.List;

/**
 * 명령 제공자 하나. 진입점({@code KaslDevtools})이 {@code ServiceLoader}로 클래스패스의 제공자를 모두 찾는다: 프레임워크의 명령(kasl-devtools)과, 사이트가
 * {@code kaslInfra=recommended}일 때만 받는 권장 인프라의 명령이 따로 등록된다. 프레임워크는 권장 인프라의 명령을 이름으로도 부르지 않는다.
 *
 * <p>
 * 등록: 구현 클래스의 이름을 {@code META-INF/services/dev.isaacwell.kasl.devtools.core.CommandProvider}에 한 줄로 적는다. 구현에는 인자 없는
 * public 생성자가 있어야 한다. 여러 제공자의 명령이 (경로, 작업 트리 종류)로 겹치면 진입점이 시작하지 않는다({@link Dispatcher}).
 */
public interface CommandProvider {

    /** 이 제공자의 명령. 이 목록의 차례가 {@code --list}의 차례이고 {@code help}의 구역 안 차례다. */
    List<Command> commands();

    /** {@code --list}·{@code help}에서 제공자의 차례(작은 것이 앞). 같으면 클래스 이름 순. 프레임워크는 0, 권장 인프라는 100. */
    default int order() {
        return 100;
    }
}
