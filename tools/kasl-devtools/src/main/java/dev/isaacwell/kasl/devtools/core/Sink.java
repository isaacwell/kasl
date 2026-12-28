package dev.isaacwell.kasl.devtools.core;

import java.nio.file.Path;

/**
 * 하위 프로세스의 출력(표준 출력이나 표준 오류)을 어디로 보낼지. {@link Proc#stdout(Sink)}, {@link Proc#stderr(Sink)}에 준다.
 *
 * <table>
 * <caption>bash와의 대응</caption>
 * <tr>
 * <th>Sink</th>
 * <th>bash</th>
 * </tr>
 * <tr>
 * <td>{@link #inherit()}</td>
 * <td>그대로(화면)</td>
 * </tr>
 * <tr>
 * <td>{@link #discard()}</td>
 * <td>{@code >/dev/null}</td>
 * </tr>
 * <tr>
 * <td>{@link #capture()}</td>
 * <td>{@code $(…)}</td>
 * </tr>
 * <tr>
 * <td>{@link #file(Path)}</td>
 * <td>{@code >"$log"}</td>
 * </tr>
 * <tr>
 * <td>{@link #append(Path)}</td>
 * <td>{@code >>"$log"}</td>
 * </tr>
 * <tr>
 * <td>{@link #tee(Path)}</td>
 * <td>{@code | tee "$log"}</td>
 * </tr>
 * </table>
 */
public sealed interface Sink {

    /** 이 프로세스의 출력에 그대로 잇는다. */
    record Inherit() implements Sink {
    }

    /** 버린다. */
    record Discard() implements Sink {
    }

    /** 문자열로 모은다({@link ProcResult#stdout()}, {@link ProcResult#stderr()}). {@link ChildOutput}으로 읽는다. */
    record Capture() implements Sink {
    }

    /** 파일에 쓴다. */
    record ToFile(Path path, boolean append) implements Sink {
    }

    /** 화면에 찍으면서 파일에도 쓴다. */
    record Tee(Path path, boolean append) implements Sink {
    }

    static Sink inherit() {
        return new Inherit();
    }

    static Sink discard() {
        return new Discard();
    }

    static Sink capture() {
        return new Capture();
    }

    static Sink file(Path path) {
        return new ToFile(path, false);
    }

    static Sink append(Path path) {
        return new ToFile(path, true);
    }

    static Sink tee(Path path) {
        return new Tee(path, false);
    }
}
