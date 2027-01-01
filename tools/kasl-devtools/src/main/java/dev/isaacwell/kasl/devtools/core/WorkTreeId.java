package dev.isaacwell.kasl.devtools.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * 작업 트리를 구분하는 이름 조각. 컨테이너·볼륨·잠금처럼 이름이 PC 전체에서 하나뿐인 것에 붙여, 같은 저장소의 다른 작업 트리(git worktree, 따로 받은 복제본)와 겹치지 않게 한다.
 *
 * <p>
 * 작업 트리 루트의 절대 경로(심볼릭 링크를 푼 것)를 SHA-256으로 줄인 소문자 16진수 {@value #LENGTH}글자다. 같은 작업 트리에서는 늘 같아서, 따로 실행한 명령끼리(예:
 * {@code start}, {@code stop}) 자기 것을 다시 찾는다.
 */
public final class WorkTreeId {

    /** 글자 수. */
    public static final int LENGTH = 8;

    private WorkTreeId() {
    }

    /** 작업 트리 루트의 이름 조각. */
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
}
