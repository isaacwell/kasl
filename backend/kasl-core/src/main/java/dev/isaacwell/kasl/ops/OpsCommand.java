package dev.isaacwell.kasl.ops;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.List;

/**
 * 서버 명령 하나 ({@code docs/manual/operator/05-server-commands.md}).
 *
 * <p>
 * 운영자가 서버에서 {@code kasl-cmd <사이트> <명령> [인자]}로 실행한다. 앱은 {@code --kasl.ops=<명령>}으로 시작해 웹 서버와 예약 작업 없이 명령 하나를 실행하고 종료 코드로
 * 끝난다. 코어와 선택 모듈이 이 인터페이스를 구현한 빈을 등록한다.
 *
 * <ul>
 * <li>상태를 바꾸는 명령({@link #mutating()})은 {@code --reason}이 없으면 실행되지 않고, 실행의 시작과 끝이 감사 로그에 {@code channel = SYSTEM}으로 남는다.
 * 명령이 직접 기록할 필요는 없다.
 * <li>결과는 {@link OpsInvocation#out()}으로만 낸다. 초대·재설정 링크 같은 비밀 값은 로거로 내보내지 않는다. 진행 상황은 로거로 남겨도 된다.
 * <li>트랜잭션은 명령이 스스로 나눈다. 오래 걸리는 명령이 큰 트랜잭션 하나로 돌지 않게 실행기는 트랜잭션을 열지 않는다.
 * </ul>
 */
@ModuleApi
public interface OpsCommand {

    /**
     * 명령 이름(예: {@code replay}). 소문자와 붙임표만 쓴다.
     */
    String name();

    /**
     * 설명의 메시지 키. 명령 목록에 보인다.
     */
    String descriptionKey();

    /**
     * 상태를 바꾸는 명령인지. 바꾸면 사유가 필수이고 감사 로그에 남는다.
     */
    boolean mutating();

    /**
     * 받는 인자. {@code --reason}은 적지 않는다(실행기가 처리한다).
     */
    default List<OpsOption> options() {
        return List.of();
    }

    /**
     * 명령을 실행한다.
     *
     * @return 종료 코드. 성공하면 {@link OpsExitCode#OK}
     */
    int run(OpsInvocation invocation);
}
