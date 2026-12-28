package dev.isaacwell.kasl.devtools.core;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * 도구가 도는 저장소.
 *
 * <p>
 * 실행 스크립트(KASL 저장소 루트의 {@code kasl-repo}·{@code kasl-repo.cmd}, 사이트 저장소 루트의 {@code kasl}·{@code kasl.cmd})가 환경 변수
 * {@code KASL_DEV_ROOT}로 저장소 루트를 준다. 없으면 작업 폴더에서 위로 올라가며 {@code settings.gradle.kts}가 있는 폴더를 찾는다.
 *
 * @param root
 *            저장소 루트(절대 경로)
 * @param kind
 *            KASL 저장소인가, 사이트 저장소인가
 */
public record Workspace(Path root, Kind kind) {

    /** KASL 저장소 안의 새 사이트 템플릿 원본(kasl-new-site). 사이트를 만드는 템플릿이다. */
    public static final String SITE_TEMPLATE = "tools/kasl-new-site/src/main/site-template";

    /** 루트를 주는 환경 변수. 실행 스크립트가 정한다. */
    public static final String ROOT_ENV = "KASL_DEV_ROOT";

    /** 저장소의 종류. */
    public enum Kind {
        /** KASL 저장소(코어, 사이트 템플릿 원본, 검사). */
        KASL,
        /** KASL 생성기로 만든 사이트 저장소. */
        SITE,
        /** 알 수 없다(저장소 밖에서 돌림). */
        UNKNOWN
    }

    public static Workspace detect(Map<String, String> env, Path cwd) {
        String given = env.get(ROOT_ENV);
        if (given != null && !given.isEmpty()) {
            Path root = cwd.resolve(given)
                    .toAbsolutePath()
                    .normalize();
            return new Workspace(root, kindOf(root));
        }
        for (Path dir = cwd.toAbsolutePath()
                .normalize(); dir != null; dir = dir.getParent()) {
            if (Files.isRegularFile(dir.resolve("settings.gradle.kts"))) {
                Kind kind = kindOf(dir);
                if (kind != Kind.UNKNOWN) {
                    return new Workspace(dir, kind);
                }
            }
        }
        return new Workspace(cwd.toAbsolutePath()
                .normalize(), Kind.UNKNOWN);
    }

    static Kind kindOf(Path root) {
        // KASL 저장소: 코어와 새 사이트 생성기의 템플릿 원본이 함께 있다
        if (Files.isDirectory(root.resolve("backend/kasl-core")) && Files.isDirectory(root.resolve(SITE_TEMPLATE))) {
            return Kind.KASL;
        }
        // 사이트 저장소: KASL 저장소가 아니고 Gradle 설정과 백엔드 설정 파일이 있다. 실행 스크립트(kasl)는 upgrade가 되살려야 하는 관리 파일이라
        // 판정에 쓰지 않는다. 배포 템플릿(deploy/)은 권장 인프라를 쓰는 사이트에만 있어 보지 않는다. 데모(examples/demo-site)에는
        // settings.gradle.kts가 없어 사이트로 잡히지 않는다
        if (Files.isRegularFile(root.resolve("settings.gradle.kts"))
                && Files.isRegularFile(root.resolve(SiteCode.APPLICATION_YAML))) {
            return Kind.SITE;
        }
        return Kind.UNKNOWN;
    }

    /** {@code <루트>/build}. 기록과 상태 파일은 이 아래에 둔다. */
    public Path buildDir() {
        return root.resolve("build");
    }
}
