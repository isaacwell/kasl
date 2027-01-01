package dev.isaacwell.kasl.autoconfigure.internal;

import java.time.Duration;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.apache.catalina.connector.Connector;
import org.apache.coyote.AbstractProtocol;
import org.apache.tomcat.util.threads.ThreadPoolExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.tomcat.TomcatWebServer;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ApplicationContext;
import org.springframework.context.SmartLifecycle;

/**
 * 앱을 종료할 때 처리를 마친 요청의 응답이 모두 전송된 뒤에 웹 서버를 중지한다.
 *
 * <p>
 * Spring Boot의 정상 종료(graceful shutdown)는 서블릿이 처리 중인 요청의 수만 확인한다. 톰캣은 서블릿이 반환된 뒤에 응답을 소켓으로 전송하므로, 그 사이에 정상 종료가 완료되면 웹
 * 서버가 연결을 닫고 작업 스레드를 중단해 처리를 마친 요청의 응답이 유실된다. 배포할 때 이전 앱에 남은 요청에서 발생하고, 데이터는 저장되었는데 방문자는 오류를 받는다.
 *
 * <p>
 * 그래서 정상 종료 단계와 웹 서버 중지 단계 사이에서 톰캣의 작업 스레드가 맡은 일이 없어질 때까지 기다린다. 응답의 전송은 작업 스레드가 끝내므로 전송이 끝나면 바로 다음 단계로 넘어간다. 연결의 수로
 * 확인하지 않는 이유: 앞단 프록시가 재사용하려고 열어 둔 유휴 연결은 정상 종료를 시작해도 keep-alive 시간(기본 20초)까지 남아 종료가 그만큼 늦어진다.
 */
public final class ResponseSendingGuard implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(ResponseSendingGuard.class);

    /** 기다리는 시간의 상한. 정상 종료의 제한 시간을 넘긴 요청이 남아 있어도 종료를 이 시간보다 더 늦추지 않는다. */
    private static final Duration LIMIT = Duration.ofSeconds(5);

    /** 작업의 수를 알 수 없는 실행기(가상 스레드 등)에서 연결이 닫히기를 기다리는 시간의 상한. 유휴 연결이 있으면 이 시간을 모두 기다린다. */
    private static final Duration CONNECTIONS_LIMIT = Duration.ofSeconds(1);

    private static final long INTERVAL_MILLIS = 10;

    private final ApplicationContext context;

    private volatile boolean running;

    /**
     * @param context
     *            웹 서버를 가진 앱의 컨텍스트. 웹 서버가 없으면(MockMvc 테스트) 아무것도 하지 않는다
     */
    public ResponseSendingGuard(ApplicationContext context) {
        this.context = context;
    }

    @Override
    public void start() {
        running = true;
    }

    @Override
    public void stop() {
        running = false;
        if (context instanceof WebServerApplicationContext webContext
                && webContext.getWebServer() instanceof TomcatWebServer server) {
            Arrays.stream(server.getTomcat()
                    .getServer()
                    .findServices())
                    .flatMap(service -> Arrays.stream(service.findConnectors()))
                    .forEach(ResponseSendingGuard::awaitSent);
        }
    }

    private static void awaitSent(Connector connector) {
        if (connector.getProtocolHandler() instanceof AbstractProtocol<?> protocol
                && protocol.getExecutor() instanceof ThreadPoolExecutor executor) {
            // 대기열에 있는 작업과 실행 중인 작업을 모두 센다
            if (!await(() -> executor.getSubmittedCount() == 0)) {
                log.warn("응답을 전송하지 못한 요청이 남아 있지만 웹 서버를 중지합니다");
            }
            return;
        }
        connector.getProtocolHandler()
                .awaitConnectionsClose(CONNECTIONS_LIMIT.toMillis());
    }

    /** 상한까지 기다린다. 조건을 만족하면 true다. */
    private static boolean await(BooleanSupplier done) {
        long deadline = System.nanoTime() + LIMIT.toNanos();
        while (!done.getAsBoolean()) {
            if (System.nanoTime() - deadline >= 0) {
                return false;
            }
            try {
                TimeUnit.MILLISECONDS.sleep(INTERVAL_MILLIS);
            } catch (InterruptedException e) {
                Thread.currentThread()
                        .interrupt();
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    /** 큰 값부터 중지하므로 정상 종료 단계의 바로 다음이고 웹 서버 중지 단계보다 앞이다. */
    @Override
    public int getPhase() {
        return WebServerApplicationContext.GRACEFUL_SHUTDOWN_PHASE - 1;
    }

    /** 웹 서버와 마찬가지로 컨텍스트를 잠시 멈출 때는 중지하지 않는다. */
    @Override
    public boolean isPauseable() {
        return false;
    }
}
