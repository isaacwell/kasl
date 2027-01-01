package dev.isaacwell.kasl.infra.secretspush;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;

import com.sun.management.HotSpotDiagnosticMXBean;
import com.sun.management.VMOption;

import dev.isaacwell.kasl.devtools.core.DevToolException;

/**
 * 보관소를 통째로 읽기 전에 이 JVM이 값을 디스크에 남기거나 바깥에 내주지 않게 실행됐는지 본다. 실행 스크립트(kasl-dev)가 다음 옵션을 준다:
 * {@code -XX:+DisableAttachMechanism}(같은 사용자의 {@code jcmd}가 heap dump를 뜨지 못하게), {@code -XX:-CreateCoredumpOnCrash}(죽어도
 * core 파일을 남기지 않게). heap dump 옵션(OutOfMemoryError·Full GC 앞뒤)과 디버거(jdwp)는 주지 않는다. {@code JAVA_OPTS} 등으로 바꿨으면 보관소를 열지 않고
 * 멈춘다.
 */
final class MemoryGuard {

    /** 옵션 하나와 있어야 하는 값. */
    record Required(String name, String value) {

        /** 명령줄 모양({@code -XX:+이름}, {@code -XX:-이름}). */
        String flag() {
            return "-XX:" + ("true".equals(value) ? "+" : "-") + name;
        }
    }

    static final List<Required> REQUIRED = List.of(new Required("DisableAttachMechanism", "true"),
            new Required("CreateCoredumpOnCrash", "false"), new Required("HeapDumpOnOutOfMemoryError", "false"),
            new Required("HeapDumpBeforeFullGC", "false"), new Required("HeapDumpAfterFullGC", "false"));

    private MemoryGuard() {
    }

    /**
     * 맞지 않는 옵션.
     *
     * @param option
     *            옵션 이름 → 지금 값(모르면 null)
     * @param inputArguments
     *            JVM의 시작 인자({@code -agentlib:jdwp}가 있으면 문제)
     */
    static List<String> problems(Function<String, @Nullable String> option, List<String> inputArguments) {
        List<String> problems = new ArrayList<>();
        for (String argument : inputArguments) {
            if (argument.contains("jdwp")) {
                // 디버거가 붙을 수 있으면 메모리를 그대로 읽을 수 있다
                problems.add(argument + "(디버거 연결)");
            }
        }
        for (Required required : REQUIRED) {
            String value = option.apply(required.name());
            if (!required.value()
                    .equals(value)) {
                problems.add(required.flag() + "(지금 " + (value == null ? "알 수 없음" : value) + ")");
            }
        }
        return problems;
    }

    /**
     * 이 JVM을 본다.
     *
     * @throws DevToolException
     *             옵션이 맞지 않으면 {@code 오류: …}(1)
     */
    static void check() {
        HotSpotDiagnosticMXBean bean = ManagementFactory.getPlatformMXBean(HotSpotDiagnosticMXBean.class);
        require(problems(name -> {
            try {
                VMOption vmOption = bean.getVMOption(name);
                return vmOption.getValue();
            } catch (IllegalArgumentException e) {
                return null;
            }
        }, ManagementFactory.getRuntimeMXBean()
                .getInputArguments()));
    }

    static void require(List<String> problems) {
        if (!problems.isEmpty()) {
            throw DevToolException
                    .fail("오류: 보관소를 열기 전에 중단합니다. 이 명령의 메모리를 디스크에 남기거나 다른 프로그램이 읽지 못하게 하는 JVM 옵션이 누락되었습니다: "
                            + String.join(", ", problems)
                            + ". ./kasl로 실행하고, JAVA_OPTS·KASL_DEV_OPTS에서 이 옵션을 변경하지 마세요");
        }
    }
}
