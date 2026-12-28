package dev.isaacwell.kasl.repotools.linuxcheck;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * 리눅스 검사 컨테이너에서 돌릴 명령의 작업 폴더와 입출력 파일. 모두 컨테이너 안의 경로다: 이 PC의 {@link dev.isaacwell.kasl.devtools.core.Proc#dir}·
 * {@code Sink.file}은 이 PC의 파일이라 컨테이너의 작업 폴더에 닿지 않는다.
 *
 * @param dir
 *            작업 폴더({@code cd})
 * @param stdin
 *            표준 입력으로 줄 파일({@code <})
 * @param stdout
 *            표준 출력을 쓸 파일({@code >}, {@code append}면 {@code >>})
 * @param append
 *            표준 출력을 덧붙이는가
 * @param merge
 *            표준 오류도 표준 출력의 파일로 보내는가({@code >파일 2>&1})
 * @param stderr
 *            표준 오류를 쓸 파일({@code 2>})
 */
public record BoxIo(@Nullable BoxPath dir, @Nullable BoxPath stdin, @Nullable BoxPath stdout, boolean append,
        boolean merge, @Nullable BoxPath stderr) {

    /** 아무것도 바꾸지 않는다. */
    public static final BoxIo NONE = new BoxIo(null, null, null, false, false, null);

    public BoxIo in(BoxPath directory) {
        return new BoxIo(directory, stdin, stdout, append, merge, stderr);
    }

    public BoxIo stdinFrom(BoxPath file) {
        return new BoxIo(dir, file, stdout, append, merge, stderr);
    }

    public BoxIo stdoutTo(BoxPath file) {
        return new BoxIo(dir, stdin, file, false, false, stderr);
    }

    public BoxIo appendTo(BoxPath file) {
        return new BoxIo(dir, stdin, file, true, false, stderr);
    }

    /** 표준 출력과 표준 오류를 한 파일로({@code >파일 2>&1}). */
    public BoxIo bothTo(BoxPath file) {
        return new BoxIo(dir, stdin, file, false, true, null);
    }

    public BoxIo stderrTo(BoxPath file) {
        return new BoxIo(dir, stdin, stdout, append, false, file);
    }

    /**
     * {@code box-exec}의 설정 낱말({@code cd=…}, {@code in=…}, {@code out=…}·{@code append=…}·{@code both=…},
     * {@code err=…}).
     */
    List<String> options() {
        List<String> options = new ArrayList<>();
        if (dir != null) {
            options.add("cd=" + dir);
        }
        if (stdin != null) {
            options.add("in=" + stdin);
        }
        if (stdout != null) {
            options.add((merge ? "both=" : append ? "append=" : "out=") + stdout);
        }
        if (stderr != null) {
            options.add("err=" + stderr);
        }
        return options;
    }
}
