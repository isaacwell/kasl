package dev.isaacwell.kasl.autoconfigure.internal;

import dev.isaacwell.kasl.autoconfigure.KaslEnvironment;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.jspecify.annotations.Nullable;

/**
 * 앱이 쓰는 서버 폴더({@code replay/}, {@code export/audit/}) 설정을 시작할 때 확인한다.
 */
public final class ServerDirectories {

    private ServerDirectories() {
    }

    /**
     * 폴더 설정을 확인해 쓸 폴더를 돌려준다.
     *
     * <ul>
     * <li>운영: 설정이 없으면 시작하지 않는다. 폴더가 없어도 시작하지 않는다. 운영의 폴더는 서버에서 마운트한 자리라서, 없을 때 만들어 버리면 마운트가 빠진 채 컨테이너 안의 사라지는 디스크에 쓰게
     * 된다.
     * <li>개발: 설정이 없으면 {@code null}(그 기능을 건너뜀). 폴더가 없으면 만든다.
     * </ul>
     *
     * @param property
     *            설정 이름(오류 문장에 쓴다)
     * @param dir
     *            설정한 폴더
     * @param environment
     *            실행 환경
     */
    public static @Nullable Path resolve(String property, @Nullable Path dir, KaslEnvironment environment) {
        if (dir == null) {
            if (environment == KaslEnvironment.PRODUCTION) {
                throw new IllegalStateException(property + "이 없습니다. 운영 환경에서는 꼭 있어야 합니다"
                        + "(개발 PC와 테스트는 kasl.environment=development로 두세요)");
            }
            return null;
        }
        if (Files.isDirectory(dir)) {
            return dir;
        }
        if (environment == KaslEnvironment.PRODUCTION) {
            throw new IllegalStateException(property + "의 폴더가 없습니다(마운트를 확인하세요): " + dir);
        }
        try {
            return Files.createDirectories(dir);
        } catch (IOException e) {
            throw new UncheckedIOException(property + "의 폴더를 만들 수 없습니다: " + dir, e);
        }
    }
}
