package dev.isaacwell.kasl.test.internal;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.filter.ThresholdFilter;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.Appender;
import ch.qos.logback.core.filter.Filter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.junit.platform.engine.support.descriptor.ClassSource;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.TestPlan;
import org.slf4j.LoggerFactory;
import org.springframework.boot.logging.LoggingSystemProperty;

/**
 * 테스트 클래스마다 로그가 모두 출력되는 상태에서 시작하게 한다.
 *
 * <p>
 * Spring Boot는 앱의 {@code logging.threshold.*} 설정을 JVM의 시스템 속성으로 옮기고, 이미 있는 속성은 덮어쓰지 않으며, 앱을 닫아도 삭제하지 않는다. 그래서 콘솔에 경고
 * 이상만 출력하는 앱(조건 보고 모드 등)을 한 번 실행하면 같은 JVM에서 뒤에 실행되는 모든 테스트의 INFO 로그가 사라진다. 로그가 있어야 하는 테스트는 실행 순서에 따라 실패하고, "로그에 비밀 값이
 * 없다"를 확인하는 테스트는 로그를 보지 못한 채 통과한다.
 *
 * <p>
 * JUnit이 {@code META-INF/services}로 찾아 실행하므로 테스트에서 지정할 것이 없다. 테스트를 시작할 때 지정한 값(JVM 인자)은 유지한다.
 */
public final class LogOutputRestorer implements TestExecutionListener {

    private static final List<String> THRESHOLDS = List.of(
            LoggingSystemProperty.CONSOLE_THRESHOLD.getEnvironmentVariableName(),
            LoggingSystemProperty.FILE_THRESHOLD.getEnvironmentVariableName());

    private final Map<String, @Nullable String> initial = new HashMap<>();

    /** JUnit이 생성한다. */
    public LogOutputRestorer() {
    }

    @Override
    public void testPlanExecutionStarted(TestPlan testPlan) {
        remember();
    }

    /** 중첩 클래스에서는 복원하지 않는다: 바깥 클래스가 실행해 둔 앱의 설정일 수 있다. */
    @Override
    public void executionStarted(TestIdentifier test) {
        if (test.getSource()
                .filter(ClassSource.class::isInstance)
                .map(ClassSource.class::cast)
                .filter(source -> source.getJavaClass()
                        .getEnclosingClass() == null)
                .isPresent()) {
            restore();
        }
    }

    void remember() {
        THRESHOLDS.forEach(name -> initial.put(name, System.getProperty(name)));
    }

    void restore() {
        boolean changed = false;
        for (String name : THRESHOLDS) {
            String value = initial.get(name);
            if (Objects.equals(value, System.getProperty(name))) {
                continue;
            }
            changed = true;
            if (value == null) {
                System.clearProperty(name);
            } else {
                System.setProperty(name, value);
            }
        }
        if (changed) {
            removeThresholdFilters();
        }
    }

    /** 이미 구성된 출력 대상에서 출력 수준의 제한만 제거한다. 로그 설정을 처음부터 다시 구성하면 캐시된 앱의 로거별 수준({@code logging.level.*})까지 사라진다. */
    private static void removeThresholdFilters() {
        if (!(LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME) instanceof Logger root)) {
            return;
        }
        Iterator<Appender<ILoggingEvent>> appenders = root.iteratorForAppenders();
        while (appenders.hasNext()) {
            Appender<ILoggingEvent> appender = appenders.next();
            List<Filter<ILoggingEvent>> kept = new ArrayList<>(appender.getCopyOfAttachedFiltersList());
            if (kept.removeIf(ThresholdFilter.class::isInstance)) {
                appender.clearAllFilters();
                kept.forEach(appender::addFilter);
            }
        }
    }
}
