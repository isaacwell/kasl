package dev.isaacwell.kasl.devtools.core;

import java.nio.file.Path;
import java.util.Optional;

import dev.isaacwell.kasl.newsite.SiteCi;

/**
 * 사이트의 {@code gradle.properties}에 적은 {@code kaslCi}(CI를 어디서 돌리는가)를 읽는다. KASL이 관리하는 파일의 목록이 이 값에 따라 달라서
 * {@code ./kasl upgrade}와 {@code upgrade --check}(빌드마다 Gradle 작업 {@code checkKaslManagedFiles}가 부른다)가 이 값이 없거나 모르는 값이면
 * 멈춘다. 값을 파일 유무로 짐작하지 않는다: 워크플로를 지운 것과 CI를 두지 않은 것을 가를 수 없다.
 */
public final class SiteCiSetting {

    /** KASL이 CI 파일을 만들지 않는 값(릴리스 빌드가 검사 통과를 묻는다). */
    public static final String NONE = SiteCi.NONE.value();

    private SiteCiSetting() {
    }

    /** 적힌 값. 없거나 모르는 값이면 빈 값. */
    public static Optional<SiteCi> find(Path root) {
        return Optional
                .ofNullable(SiteCi.of(GradleProperties.get(GradleProperties.of(root), GradleProperties.KASL_CI)));
    }

    /**
     * 적힌 값의 글자({@code github}, {@code forgejo}, {@code none}). 새 사이트 생성기의 형식에 기대지 않는 패키지(release)가 쓴다.
     *
     * @throws DevToolException
     *             없거나 모르는 값이면 받는 값을 안내하는 사용법 오류(2)
     */
    public static String requireValue(Path root) {
        return require(root).value();
    }

    /**
     * 적힌 값.
     *
     * @throws DevToolException
     *             없거나 모르는 값이면 받는 값을 안내하는 사용법 오류(2)
     */
    public static SiteCi require(Path root) {
        String value = GradleProperties.get(GradleProperties.of(root), GradleProperties.KASL_CI);
        SiteCi ci = SiteCi.of(value);
        if (ci == null) {
            throw DevToolException.usage((value == null
                    ? "gradle.properties에 " + GradleProperties.KASL_CI + "가 없습니다."
                    : "gradle.properties의 " + GradleProperties.KASL_CI + "=" + value + "는 모르는 값입니다.")
                    + " 사이트 저장소의 CI를 어디서 돌리는지 지정하세요: " + GradleProperties.KASL_CI
                    + "=github(GitHub Actions) | forgejo(Forgejo Actions) | none(KASL이 CI 파일을 만들지 않음). 지정한 뒤 ./kasl upgrade");
        }
        return ci;
    }
}
