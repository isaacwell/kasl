package dev.isaacwell.kasl.core.internal;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import dev.isaacwell.kasl.i18n.KaslLocales;
import java.io.EOFException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.stream.Stream;
import org.apache.catalina.connector.ClientAbortException;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.slf4j.LoggerFactory;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.http.converter.HttpMessageNotWritableException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;

/** 방문자가 연결을 끊은 예외와, 앱이 바깥 서비스를 부르다 끊긴 예외의 구분. */
class VisitorDisconnectTest {

    private final Logger logger = (Logger) LoggerFactory.getLogger(KaslExceptionHandler.class);

    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();

    private @Nullable Level previousLevel;

    @BeforeEach
    void captureLogs() {
        previousLevel = logger.getLevel();
        logger.setLevel(Level.DEBUG);
        logs.start();
        logger.addAppender(logs);
    }

    @AfterEach
    void restoreLogs() {
        logger.detachAppender(logs);
        logger.setLevel(previousLevel);
    }

    static Stream<Named<Exception>> visitorDisconnects() {
        IOException reset = new IOException("Connection reset by peer");
        return Stream.of(
                Named.of("응답을 보내는 도중", new ClientAbortException(reset)),
                Named.of("JSON을 작성하는 도중",
                        new HttpMessageNotWritableException("작성 실패", new ClientAbortException(reset))),
                Named.of("비동기 응답", new AsyncRequestNotUsableException("ServletOutputStream failed to write", reset)));
    }

    static Stream<Named<Exception>> outboundDisconnects() {
        IOException reset = new IOException("Connection reset by peer");
        return Stream.of(
                Named.of("RestClient 호출", new ResourceAccessException("I/O error", reset)),
                Named.of("저장소에서 읽기", new UncheckedIOException(reset)),
                Named.of("메일 서버", new IllegalStateException("메일 발송 실패", new EOFException())),
                Named.of("깨진 파이프", new IOException("Broken pipe")));
    }

    @ParameterizedTest
    @MethodSource("visitorDisconnects")
    @DisplayName("방문자가 연결을 끊으면 응답을 작성하지 않고 DEBUG로만 남긴다")
    void handleOther_visitorDisconnected_logsDebugWithoutResponse(Exception exception) throws Exception {
        // Given & When
        MockHttpServletResponse response = handle(exception);

        // Then
        assertThat(logs.list).extracting(ILoggingEvent::getLevel)
                .containsExactly(Level.DEBUG);
        assertThat(response.getContentAsByteArray()).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("outboundDisconnects")
    @DisplayName("앱이 바깥 서비스를 부르다 끊긴 오류는 ERROR로 남기고 500으로 답한다")
    void handleOther_outboundDisconnected_logsErrorAndAnswers(Exception exception) throws Exception {
        // Given & When
        MockHttpServletResponse response = handle(exception);

        // Then
        assertThat(logs.list).extracting(ILoggingEvent::getLevel)
                .containsExactly(Level.ERROR);
        assertThat(response.getStatus()).isEqualTo(500);
    }

    private static MockHttpServletResponse handle(Exception exception) throws IOException {
        StaticMessageSource messages = new StaticMessageSource();
        messages.setUseCodeAsDefaultMessage(true);
        KaslLocales locales = new KaslLocales("ko", List.of("ko"));
        MockHttpServletResponse response = new MockHttpServletResponse();
        new KaslExceptionHandler(new ProblemResponseWriter(messages, locales), messages, locales)
                .handleOther(exception, new MockHttpServletRequest("GET", "/api/public/items"), response);
        return response;
    }
}
