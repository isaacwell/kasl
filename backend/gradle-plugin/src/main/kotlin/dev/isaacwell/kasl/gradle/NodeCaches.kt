package dev.isaacwell.kasl.gradle

import java.io.File

/**
 * Node가 쌓는 캐시의 위치. Node 22.1+의 모듈 컴파일 캐시(npm 등이 `module.enableCompileCache()`로 켠다)와 Playwright 테스트
 * 러너의 변환 캐시는 정하지 않으면 OS 임시 폴더(`/tmp/node-compile-cache`, `/tmp/playwright-transform-cache-<uid>`)에 소스 경로별로
 * 쌓이고 지워지지 않는다. 리눅스 배포판 다수가 `/tmp`를 RAM(tmpfs)으로 쓰므로 작업 트리를 만들고 지울수록 메모리를 먹는다.
 * 저장소(사이트) 루트의 `build/` 아래에 두어 `build/`를 지우면 함께 지워지게 한다.
 *
 * 실행 스크립트(`kasl-repo`·`kasl`과 `.cmd`)가 같은 값을 환경 변수로 주고, 공통 플러그인은 `./gradlew`를 바로 부른 경우를 위해 하위
 * 프로세스를 띄우는 모든 작업(Test, Exec, JavaExec)에 준다. 사용자가 이미 정한 값은 그대로 둔다.
 */
object NodeCaches {
    /** Node의 모듈 컴파일 캐시 폴더. */
    const val COMPILE_CACHE_ENV: String = "NODE_COMPILE_CACHE"

    /** Playwright 테스트 러너의 변환 캐시 폴더. */
    const val PLAYWRIGHT_TRANSFORM_CACHE_ENV: String = "PLAYWRIGHT_TRANSFORM_CACHE_DIR"

    /** 루트 아래 위치. 실행 스크립트의 값과 같아야 한다(`NodeCachesTest`, 실행 스크립트 검사). */
    val DIRS: Map<String, String> =
        linkedMapOf(
            COMPILE_CACHE_ENV to "build/node-compile-cache",
            PLAYWRIGHT_TRANSFORM_CACHE_ENV to "build/playwright-transform-cache",
        )

    /**
     * 하위 프로세스에 더할 환경 변수. 비어 있지 않은 값이 이미 있으면 뺀다(사용자가 정한 값, 실행 스크립트가 준 값).
     *
     * @param rootDir 저장소(사이트) 루트
     * @param env 이 빌드의 환경 변수
     */
    fun environment(
        rootDir: File,
        env: Map<String, String> = System.getenv(),
    ): Map<String, String> =
        DIRS
            .filterKeys { env[it].isNullOrEmpty() }
            .mapValues { (_, relative) -> File(rootDir, relative).absolutePath }
}
