package dev.isaacwell.kasl.devtools.site.services;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.IntPredicate;
import java.util.function.Predicate;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Ports;

/**
 * imaging 원본 포트의 PC 전체 표시. 원본 포트는 {@code services up}이 imaging 컨테이너에 알려 주고 상태 파일에 적지만, 실제로 여는 것은 나중에 뜨는 앱이다. 그사이에는 아무도
 * 듣고 있지 않아 같은 PC의 다른 {@code services up}(다른 사이트, 다른 작업 트리의 검사)이 같은 포트를 고르고, 늦게 뜬 앱이 그 포트를 열지 못해 시작하지 못한다.
 *
 * <p>
 * 그래서 고른 포트마다 표시 파일({@code <폴더>/<포트>}, 내용은 imaging 컨테이너 이름)을 남기고, 다른 컨테이너의 표시가 있고 그 컨테이너가 아직 있으면 그 포트를 고르지 않는다. 컨테이너가
 * 지워지면(down) 표시는 저절로 무효가 된다. 고르기와 컨테이너 만들기는 호출자가 PC 전체 잠금({@link #LOCK}) 안에서 한다.
 */
final class SourcePorts {

    /** 잠금과 표시 폴더의 이름. */
    static final String LOCK = "dev-imaging-source-ports";

    private final Path dir;
    private final Predicate<String> containerExists;
    private final IntPredicate portFree;

    SourcePorts(Path dir, Predicate<String> containerExists) {
        this(dir, containerExists, Ports::isFree);
    }

    SourcePorts(Path dir, Predicate<String> containerExists, IntPredicate portFree) {
        this.dir = dir;
        this.containerExists = containerExists;
        this.portFree = portFree;
    }

    /** {@code base}부터 올라가며 비어 있고 다른 imaging 컨테이너가 표시하지 않은 첫 포트를 골라 {@code owner}의 것으로 표시한다. */
    int claim(int base, String owner) {
        for (int port = base; port < Ports.MAX; port++) {
            if (portFree.test(port) && !takenByOther(port, owner)) {
                mark(port, owner);
                return port;
            }
        }
        throw DevToolException.fail("빈 포트를 찾지 못했습니다");
    }

    /** 포트를 {@code owner}의 것으로 표시한다. */
    void mark(int port, String owner) {
        try {
            Files.createDirectories(dir);
            Files.writeString(dir.resolve(Integer.toString(port)), owner + "\n", StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private boolean takenByOther(int port, String owner) {
        Path file = dir.resolve(Integer.toString(port));
        if (!Files.isRegularFile(file)) {
            return false;
        }
        String marked;
        try {
            marked = Files.readString(file, StandardCharsets.UTF_8)
                    .strip();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return !marked.isEmpty() && !marked.equals(owner) && containerExists.test(marked);
    }
}
