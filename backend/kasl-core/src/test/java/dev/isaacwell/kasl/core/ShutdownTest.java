package dev.isaacwell.kasl.core;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.KaslTestDatabase;
import dev.isaacwell.kasl.testapp.TestApplication;
import jakarta.servlet.Filter;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import org.apache.catalina.connector.Request;
import org.apache.catalina.connector.Response;
import org.apache.catalina.valves.ValveBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.Banner;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.Ordered;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 무중단 배포가 이전 앱에 SIGTERM을 보낼 때의 동작. SIGTERM을 받은 앱은 종료 훅에서 컨텍스트를 닫으므로 컨텍스트를 닫아 확인한다.
 *
 * <p>
 * 톰캣은 서블릿의 처리가 끝난 뒤에 응답을 소켓으로 전송한다. Spring Boot의 정상 종료는 서블릿의 처리만 기다리므로, 전송을 일부러 늦춰 그 사이에 연결을 닫지 않는지도 함께 확인한다.
 */
class ShutdownTest {

    @TempDir
    static Path tempDir;

    @Test
    @DisplayName("종료를 시작해도 진행 중인 요청은 DB를 사용하는 처리와 응답의 전송까지 마친 뒤 앱이 종료된다")
    void close_requestInProgress_completesBeforeShutdown() throws Exception {
        // Given
        KaslTestDatabase database = KaslPostgres.shared()
                .createEmptyDatabase();
        database.bootstrap();
        database.migrate();
        ConfigurableApplicationContext app = new SpringApplicationBuilder(TestApplication.class,
                SlowConfiguration.class).bannerMode(Banner.Mode.OFF)
                .run(database.commandLineArgs(tempDir)
                        .toArray(String[]::new));
        Slow slow = app.getBean(Slow.class);
        String port = app.getEnvironment()
                .getRequiredProperty("local.server.port");
        try (HttpClient client = HttpClient.newHttpClient()) {
            CompletableFuture<HttpResponse<String>> response = client.sendAsync(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/slow"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            boolean started = slow.started.await(30, TimeUnit.SECONDS);

            // When
            CompletableFuture<Void> closing = CompletableFuture.runAsync(app::close);
            boolean closingStarted = slow.closing.await(30, TimeUnit.SECONDS);
            // 종료를 시작한 뒤에도 요청이 남아 있는 동안 앱이 먼저 끝나지 않는지 본다
            Thread.sleep(500);
            boolean closedEarly = closing.isDone();
            slow.release.countDown();
            HttpResponse<String> result = response.get(30, TimeUnit.SECONDS);
            closing.get(60, TimeUnit.SECONDS);

            // Then
            assertThat(List.of(started, closingStarted, closedEarly)).containsExactly(true, true, false);
            assertThat(result.statusCode()).isEqualTo(200);
            assertThat(result.body()).isEqualTo("1");
        } finally {
            slow.release.countDown();
            app.close();
        }
    }

    /** 느린 요청의 진행을 테스트가 정하는 신호. */
    static class Slow {

        private final CountDownLatch started = new CountDownLatch(1);

        private final CountDownLatch closing = new CountDownLatch(1);

        private final CountDownLatch release = new CountDownLatch(1);

        @EventListener
        void onClosed(ContextClosedEvent event) {
            closing.countDown();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class SlowConfiguration {

        @Bean
        Slow slow() {
            return new Slow();
        }

        /** 서블릿의 처리가 끝난 뒤 응답을 전송하기 전에 0.5초를 둔다. Spring Boot가 진행 중인 처리를 확인하는 간격(50ms)보다 충분히 길다. */
        @Bean
        WebServerFactoryCustomizer<TomcatServletWebServerFactory> slowSending() {
            return factory -> factory.addEngineValves(new ValveBase(true) {
                @Override
                public void invoke(Request request, Response response) throws IOException, ServletException {
                    getNext().invoke(request, response);
                    if (request.getRequestURI()
                            .equals("/slow")) {
                        LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(500));
                    }
                }
            });
        }

        /** {@code /slow}에 신호를 기다렸다가 DB를 조회해 응답한다. */
        @Bean
        FilterRegistrationBean<Filter> slowFilter(Slow slow, JdbcClient jdbcClient) {
            FilterRegistrationBean<Filter> registration = new FilterRegistrationBean<>((request, response, chain) -> {
                if (!((HttpServletRequest) request).getRequestURI()
                        .equals("/slow")) {
                    chain.doFilter(request, response);
                    return;
                }
                slow.started.countDown();
                try {
                    slow.release.await(60, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread()
                            .interrupt();
                }
                response.getWriter()
                        .write(String.valueOf(jdbcClient.sql("SELECT 1")
                                .query(Integer.class)
                                .single()));
            });
            registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
            return registration;
        }
    }
}
