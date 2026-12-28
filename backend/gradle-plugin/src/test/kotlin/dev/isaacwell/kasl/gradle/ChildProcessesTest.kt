package dev.isaacwell.kasl.gradle

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/** 하위 프로세스를 OS와 상관없이 같게 부르는 규칙. 다른 OS는 `os.name` 값으로 흉내 낸다. */
class ChildProcessesTest {
    @Test
    @DisplayName("Windows에서는 npm.cmd를 부른다: Gradle의 Exec은 PATHEXT를 보지 않는다")
    fun npm_windows_usesCmd() {
        assertThat(ChildProcesses.npm("Windows 11")).isEqualTo("npm.cmd")
        assertThat(ChildProcesses.npm("windows server 2025")).isEqualTo("npm.cmd")
    }

    @Test
    @DisplayName("리눅스와 macOS에서는 npm을 부른다")
    fun npm_otherOs_usesNpm() {
        assertThat(ChildProcesses.npm("Linux")).isEqualTo("npm")
        assertThat(ChildProcesses.npm("Mac OS X")).isEqualTo("npm")
    }
}
