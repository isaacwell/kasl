package dev.isaacwell.kasl.repotools;

import static org.junit.jupiter.api.Assumptions.abort;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.condition.OS;

/**
 * 테스트가 심볼릭 링크를 만들 때 쓰는 입구.
 *
 * <p>
 * Windows는 개발자 모드가 꺼져 있고 관리자 권한이 없으면 심볼릭 링크를 만들지 못한다({@code ERROR_PRIVILEGE_NOT_HELD}, "클라이언트가 필요한 권한을 가지고 있지 않습니다").
 * 그런 PC에서는 이유를 적고 테스트를 건너뛴다(Gradle 테스트 로그에 SKIPPED). 리눅스·macOS는 늘 만들 수 있으므로 실패를 그대로 던진다.
 */
public final class SymbolicLinks {

    /** 링크를 만드는 동작. 테스트가 실패를 흉내 낼 때 바꿔 끼운다. */
    @FunctionalInterface
    interface Creator {

        Path create(Path link, Path target) throws IOException;
    }

    private SymbolicLinks() {
    }

    /**
     * {@link Files#createSymbolicLink}와 같다. 이 OS({@link OS#current()}, 모르는 OS면 null)를 본다. Windows에서 권한이 없어 만들지 못하면 테스트를
     * 건너뛴다.
     */
    public static Path create(Path link, Path target) throws IOException {
        return create(link, target, OS.current(), Files::createSymbolicLink);
    }

    static Path create(Path link, Path target, @Nullable OS os, Creator creator) throws IOException {
        try {
            return creator.create(link, target);
        } catch (FileSystemException e) {
            if (os != OS.WINDOWS || e instanceof FileAlreadyExistsException || e instanceof NoSuchFileException) {
                throw e;
            }
            return abort("이 PC는 심볼릭 링크를 만들 수 없습니다(Windows는 개발자 모드를 켜면 됩니다): " + e.getMessage());
        }
    }
}
