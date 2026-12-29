// kasl 저장소 안의 라이브러리 모듈(kasl-core, kasl-test와 선택 모듈, 개발 도구 등)용 규칙.
// 사이트는 이 플러그인이 아니라 dev.isaacwell.kasl 플러그인을 쓴다.
import dev.isaacwell.kasl.gradle.CheckKaslLicenseTexts
import dev.isaacwell.kasl.gradle.CheckKaslLicenses
import org.cyclonedx.gradle.CyclonedxDirectTask

plugins {
    `java-library`
    `maven-publish`
    id("dev.isaacwell.kasl.base")
    id("org.cyclonedx.bom")
}

// 허용 라이선스 목록 검사: 모듈의 실행 의존성 SBOM(CycloneDX)에 GPL·AGPL 등이 섞이면 check가 멈춘다.
// 사이트에 따라가는 의존성이므로 사이트 플러그인과 같은 규칙이다. 결과는 build/kasl/licenses/library.txt
tasks.named<CyclonedxDirectTask>("cyclonedxDirectBom") {
    includeConfigs.set(listOf("runtimeClasspath"))
    includeBuildSystem.set(false)
}
val checkKaslLicenses =
    tasks.register<CheckKaslLicenses>("checkKaslLicenses") {
        description = "모듈의 실행 의존성 라이선스가 허용 목록에 드는지 확인합니다(GPL·AGPL 등이면 실패)"
        group = "verification"
        sbom = tasks.named<CyclonedxDirectTask>("cyclonedxDirectBom").flatMap { it.jsonOutput }
        ownGroups.add("dev.isaacwell.kasl")
        report = layout.buildDirectory.file("kasl/licenses/library.txt")
    }

// 라이선스 원문 검사: 실행 의존성의 원문이 jar에도 플러그인(kasl/license-texts)에도 없으면 check가 멈춘다. 사이트의 고지 파일이 그 원문을
// 싣는다. 데모의 고지 테스트는 데모가 쓰지 않는 선택 모듈(AI 공급자)의 의존성을 보지 못하므로 모듈마다 본다
val externalArtifacts =
    configurations.named("runtimeClasspath").map { classpath ->
        classpath.incoming.artifactView { componentFilter { it is ModuleComponentIdentifier } }
    }
val checkKaslLicenseTexts =
    tasks.register<CheckKaslLicenseTexts>("checkKaslLicenseTexts") {
        description = "모듈의 실행 의존성마다 고지에 실을 라이선스 원문이 있는지 확인합니다"
        group = "verification"
        classpath.from(externalArtifacts.map { it.files })
        artifactNames.set(
            externalArtifacts.flatMap { it.artifacts.resolvedArtifacts }.map { artifacts ->
                artifacts.associate { it.file.name to it.id.componentIdentifier.displayName }
            },
        )
        report = layout.buildDirectory.file("kasl/licenses/texts.txt")
    }
tasks.named("check") {
    dependsOn(checkKaslLicenses, checkKaslLicenseTexts)
}

// Maven Central은 jar마다 소스 jar와 javadoc jar를 요구한다
java {
    withSourcesJar()
    withJavadocJar()
}

// javadoc은 공개 API(dev.isaacwell.kasl.<영역>)만 싣는다: 내부 패키지(internal)는 사이트가 쓰지 않는다(ArchUnit). 주석이 없는 곳의 경고는 끈다
// (빠진 주석은 javadoc이 아니라 리뷰가 본다). 그 밖의 doclint 오류(깨진 링크, 잘못된 태그)는 빌드를 멈춘다
tasks.withType<Javadoc>().configureEach {
    exclude("**/internal/**")
    // 공개 타입이 없는 모듈(AI 공급자)은 만들 문서가 없어 javadoc이 오류로 끝난다. 건너뛰면 javadoc jar는 비어 있다(Central은 빈 jar도 받는다)
    onlyIf("공개 타입이 있을 때") { task ->
        (task as Javadoc).source.files.any { file -> file.readLines().any { line -> line.startsWith("public ") } }
    }
    (options as StandardJavadocDocletOptions).apply {
        encoding = "UTF-8"
        docEncoding = "UTF-8"
        charSet = "UTF-8"
        addBooleanOption("Xdoclint:all,-missing", true)
        addBooleanOption("quiet", true)
        // 웹 글꼴(약 4MB)을 javadoc jar마다 넣지 않는다: Maven Central은 조직의 한 달 공개 용량을 제한한다. 보는 사람의 글꼴로 보인다
        addBooleanOption("-no-fonts", true)
    }
}

// KASL 자신의 라이선스 원문(Apache-2.0, 저장소 루트의 LICENSE)을 Maven 관례대로 모든 jar의 META-INF/LICENSE에 넣는다.
// 사이트의 고지 파일은 이 원문을 KASL 모듈(구성 요소 이름)이 쓰는 원문으로 싣는다
val kaslLicense = rootProject.layout.projectDirectory.file("LICENSE")
tasks.withType<Jar>().configureEach {
    from(kaslLicense) {
        into("META-INF")
    }
}

// POM 정보와 서명(키가 환경에 있을 때만). KASL의 모든 출판물이 같은 파일을 쓴다
apply(from = rootProject.file("gradle/kasl-publishing.gradle.kts"))

publishing {
    publications {
        create<MavenPublication>("maven") {
            from(components["java"])
            versionMapping {
                allVariants {
                    fromResolutionResult()
                }
            }
        }
    }
    repositories {
        maven {
            name = "local"
            url = uri(rootProject.layout.buildDirectory.dir("repo"))
        }
    }
}
