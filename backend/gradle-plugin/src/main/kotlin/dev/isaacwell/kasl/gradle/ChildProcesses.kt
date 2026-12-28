package dev.isaacwell.kasl.gradle

import java.util.Locale

/**
 * 플러그인이 띄우는 하위 프로세스(npm, 개발 도구의 Java)를 OS와 상관없이 같게 부르는 규칙.
 */
internal object ChildProcesses {
    /**
     * npm 명령 이름. Windows에서는 `npm.cmd`다: Gradle의 Exec(Java의 ProcessBuilder)은 PATHEXT를 보지 않아 `npm`으로는
     * 찾지 못한다(`CreateProcess error=2`). kasl-devtools의 `Tools.npm()`과 같은 규칙이다.
     *
     * @param osName `os.name` 값. 테스트가 다른 OS를 흉내 낼 때 준다
     */
    fun npm(osName: String = System.getProperty("os.name", "")): String = if (isWindows(osName)) "npm.cmd" else "npm"

    /**
     * 하위 JVM이 표준 출력·오류를 UTF-8로 쓰게 하는 JVM 인자. Gradle은 하위 프로세스의 출력을 UTF-8로 읽는데, 하위 JVM은 출력이 파이프면
     * OS의 기본 문자셋(`native.encoding`, 한국어 Windows는 MS949)으로 쓴다. 그러면 한글 출력(예: `checkKaslManagedFiles`가
     * 알리는 다른 파일 목록)이 깨진다.
     */
    val UTF8_OUTPUT_JVM_ARGS: List<String> = listOf("-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8")

    private fun isWindows(osName: String): Boolean = osName.lowercase(Locale.ROOT).startsWith("windows")
}
