package dev.isaacwell.kasl.devtools.core;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

/**
 * 명령을 다른 곳에서 돌리게 바꾼다({@link Proc#via(Launcher)}). 예: 리눅스 검사 컨테이너의 {@code podman exec}.
 */
@FunctionalInterface
public interface Launcher {

    /**
     * 이 PC에서 띄울 명령.
     *
     * @param command
     *            그곳에서 돌릴 명령
     * @param dir
     *            그곳의 작업 폴더(이 PC의 경로. 없으면 null)
     * @param env
     *            더하거나 바꾼 환경 변수(지운 것은 빠진다)
     */
    List<String> wrap(List<String> command, @Nullable Path dir, Map<String, String> env);
}
