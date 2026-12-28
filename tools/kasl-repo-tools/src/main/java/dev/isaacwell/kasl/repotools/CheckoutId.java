package dev.isaacwell.kasl.repotools;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.HostLocks;

/**
 * 이 저장소 작업 트리(checkout)를 구분하는 이름. 개발용 컨테이너·볼륨은 PC 전체에서 이름이 하나뿐이다. 같은 PC의 다른 작업 트리(다른 worktree,
 * {@code check all --clean-clone}의 복제본)가 함께 띄워도 겹치지 않게 이름에 붙인다.
 *
 * <p>
 * 작업 트리 루트의 절대 경로(심볼릭 링크를 푼 것)를 SHA-256으로 줄인 소문자 16진수 {@value #LENGTH}글자다. 같은 작업 트리에서는 늘 같아서, 따로 실행한 명령끼리(예:
 * {@code demo start}, {@code demo stop}) 자기 것을 다시 찾는다. 상태 폴더는 작업 트리의 {@code build/} 아래라 원래 겹치지 않는다. 같은 작업 트리 안에서 겹치는
 * 실행은 명령마다 잠금으로 막는다.
 */
public final class CheckoutId {

    /** 글자 수. */
    public static final int LENGTH = 8;

    private CheckoutId() {
    }

    /** 작업 트리 루트의 id. */
    public static String of(Path root) {
        Path absolute = root.toAbsolutePath()
                .normalize();
        try {
            absolute = absolute.toRealPath();
        } catch (IOException e) {
            // 아직 없는 경로(테스트): 정규화한 절대 경로를 쓴다
        }
        return hash(absolute.toString());
    }

    /** 경로 글자의 해시 앞 {@value #LENGTH}글자. */
    static String hash(String path) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(path.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of()
                    .formatHex(digest)
                    .substring(0, LENGTH);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 개발용 컨테이너·볼륨 이름의 접두어 {@code <사이트>-<작업 트리 id>}(예: {@code demoe2e-1a2b3c4d}). */
    public static String names(String site, Path root) {
        return site + "-" + of(root);
    }

    /** 작업 트리마다 하나인 잠금의 이름 {@code <잠금>-<작업 트리 id>}. */
    static String lockName(String lock, Path root) {
        return lock + "-" + of(root);
    }

    /**
     * 이 작업 트리에서 그 명령이 한 번에 하나만 돌게 잠금을 잡아 프로세스가 끝날 때까지 쥔다({@link HostLocks}, 프로세스가 죽으면 OS가 푼다). 다른 실행이 쥐고 있으면 기다리지 않고
     * 멈춘다. 다른 작업 트리의 실행과는 이름이 달라 서로 막지 않는다.
     *
     * @param lock
     *            잠금의 이름(파일 이름에 쓸 수 있는 글자)
     * @param command
     *            알림에 적을 명령
     */
    public static void lockOrFail(String lock, String command, Path root) {
        if (!HostLocks.holdUntilExit(lockName(lock, root))) {
            throw DevToolException.fail(busyMessage(command));
        }
    }

    /** 잠금을 잡지 못했을 때의 알림. */
    static String busyMessage(String command) {
        return "이 작업 트리에서 다른 " + command + " 실행이 이미 진행 중입니다(다른 터미널, check all). 그 실행이 끝난 뒤에 다시 실행하세요";
    }
}
