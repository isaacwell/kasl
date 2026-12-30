package dev.isaacwell.kasl.devtools.site.rundev;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.LinkIssue;
import dev.isaacwell.kasl.devtools.core.OwnedProcess;

/**
 * {@link RunDev}가 이 PC에 하는 일(프로세스, 포트, 잠금, 개발용 컨테이너). 테스트는 가짜를 끼워 차례와 정리를 본다. 실제는 {@link SystemRunDevHost}.
 */
public interface RunDevHost {

    /** 띄운 프로세스. */
    interface Child {

        long pid();

        boolean alive();

        /** 하위 프로세스까지 끈다(TERM, 기다린 뒤 KILL. Windows는 {@code taskkill /T}). */
        void stop();

        /** pid 파일에 번호와 시작 시각을 적는다(다음 실행이 남은 것을 찾을 때). */
        void recordPid(Path pidFile);
    }

    /**
     * 명령을 돌리고 종료 코드를 받는다.
     *
     * @param log
     *            표준 출력과 표준 오류를 쓸 파일. null이면 화면으로 그대로 흘려보낸다
     */
    int run(List<String> command, Path dir, Map<String, String> env, @Nullable Path log);

    /**
     * 일회용 링크를 발급하는 서버 명령을 돌리고 링크를 모은다. 실패하면 링크를 가린 출력을 기록에 남긴다({@link LinkIssue}).
     *
     * @return 링크. 발급하지 못했으면 빈 목록
     */
    List<String> issueLinks(List<String> command, Path dir, Map<String, String> env, Pattern link, Path log);

    /**
     * 띄우고 바로 돌아온다. 이 도구가 끝날 때(정상 종료, Ctrl+C) 하위 프로세스까지 꺼진다.
     *
     * @param log
     *            출력을 쓸 파일. null이면 화면으로 그대로 흘려보낸다
     */
    Child start(List<String> command, Path dir, Map<String, String> env, @Nullable Path log);

    /** 그 주소가 400 미만으로 답하는가(리다이렉트는 따라가지 않는다). */
    boolean responds(URI uri);

    /** 개발용 컨테이너를 다룬다. 인자는 {@code ServicesCommand}의 것이다({@code up}). */
    void services(List<String> args);

    /** {@code base}부터 빈 포트를 골라 PC 전체에 예약한다. */
    int freePort(int base);

    /** 그 포트를 이미 어떤 프로그램이 듣고 있는가(예약하지 않는다. {@code dev --no-app}의 IDE 앱 포트). */
    boolean listening(int port);

    /** 사용자가 정한 포트를 예약한다. 쓰이고 있으면 거짓. */
    boolean claimPort(int port);

    /** 이 도구가 끝날 때까지 쥐는 잠금. 다른 프로세스가 쥐고 있으면 거짓(기다리지 않는다). */
    boolean lock(String name);

    /** 이 도구의 프로세스 번호. */
    long pid();

    /**
     * 앞선 실행이 남긴 프로세스를 끈다: pid 파일의 프로세스가 살아 있고 적힌 시작 시각이 같으면(명령줄을 아는 OS에서는 명령줄에 {@code marker}도 있어야 한다).
     *
     * @return 본 결과({@link OwnedProcess#stop}). 끈 것은 {@link OwnedProcess.Match#OURS}, 살아 있는데 자기 것임을 보이지 못한 것은
     *         {@link OwnedProcess.Match#UNPROVEN}(끄지 않고 pid 파일도 남긴다)
     */
    OwnedProcess.Lookup stopLeftover(Path pidFile, String marker);

    /**
     * 중단 신호(Ctrl+C·TERM·HUP)를 받았는가. 받았으면 종료 훅이 정리하고 끝내는 중이다: 터미널의 Ctrl+C는 백엔드와 Vite에도 함께 닿아 먼저 끝날 수 있는데, 그것을 실패로 알리지
     * 않는다.
     */
    boolean interrupted();

    void sleep(Duration duration);
}
