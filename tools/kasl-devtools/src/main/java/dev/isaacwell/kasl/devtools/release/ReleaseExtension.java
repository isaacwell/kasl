package dev.isaacwell.kasl.devtools.release;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * 릴리스에 이미지나 파일을 더하는 확장점. 프레임워크의 {@code release}는 앱 이미지와 실행 jar만 만든다. 권장 인프라의 개발 도구는 이것으로 pgaudit이 든 DB 이미지를 더한다.
 * {@code ServiceLoader}로 찾는다: 구현 클래스의 이름을
 * {@code META-INF/services/dev.isaacwell.kasl.devtools.release.ReleaseExtension}에 적는다(인자 없는 public 생성자).
 *
 * <p>
 * 차례: build는 앱 이미지와 jar를 만든 뒤 확장마다 {@link #build}를 부르고 돌려받은 줄을 기록 파일 끝에 더한다. verify·scan·load도 앱 이미지 다음에 확장마다 부른다. 확장이
 * 만든 파일은 앱 이미지 파일과 같은 폴더에 두고 기록에는 폴더 없는 이름만 적는다.
 */
public interface ReleaseExtension {

    /** 알림에 쓰는 이름(예: {@code pgaudit DB 이미지}). */
    String name();

    /**
     * 릴리스 빌드에서 더할 것을 만든다.
     *
     * @return 기록 파일에 더할 줄({@code 이름=값}, 이름은 다른 확장·프레임워크의 줄과 겹치지 않게)
     */
    List<String> build(ReleaseBuild build) throws IOException;

    /** 더한 파일이 기록의 체크섬과 같은지 본다. 다르거나 없으면 {@link ReleaseRecord#die}로 멈춘다. */
    void verify(ReleaseRecord record, PrintStream out);

    /** {@code release scan}이 앱 이미지 다음에 검사할 이미지 파일. */
    List<Path> scanArchives(ReleaseRecord record);

    /** 검사용으로 만든 릴리스로 볼 까닭. 없으면 null. load가 이 까닭으로 거부한다. */
    @Nullable
    String testBuildReason(ReleaseRecord record);

    /** 기록을 읽어 미리 확인한다(load가 이미지를 올리기 전). 틀리면 멈춘다. */
    void checkBeforeLoad(ReleaseRecord record);

    /** 더한 이미지를 Podman에 올리고 id가 기록과 같은지 본다. 올린 것을 알리는 줄은 {@code out}에 찍는다. */
    void load(ReleaseRecord record, Containers containers, PrintStream out);

    /** load 뒤에 알릴 다음 할 일(줄들). 없으면 빈 목록. */
    List<String> nextSteps(ReleaseRecord record);
}
