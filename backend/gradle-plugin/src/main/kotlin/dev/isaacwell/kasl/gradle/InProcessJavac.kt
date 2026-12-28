package dev.isaacwell.kasl.gradle

import java.io.File

/**
 * Java 컴파일은 Gradle 데몬 안에서 한다: 별도 컴파일 프로세스(`Gradle Worker Daemon`)를 쓰지 않는다.
 *
 * Error Prone 플러그인(net.ltgt.errorprone)은 데몬 JVM에 `jdk.compiler`의 내부 패키지가 열려 있지 않으면 컴파일을 별도
 * 프로세스로 돌린다(`options.fork = true`). Gradle은 그 프로세스를 환경 변수까지 같은 빌드에만 다시 쓰므로, 작업 트리·셸마다
 * 환경 변수가 다르면 빌드마다 새 프로세스를 시작하고, 쉬는 프로세스가 데몬이 사는 동안 남아 메모리를 차지한다. 컴파일 툴체인이
 * 데몬 JVM과 다를 때도 Gradle이 별도 프로세스를 쓴다.
 *
 * 그래서 `gradle.properties`의 `org.gradle.jvmargs`에 [JVM_ARGS]를 넣고 `gradle/gradle-daemon-jvm.properties`로 데몬 JVM을 컴파일
 * 툴체인과 같은 버전으로 고른다. 빠지면 [problem]이 컴파일 작업을 실패시킨다(문서에만 있는 규칙으로 두지 않는다).
 */
object InProcessJavac {
    /** Error Prone이 쓰는 javac 내부 패키지: 내보내기(exports). Error Prone 플러그인 README의 목록과 같다. */
    private val EXPORTS = listOf("api", "file", "main", "model", "parser", "processing", "tree", "util")

    /** Error Prone이 쓰는 javac 내부 패키지: 열기(opens). */
    private val OPENS = listOf("code", "comp")

    /** 데몬 JVM에 줄 인자. 저장소와 사이트의 `gradle.properties`에 이 순서대로 있다(InProcessJavacTest·TemplateChecks가 본다). */
    val JVM_ARGS: List<String> =
        EXPORTS.map { "--add-exports=jdk.compiler/com.sun.tools.javac.$it=ALL-UNNAMED" } +
            OPENS.map { "--add-opens=jdk.compiler/com.sun.tools.javac.$it=ALL-UNNAMED" }

    /**
     * 컴파일 작업이 끝난 뒤(Error Prone 플러그인의 `doFirst`가 fork를 정한 뒤) 부른다. 문제가 없으면 null, 있으면 고치는 법을 담은 메시지.
     *
     * 한계: Gradle이 실제로 별도 프로세스를 썼는지 직접 보지 않고, 그렇게 만드는 두 조건(fork, 툴체인이 데몬 JVM이 아님)만 본다. Gradle이 다른
     * 이유로 컴파일을 별도 프로세스에서 하게 되면 이 검사는 알지 못한다(check-all의 Gradle 데몬 줄이 worker 수로 드러낸다).
     *
     * @param fork 작업의 `options.fork`
     * @param compilerHome 컴파일 툴체인의 설치 경로
     * @param daemonHome 데몬 JVM의 `java.home`
     */
    fun problem(
        taskPath: String,
        fork: Boolean,
        compilerHome: File,
        daemonHome: File,
    ): String? {
        val reasons = mutableListOf<String>()
        if (fork) {
            reasons +=
                "  - 컴파일을 별도 프로세스에서 했습니다(options.fork = true). Gradle 데몬 JVM에 javac 내부 패키지가 열려 있지 않으면 " +
                "Error Prone 플러그인이 이렇게 합니다.\n" +
                "    gradle.properties의 org.gradle.jvmargs에 다음 인자를 모두 넣으세요(KASL 새 사이트 템플릿의 gradle.properties와 같은 줄):\n" +
                "    ${JVM_ARGS.joinToString(" ")}\n" +
                "    빌드 스크립트에서 options.fork를 켰다면 지우세요."
        }
        if (!sameDirectory(compilerHome, daemonHome)) {
            reasons +=
                "  - 컴파일 툴체인($compilerHome)이 Gradle 데몬 JVM($daemonHome)과 다릅니다. 이때 Gradle은 컴파일을 별도 프로세스에서 합니다.\n" +
                "    대개 gradle/gradle-daemon-jvm.properties(toolchainVersion=${KaslVersions.JAVA})가 없어 데몬이 JAVA_HOME의 다른 버전 " +
                "JDK로 실행된 경우입니다. 이 파일을 두어(./kasl upgrade가 넣습니다) 데몬 JVM을 툴체인과 같은 버전으로 고르세요.\n" +
                "    파일이 있는데도 이렇다면 같은 버전의 JDK가 여러 개인 것입니다. 하나만 남기거나 JAVA_HOME을 그 JDK로 두세요."
        }
        if (reasons.isEmpty()) {
            return null
        }
        return "$taskPath: Java 컴파일이 Gradle 데몬 밖에서 돌았습니다. 별도 컴파일 프로세스는 빌드가 끝나도 데몬과 함께 남아 메모리를 차지합니다" +
            ".\n" + reasons.joinToString("\n") + "\n  고친 뒤에는 ./gradlew --stop 으로 이 설정 전에 시작한 데몬을 멈추세요."
    }

    /** 같은 폴더인가(링크를 따라간 경로로 비교한다). */
    private fun sameDirectory(
        a: File,
        b: File,
    ): Boolean = a.canonicalFile == b.canonicalFile
}
