import dev.isaacwell.kasl.gradle.CheckKaslMessages
import dev.isaacwell.kasl.gradle.DeclaresConfigurationProperties
import dev.isaacwell.kasl.gradle.InProcessJavac
import dev.isaacwell.kasl.gradle.KaslConfigurationMetadata
import dev.isaacwell.kasl.gradle.KaslFormatter
import dev.isaacwell.kasl.gradle.KaslVersions
import dev.isaacwell.kasl.gradle.LogLeakScan
import dev.isaacwell.kasl.gradle.NodeCaches
import dev.isaacwell.kasl.gradle.TestJvms
import dev.isaacwell.kasl.gradle.StartFailureSummary
import dev.isaacwell.kasl.gradle.TestTmpScan
import net.ltgt.gradle.errorprone.errorprone

// kasl의 모든 Java 모듈(코어와 사이트)에 공통으로 적용하는 규칙.
// toolchain, 의존성 잠금, Error Prone + NullAway, Spotless, 테스트 설정, 커버리지 보고서(JaCoCo), 문구 사전 검사.
plugins {
    java
    jacoco
    id("net.ltgt.errorprone")
    id("net.ltgt.nullaway")
    id("com.diffplug.spotless")
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(KaslVersions.JAVA)
    }
}

dependencyLocking {
    lockAllConfigurations()
}

dependencies {
    "errorprone"("com.google.errorprone:error_prone_core:${KaslVersions.ERRORPRONE}")
    "errorprone"("com.uber.nullaway:nullaway:${KaslVersions.NULLAWAY}")
    "testRuntimeOnly"("org.junit.platform:junit-platform-launcher")
}

// @NullMarked 패키지만 검사한다. Spring Framework 7의 JSpecify 표시를 그대로 이어받는다.
nullaway {
    onlyNullMarked = true
    jspecifyMode = true
    error()
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-parameters", "-Xlint:all,-processing,-serial", "-Werror"))
    options.errorprone {
        disableWarningsInGeneratedCode = true
    }
    // 컴파일은 Gradle 데몬 안에서 한다(InProcessJavac). Error Prone 플러그인이 doFirst에서 fork를 정하므로 doLast에서 본다
    val compilerHome = javaCompiler.map { it.metadata.installationPath.asFile }
    doLast {
        val compile = this as JavaCompile
        val problem =
            InProcessJavac.problem(path, compile.options.isFork, compilerHome.get(), File(System.getProperty("java.home")))
        if (problem != null) {
            throw GradleException(problem)
        }
    }
}

tasks.withType<Javadoc>().configureEach {
    options.encoding = "UTF-8"
}

// 커버리지 보고서(숫자 기준을 두지 않고 보고서로만 쓴다).
// 기본은 끈다: 끄면 테스트에 JaCoCo 에이전트가 붙지 않아 빌드 시간과 결과가 그대로다. 볼 때만 켠다:
//   ./gradlew test -Pkasl.coverage=true   →  <모듈>/build/reports/jacoco/test/html/index.html
// 하한 검사(jacocoTestCoverageVerification)는 걸지 않는다.
val coverage = providers.gradleProperty("kasl.coverage").map { it == "true" }.getOrElse(false)

jacoco {
    toolVersion = KaslVersions.JACOCO
}

tasks.withType<JacocoReport>().configureEach {
    reports {
        html.required = true
        xml.required = true
        csv.required = false
    }
}

// Node의 컴파일 캐시와 Playwright의 변환 캐시를 /tmp(RAM일 수 있다)가 아니라 루트의 build/ 아래에 둔다 (NodeCaches).
// 하위 프로세스를 띄우는 작업(Test, Exec, JavaExec) 모두에 준다. 새 작업도 저절로 받는다. 이미 정한 값(실행 스크립트, 사용자)은 그대로 둔다
val nodeCacheEnvironment = NodeCaches.environment(rootDir)
tasks.configureEach {
    if (this is ProcessForkOptions) {
        environment(nodeCacheEnvironment)
    }
}

// 동시에 도는 테스트 JVM의 총수를 PC에 맞춘다(TestJvms: CPU와 메모리로 정한 예산, KASL_TEST_JVMS로 바꾼다).
// 테스트 작업마다 같은 빌드 서비스를 써서 동시에 도는 작업의 수를 막고, 테스트가 많은 모듈은 여러 JVM으로 나눈다.
val testJvmBudget = TestJvms.budget(gradle)
val testSlots =
    gradle.sharedServices.registerIfAbsent(TestJvms.SERVICE, TestJvms.Slots::class) {
        maxParallelUsages = TestJvms.concurrentTasks(testJvmBudget)
    }

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    usesService(testSlots)
    if (name == "test") {
        maxParallelForks = TestJvms.forks(testJvmBudget, TestJvms.SPLIT[project.path] ?: 1)
    }
    extensions.configure<JacocoTaskExtension> {
        isEnabled = coverage
    }
    if (coverage && name == "test") {
        finalizedBy(tasks.named("jacocoTestReport"))
    }
    maxHeapSize = "${TestJvms.HEAP_MB}m"
    // 테스트의 임시 폴더(@TempDir, 업로드 저장소)를 빌드 폴더 아래에 둔다. /tmp는 RAM 기반일 수 있어 큰 파일을 두지 않는다.
    // 작업마다 따로 둔다(test·clamdTest·imagingTest가 섞이지 않게). 작업 앞에서 비우고, 끝난 뒤 남은 것이 있으면 실패한다.
    val testTmpDir = layout.buildDirectory.dir("tmp/test-tmp/$name")
    systemProperty("java.io.tmpdir", testTmpDir.get().asFile.absolutePath)
    // 내장 Tomcat은 JVM에서 처음 뜬 앱의 작업 폴더를 시스템 속성 catalina.home으로 남기고, 뒤에 뜨는 앱마다 그 폴더가 없으면 다시 만든다.
    // 앱을 실제로 띄우는 테스트가 작업 폴더를 @TempDir 아래로 주면 JUnit이 지운 그 폴더가 되살아나 임시 폴더 검사에 걸린다.
    // 늘 있는 이 작업의 임시 폴더를 미리 주어 Tomcat이 아무것도 만들지 않게 한다(Tomcat은 이 폴더를 읽기만 한다)
    systemProperty("catalina.home", testTmpDir.get().asFile.absolutePath)
    // JNA(Windows에서 Testcontainers가 named pipe에 쓴다)는 네이티브 라이브러리(jnidispatch)를 풀어 System.load한다. 기본 위치는
    // Windows에서 java.io.tmpdir/jna-<사용자 이름 해시>이고, 불러온 DLL은 JVM이 끝나도 지워지지 않아 .x 표시만 남긴다.
    // 라이브러리 캐시를 검사하는 임시 폴더 밖에 둔다: 다음 JVM의 JNA가 시작할 때 .x 표시가 붙은 파일을 스스로 지운다.
    systemProperty("jna.tmpdir", layout.buildDirectory.dir("tmp/jna").get().asFile.absolutePath)
    // zstd-jni(배포의 이미지 압축)는 운영 코드가 사용자 폴더(~/.cache/kasl-dev/native)에 풀게 하고, 이 속성이 있으면 그 폴더를 쓴다.
    // 테스트는 이 작업의 임시 폴더 바로 아래에 풀어, Windows에서 남는 DLL을 임시 폴더 검사가 지운다(TestTmpScan.HELD_UNTIL_EXIT)
    systemProperty("ZstdTempFolder", testTmpDir.get().asFile.absolutePath)
    // 로그 전체 누출 검사: 테스트가 알린 비밀스러운 값(kasl-test의 LogLeakMarkers)을 이 작업의 출력 전체에서 찾는다.
    val leakMarkers = layout.buildDirectory.file("kasl/log-leak/$name/markers.txt")
    val testResults = reports.junitXml.outputLocation
    systemProperty("kasl.log-leak.markers", leakMarkers.get().asFile.absolutePath)
    doFirst {
        TestTmpScan.reset(testTmpDir.get().asFile)
        leakMarkers.get().asFile.delete()
    }
    doLast {
        // 검사하지 않은 작업(알린 표시 값 없음)도 조용히 지나가지 않게 결과를 한 줄로 남긴다
        val leakResult = LogLeakScan.check(leakMarkers.get().asFile, testResults.get().asFile)
        logger.lifecycle("로그 누출 검사($path): ${leakResult.summary()}")
        // 임시 폴더 검사: 테스트 JVM이 모두 끝난 뒤(종료 훅의 정리까지) 이 작업의 임시 폴더가 비어 있어야 한다.
        // 로그 누출 검사 뒤에 둔다: 남은 것이 있어 실패해도 누출 검사의 결과는 이미 남는다
        logger.lifecycle("임시 폴더 검사($path): ${TestTmpScan.check(testTmpDir.get().asFile, path)}")
    }
    // 루트 없는 Podman의 소켓. 이미 지정돼 있으면 그대로 둔다.
    if (System.getenv("DOCKER_HOST") == null) {
        val runtimeDir = System.getenv("XDG_RUNTIME_DIR")
        if (runtimeDir != null && File("$runtimeDir/podman/podman.sock").exists()) {
            environment("DOCKER_HOST", "unix://$runtimeDir/podman/podman.sock")
        }
    }
    testLogging {
        events("failed", "skipped")
        showStandardStreams = false
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
    // 앱이 시작하지 못한 원인을 작업의 끝에 모아 알린다
    addTestListener(StartFailureSummary(path))
}

// 문구 사전 검사: messages/ 아래 .properties가 BOM 없는 UTF-8이고 \uXXXX 이스케이프가 없는지 본다.
// 코어가 사전을 UTF-8로 읽는데 Eclipse·STS는 .properties를 ISO-8859-1로 열어 한글을 깨거나 이스케이프로 바꿔 저장한다.
// 같은 키가 한 파일에 두 번, 또는 한 모듈의 두 사전에 있으면 실패한다(사전을 나누면 앞 파일이 말없이 이긴다).
// 값의 홑따옴표도 실패한다(자리 값이 있는 문구에서 MessageFormat이 지운다).
val checkKaslMessages =
    tasks.register<CheckKaslMessages>("checkKaslMessages") {
        description = "문구 사전(src/*/resources/messages의 .properties)이 BOM 없는 UTF-8이고 \\uXXXX 이스케이프와 같은 키, 홑따옴표가 없는지 확인합니다"
        group = "verification"
        messageFiles.from(fileTree(layout.projectDirectory) { include(CheckKaslMessages.PATTERN) })
        baseDirectory = layout.projectDirectory
    }
tasks.named("check") {
    dependsOn(checkKaslMessages)
}

// 설정 속성(@ConfigurationProperties)의 설명 파일(META-INF/spring-configuration-metadata.json). IDE가 application.yaml에서 설명과 자동 완성을 보이고,
// 조건 보고(--kasl.mode=conditions)가 기본값을 쓰는 속성의 목록으로 읽는다. 설정이 있는 모듈과 사이트는 따로 적지 않아도 만들어진다.
// 생성기를 compileJava에 붙이지 않는다: 증분 컴파일은 바뀌지 않은 설정 클래스를 소스가 아니라 클래스 파일로 넘기고, 클래스 파일에는
// Javadoc이 없어 설명이 모두 빠진다. 그래서 늘 소스로 처리하는 작업을 따로 둔다. 다른 파일에 있는 묶음 타입도 sourcepath로 소스에서 읽는다.
val kaslConfigurationProcessor =
    configurations.create("kaslConfigurationProcessor") {
        description = "설정 속성의 설명 파일을 만드는 Spring Boot의 생성기"
        isCanBeConsumed = false
        isCanBeResolved = true
    }
dependencies {
    kaslConfigurationProcessor("org.springframework.boot:spring-boot-configuration-processor:${KaslVersions.SPRING_BOOT}")
}
// 사이트가 Spring Boot의 안내대로 annotationProcessor에 더해도 설명 없는 파일이 한 벌 더 생기지 않게 뺀다
configurations.annotationProcessor {
    exclude(mapOf("group" to "org.springframework.boot", "module" to "spring-boot-configuration-processor"))
}
val mainSources = sourceSets.main.get()
val configurationPropertiesSources = mainSources.java.matching { include(DeclaresConfigurationProperties()) }
val processConfigurationProperties =
    tasks.register<JavaCompile>("processConfigurationProperties") {
        description = "설정 속성의 소스에서 설명을 뽑습니다(클래스는 만들지 않습니다)"
        source(configurationPropertiesSources)
        classpath = mainSources.compileClasspath
        options.sourcepath = mainSources.java.sourceDirectories
        options.annotationProcessorPath = kaslConfigurationProcessor
        destinationDirectory = layout.buildDirectory.dir("tmp/kasl-configuration-metadata")
        options.isIncremental = false
        options.errorprone.enabled = false
        // 경고는 compileJava가 본다. 손으로 적은 보탬 파일(additional-spring-configuration-metadata.json)은 자원 폴더에서 찾는다
        options.compilerArgs = mutableListOf("-proc:only", "-implicit:none", "-Xlint:none", "-parameters")
        val resourceDirs = mainSources.resources.sourceDirectories
        inputs
            .files(mainSources.resources.matching { include("META-INF/additional-spring-configuration-metadata.json") })
            .withPropertyName("additionalMetadata")
            .withPathSensitivity(PathSensitivity.RELATIVE)
        options.compilerArgumentProviders.add(
            CommandLineArgumentProvider {
                listOf(
                    "-Aorg.springframework.boot.configurationprocessor.additionalMetadataLocations=" +
                        resourceDirs.files.joinToString(",") { it.path },
                )
            },
        )
    }
val kaslConfigurationMetadata =
    tasks.register<KaslConfigurationMetadata>("kaslConfigurationMetadata") {
        description = "설정 속성의 설명 파일을 만들고, 설명이나 묶음이 빠졌으면 실패합니다"
        group = "verification"
        raw.from(processConfigurationProperties.flatMap { it.destinationDirectory })
        sources.from(configurationPropertiesSources)
        outputDir = layout.buildDirectory.dir("generated/kasl-configuration-metadata")
    }
// main의 출력에 넣는다: jar, 테스트, 실행이 모두 이 파일을 받고, 검사가 실패하면 만들어지지 않는다
mainSources.output.dir(kaslConfigurationMetadata.flatMap { it.outputDir })
tasks.named("check") {
    dependsOn(kaslConfigurationMetadata)
}

spotless {
    java {
        target("src/*/java/**/*.java")
        eclipse().configFile(KaslFormatter.profile(project))
        removeUnusedImports()
        trimTrailingWhitespace()
        endWithNewline()
    }
    kotlinGradle {
        target("*.gradle.kts")
        ktlint()
    }
}
