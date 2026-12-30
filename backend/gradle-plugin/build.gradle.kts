import java.util.Properties

plugins {
    `kotlin-dsl`
    `maven-publish`
}

// 버전과 그룹은 저장소 루트의 gradle.properties 한 곳에서 읽는다 (모든 kasl 산출물은 같은 버전).
val rootProps =
    Properties().apply {
        file("../../gradle.properties").inputStream().use { load(it) }
    }
group = rootProps.getProperty("group")
version = rootProps.getProperty("version")
description = "KASL Gradle 플러그인: 사이트와 KASL 모듈의 공통 빌드 규칙"

// Kotlin 컴파일을 Gradle 데몬 안에서 한다: 따로 뜨는 Kotlin 데몬이 메모리를 잡고 OS 임시 폴더(/tmp, RAM일 수 있다)에 로그
// (kotlin-daemon.*.log)를 쌓지 않게 한다
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    compilerExecutionStrategy = org.jetbrains.kotlin.gradle.tasks.KotlinCompilerExecutionStrategy.IN_PROCESS
}

dependencyLocking {
    lockAllConfigurations()
}

dependencies {
    implementation(libs.plugin.spring.boot)
    implementation(libs.plugin.errorprone)
    implementation(libs.plugin.nullaway)
    implementation(libs.plugin.spotless)
    // SBOM(CycloneDX)과 그것으로 하는 라이선스 검사·고지 파일
    implementation(libs.plugin.cyclonedx)
    // 플러그인이 끌고 오는 라이브러리의 알려진 취약점을 고친 버전으로 올린다. 플러그인의 새 버전이 스스로 올리면 지운다
    constraints {
        implementation(libs.guava) {
            because("CycloneDX 플러그인의 maven-core가 부르는 33.7.1에 CVE-2026-102554가 있습니다(33.8.0에서 고침)")
        }
        implementation(libs.commons.lang3) {
            because("Spring Boot 플러그인의 commons-compress가 부르는 3.16.0에 CVE-2025-48924가 있습니다(3.18.0에서 고침)")
        }
    }

    // 플러그인 자체의 테스트(Gradle TestKit). JUnit의 버전은 Spring Boot BOM을 따른다.
    testImplementation(platform(libs.spring.boot.dependencies))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.assertj:assertj-core")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    // GradleGroovyVerificationTest가 읽는 검증 파일 두 개. 이것만 바뀌어도 테스트를 다시 돌린다
    inputs
        .files("../../gradle/verification-metadata.xml", "gradle/verification-metadata.xml")
        .withPropertyName("verificationMetadata")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    // TestKit의 작업 폴더와 임시 폴더를 빌드 폴더 아래에 둔다(/tmp에 큰 파일을 두지 않는다).
    val testKitDir = layout.buildDirectory.dir("testkit")
    val tmpDir = layout.buildDirectory.dir("tmp/test-tmp")
    systemProperty("kasl.testkit.dir", testKitDir.get().asFile.absolutePath)
    systemProperty("kasl.version", project.version.toString())
    systemProperty("java.io.tmpdir", tmpDir.get().asFile.absolutePath)
    // TestKit 테스트가 실제로 불러 볼 JNA의 버전: 코어의 테스트가 Testcontainers를 거쳐 쓰는 것과 같게 잠금 파일에서 읽는다
    val jnaVersion =
        file("../kasl-core/gradle.lockfile")
            .readLines()
            .firstNotNullOfOrNull { Regex("^net\\.java\\.dev\\.jna:jna:([^=]+)=").find(it)?.groupValues?.get(1) }
            ?: error("kasl-core/gradle.lockfile에서 JNA 버전을 읽지 못했습니다")
    systemProperty("kasl.test.jna.version", jnaVersion)
    // 같은 이유로 zstd-jni의 버전: 배포 도구의 이미지 압축이 쓰는 것과 같게 버전 카탈로그에서 읽는다
    val zstdVersion =
        file("../../gradle/libs.versions.toml")
            .readLines()
            .firstNotNullOfOrNull { Regex("^zstd-jni = \"([^\"]+)\"").find(it)?.groupValues?.get(1) }
            ?: error("gradle/libs.versions.toml에서 zstd-jni 버전을 읽지 못했습니다")
    systemProperty("kasl.test.zstd.version", zstdVersion)
    doFirst {
        tmpDir.get().asFile.mkdirs()
    }
    testLogging {
        events("failed", "skipped")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

// 사이트 빌드에 요구하는 Gradle의 최소 버전: KASL 저장소의 wrapper 버전이다. 사이트의 wrapper도 같은 버전이고 KASL이 관리하는 파일이다(./kasl upgrade).
val minGradle =
    Properties()
        .apply { file("../../gradle/wrapper/gradle-wrapper.properties").inputStream().use { load(it) } }
        .getProperty("distributionUrl")
        .let { Regex("gradle-([0-9][^-]*)-(bin|all)\\.zip").find(it)?.groupValues?.get(1) }
        ?: error("gradle-wrapper.properties의 distributionUrl에서 Gradle 버전을 읽지 못했습니다")

// 플러그인이 사이트 빌드에 넣는 도구의 버전을 버전 카탈로그에서 읽어 상수로 만든다.
// 사이트는 kasl의 버전 카탈로그를 갖지 않으므로 플러그인 안에 담아야 한다.
val generateVersions by tasks.registering {
    val outputDir = layout.buildDirectory.dir("generated/kasl-versions")
    val versions =
        mapOf(
            "KASL" to project.version.toString(),
            "JAVA" to libs.versions.java.get(),
            "SPRING_BOOT" to libs.versions.spring.boot.get(),
            "ERRORPRONE" to libs.versions.errorprone.asProvider().get(),
            "NULLAWAY" to libs.versions.nullaway.asProvider().get(),
            "ARCHUNIT" to libs.versions.archunit.get(),
            "JACOCO" to libs.versions.jacoco.get(),
            "SPRINGDOC" to libs.versions.springdoc.get(),
            "MIN_GRADLE" to minGradle,
        )
    inputs.property("versions", versions)
    outputs.dir(outputDir)
    doLast {
        val file = outputDir.get().file("dev/isaacwell/kasl/gradle/KaslVersions.kt").asFile
        file.parentFile.mkdirs()
        val body = versions.entries.joinToString("\n") { "    const val ${it.key} = \"${it.value}\"" }
        file.writeText("package dev.isaacwell.kasl.gradle\n\n/** 빌드가 만든 파일. 고치지 않는다. */\nobject KaslVersions {\n$body\n}\n")
    }
}

// kasl-devtools와 같은 규칙을 쓰는 곳은 그 파일을 그대로 복사해 컴파일한다(같은 규칙을 두 곳에 적지 않는다). 그 파일들은 JDK에만 기댄다.
// - HostResources: 쓸 수 있는 메모리와 컨테이너 VM(podman machine). check-all 대기열의 예산과 테스트 JVM의 예산(TestJvms)이 함께 쓴다.
// - InstalledModules: node_modules가 잠금 파일과 맞는지. frontendInstall과 개발용 명령의 자동 설치가 함께 쓴다.
val devtoolsSource =
    tasks.register<Sync>("devtoolsSource") {
        from("../../tools/kasl-devtools/src/main/java") {
            include("dev/isaacwell/kasl/devtools/core/HostResources.java")
            include("dev/isaacwell/kasl/devtools/core/InstalledModules.java")
        }
        into(layout.buildDirectory.dir("generated/devtools-source"))
    }

sourceSets.main {
    kotlin.srcDir(generateVersions)
    java.srcDir(devtoolsSource)
}

// Maven Central은 jar마다 소스 jar와 javadoc jar를 요구한다. 플러그인은 Kotlin 코드라 javadoc이 만들 문서가 없고, 함께 컴파일하는
// Java 파일(HostResources, InstalledModules)은 kasl-devtools의 사본이라 뺀다. 그래서 javadoc jar는 비어 있다(Central은 빈 jar도 받는다)
java {
    withSourcesJar()
    withJavadocJar()
}
tasks.javadoc {
    exclude("dev/isaacwell/kasl/devtools/**")
}

// 플러그인 표지(plugin marker) 출판물의 POM 이름·설명은 플러그인 선언의 것을 쓴다(Maven Central이 요구한다)
val pluginDescriptions =
    mapOf(
        "dev.isaacwell.kasl" to "KASL 사이트의 빌드 규칙",
        "dev.isaacwell.kasl.base" to "KASL 사이트와 모듈이 함께 쓰는 기본 빌드 규칙",
        "dev.isaacwell.kasl.library" to "KASL 저장소의 라이브러리 모듈 빌드 규칙",
    )
gradlePlugin {
    plugins.configureEach {
        displayName = id
        description = pluginDescriptions[id] ?: error("플러그인 $id 의 설명을 pluginDescriptions에 더하세요")
    }
}

// POM 정보와 서명(키가 환경에 있을 때만). 플러그인 표지(plugin marker) 출판물에도 붙는다. KASL 모듈과 같은 파일이다
apply(from = file("../../gradle/kasl-publishing.gradle.kts"))

publishing {
    repositories {
        // 템플릿 검증과 릴리스 빌드가 쓰는 폴더 저장소 (저장소 루트의 build/repo)
        maven {
            name = "local"
            url = uri("../../build/repo")
        }
    }
}
