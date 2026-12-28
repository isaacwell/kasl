package dev.isaacwell.kasl.devtools.core;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.UnknownHostException;
import java.nio.file.Path;

/**
 * 빈 포트 고르기.
 *
 * <p>
 * 포트를 실제로 열어 보고(재사용 끔) 바로 닫는다. 와일드카드 주소(0.0.0.0)와 루프백(127.0.0.1) 둘 다 열려야 비어 있다고 본다: 다른 프로세스가 어느 한쪽만 듣고 있어도 OS에 따라 다른 쪽이
 * 열리기 때문이다.
 *
 * <p>
 * 고른 포트는 이 프로세스가 끝날 때까지 PC 전체에 예약한다({@link HostLocks}의 {@code ports/port-<번호>.lock}). 고른 뒤 실제로 열기까지(스키마 변경을 마치고 앱이 뜨기까지
 * 수십 초) 사이에 다른 kasl-dev 프로세스({@code check all} 대기열의 동시 작업, 다른 작업 트리의 검사)가 같은 포트를 고르지 않게 하기 위해서다. 예약은 OS의 파일 잠금이라 프로세스가
 * 죽으면 풀린다. 같은 프로세스도 한 번 고른 포트를 다시 고르지 않는다.
 *
 * <p>
 * 연결이 끝나 TIME_WAIT에 있는 포트도 "쓰는 중"으로 볼 수 있다(열기가 실패한다). 건너뛰고 다음 포트를 쓴다.
 */
public final class Ports {

    /** 고르는 포트의 상한. 이 값 이상은 고르지 않는다. */
    public static final int MAX = 65000;

    private Ports() {
    }

    /** 지금 이 PC에서 그 포트를 열 수 있는가. */
    public static boolean isFree(int port) {
        return canBind(wildcard(), port, false) && canBind(loopback(), port, false);
    }

    /**
     * 주소 재사용(SO_REUSEADDR)을 켜고 열 수 있는가. 듣고 있는 프로그램이 없으면 참이고, 끝난 연결이 TIME_WAIT에 남은 포트도 비어 있다고 본다. Tomcat과 Node(Vite)는 듣는
     * 소켓에 주소 재사용을 켜므로 그런 포트를 그대로 연다: Ctrl+C 뒤 바로 다시 실행해도 같은 포트를 쓰게 한다({@code dev}). Windows는 재사용의 뜻이 달라(듣고 있는 포트도 열린다)
     * {@link #isFree(int)}와 같게 본다.
     */
    public static boolean isListenable(int port) {
        boolean reuse = !Os.isWindows();
        return canBind(wildcard(), port, reuse) && canBind(loopback(), port, reuse);
    }

    /**
     * {@code base}부터 올라가며 처음 비어 있는 포트.
     *
     * @throws DevToolException
     *             {@value #MAX}보다 작은 빈 포트가 없으면
     */
    public static int freeFrom(int base) {
        return freeFrom(base, reservations());
    }

    /** {@link #freeFrom(int)}의 예약 폴더를 바꿔 끼운다(테스트용). */
    static int freeFrom(int base, Path reservations) {
        for (int port = base; port < MAX; port++) {
            if (isFree(port) && reserve(reservations, port)) {
                return port;
            }
        }
        throw DevToolException.fail("빈 포트를 찾지 못했습니다");
    }

    /**
     * 사용자가 정한 포트를 쓴다. 비어 있으면 {@link #freeFrom(int)}처럼 PC 전체에 예약하고 참, 다른 프로그램이 쓰고 있거나 다른 kasl-dev 프로세스가 예약했으면 거짓이다. 다른
     * 포트로 바꾸지 않는다(정한 포트가 다르면 사용자가 알린 주소와 어긋난다).
     */
    public static boolean claim(int port) {
        return port > 0 && port < MAX && isListenable(port) && reserve(reservations(), port);
    }

    /**
     * {@link #freeFrom(int)}와 같되 TIME_WAIT에 남은 포트도 쓴다({@link #isListenable(int)}). 듣는 소켓에 주소 재사용을 켜는 서버(Tomcat, Vite)에
     * 준다.
     */
    public static int listenableFrom(int base) {
        for (int port = base; port < MAX; port++) {
            if (isListenable(port) && reserve(reservations(), port)) {
                return port;
            }
        }
        throw DevToolException.fail("빈 포트를 찾지 못했습니다");
    }

    /** 다른 kasl-dev 프로세스가 고르지 않게 이 프로세스가 끝날 때까지 예약한다. 이미 예약돼 있으면 거짓. */
    static boolean reserve(Path reservations, int port) {
        return HostLocks.holdUntilExit(reservations, "port-" + port);
    }

    private static Path reservations() {
        return HostLocks.dir()
                .resolve("ports");
    }

    private static boolean canBind(InetAddress address, int port, boolean reuse) {
        try (ServerSocket socket = new ServerSocket()) {
            socket.setReuseAddress(reuse);
            socket.bind(new InetSocketAddress(address, port));
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static InetAddress wildcard() {
        try {
            return InetAddress.getByAddress(new byte[]{0, 0, 0, 0});
        } catch (UnknownHostException e) {
            throw new IllegalStateException(e);
        }
    }

    private static InetAddress loopback() {
        try {
            return InetAddress.getByAddress(new byte[]{127, 0, 0, 1});
        } catch (UnknownHostException e) {
            throw new IllegalStateException(e);
        }
    }
}
