import java.io.OutputStream

plugins {
    `java-base`
    `maven-publish`
}

// kasl-infra-server: 서버 도구 번들(kasl-infra-server.tar.gz)을 KASL과 같은 버전의 Maven 산출물로 내보낸다.
// 코드는 없다. 번들은 ./kasl-repo build server-tools와 같은 코드(kasl-repo-tools의 PackageServerToolsCommand)로 만든다.
// 사이트 Gradle 플러그인의 installKaslDev가 kaslVersion의 번들을 받아 build/kasl-dev/share/에 두고, 운영자 PC의
// ./kasl ops install server-tools가 그것을 서버로 보낸다.
description = "KASL 서버 도구 번들(서버의 /opt/kasl에 설치하는 스크립트)"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(libs.versions.java.get())
    }
}

// 번들을 만드는 도구(kasl-repo-tools)와 그 실행 의존성. 잠금 파일은 kasl-repo-tools의 것이 버전을 고정한다
// (이 모듈은 dev.isaacwell.kasl.base를 쓰지 않아 잠그지 않는다. 받는 라이브러리는 kasl-repo-tools와 같다).
val repoTools =
    configurations.create("repoTools") {
        description = "서버 도구 번들을 만드는 kasl-repo-tools의 실행 클래스패스"
        isCanBeConsumed = false
        isCanBeResolved = true
        attributes {
            attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
            attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category.LIBRARY))
            attribute(LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE, objects.named(LibraryElements.JAR))
            attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.EXTERNAL))
        }
    }
dependencies {
    "repoTools"(project(":kasl-repo-tools"))
}

val bundle = layout.buildDirectory.file("kasl-infra-server.tar.gz")
val packageServerTools =
    tasks.register<JavaExec>("packageServerTools") {
        description = "서버 도구 번들을 build/kasl-infra-server.tar.gz로 만듭니다 (./kasl-repo build server-tools와 같습니다)"
        group = "kasl"
        classpath = repoTools
        mainClass = "dev.isaacwell.kasl.repotools.KaslDev"
        args("build", "server-tools", bundle.get().asFile.absolutePath)
        environment("KASL_DEV_ROOT", rootDir.absolutePath)
        // 오류는 Gradle이 UTF-8로 읽어 보여 준다. Windows에서도 하위 JVM이 MS949가 아니라 UTF-8로 쓰게 한다
        jvmArgs("-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8")
        // "만들었다: …" 줄은 Gradle의 --quiet에서도 찍히므로 버린다(오류는 표준 오류로 나온다)
        standardOutput = OutputStream.nullOutputStream()
        // 번들에는 git의 커밋과 그 시각이 들어간다. Gradle이 볼 수 없는 입력이라 늘 다시 만든다(파일이 적어 금방 끝난다)
        outputs.file(bundle)
        outputs.upToDateWhen { false }
    }

// 같은 빌드의 사이트(데모 사이트)의 installKaslDev가 받는 번들. 사이트 Gradle 플러그인(dev.isaacwell.kasl)의 kaslServerTools가
// 이 속성(attribute)으로 고른다. 속성을 바꾸면 플러그인도 함께 고친다.
configurations.create("serverToolsBundle") {
    description = "서버 도구 번들(같은 빌드의 사이트가 받습니다)"
    isCanBeConsumed = true
    isCanBeResolved = false
    attributes { attribute(Category.CATEGORY_ATTRIBUTE, objects.named("kasl-infra-server-bundle")) }
    outgoing.artifact(bundle) {
        type = "tar.gz"
        extension = "tar.gz"
        builtBy(packageServerTools)
    }
}

// Maven Central은 jar가 아닌 산출물에도 소스 jar와 javadoc jar를 요구한다. 소스는 번들의 원본(infra/server)이고,
// Java 코드가 없으므로 javadoc jar는 그 사실을 적은 안내 파일 하나다(Central이 받는 자리 채움 jar)
val serverSourcesJar =
    tasks.register<Jar>("serverSourcesJar") {
        description = "서버 도구 번들의 원본(infra/server)을 소스 jar로 묶습니다"
        archiveBaseName = "kasl-infra-server"
        archiveClassifier = "sources"
        from(layout.projectDirectory.dir("../server"))
        from(rootProject.layout.projectDirectory.file("LICENSE")) { into("META-INF") }
    }
val javadocNote = layout.buildDirectory.file("generated/javadoc-note/README.txt")
val serverJavadocNote =
    tasks.register("serverJavadocNote") {
        description = "javadoc jar에 넣을 안내 파일을 씁니다"
        outputs.file(javadocNote)
        doLast {
            javadocNote.get().asFile.apply {
                parentFile.mkdirs()
                writeText("kasl-infra-server는 서버에 설치하는 bash 스크립트를 담은 서버 도구 번들이라 Java API 문서가 없습니다. 원본은 -sources.jar에 있습니다.\n")
            }
        }
    }
val serverJavadocJar =
    tasks.register<Jar>("serverJavadocJar") {
        description = "Java 코드가 없다는 안내 파일 하나를 javadoc jar로 묶습니다"
        archiveBaseName = "kasl-infra-server"
        archiveClassifier = "javadoc"
        from(serverJavadocNote)
        from(rootProject.layout.projectDirectory.file("LICENSE")) { into("META-INF") }
    }

// POM 정보와 서명(키가 환경에 있을 때만)
apply(from = rootProject.file("gradle/kasl-publishing.gradle.kts"))

publishing {
    publications {
        create<MavenPublication>("serverTools") {
            artifactId = "kasl-infra-server"
            artifact(bundle) {
                extension = "tar.gz"
                builtBy(packageServerTools)
            }
            artifact(serverSourcesJar)
            artifact(serverJavadocJar)
            pom {
                packaging = "tar.gz"
                description = project.description
            }
        }
    }
    repositories {
        // 템플릿 검증과 릴리스 빌드가 쓰는 폴더 저장소(라이브러리 모듈과 같다, dev.isaacwell.kasl.library)
        maven {
            name = "local"
            url = uri(rootProject.layout.buildDirectory.dir("repo"))
        }
    }
}

tasks.named("assemble") {
    dependsOn(packageServerTools)
}
