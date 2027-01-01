import dev.isaacwell.kasl.devtools.core.InstalledModules
import dev.isaacwell.kasl.gradle.CheckKaslGradleVersion
import dev.isaacwell.kasl.gradle.CheckKaslLicenses
import dev.isaacwell.kasl.gradle.CheckKaslModules
import dev.isaacwell.kasl.gradle.CheckKaslNpmVersions
import dev.isaacwell.kasl.gradle.ChildProcesses
import dev.isaacwell.kasl.gradle.GenerateBuildSettings
import dev.isaacwell.kasl.gradle.GenerateKaslReleaseInfo
import dev.isaacwell.kasl.gradle.GenerateKaslSiteTests
import dev.isaacwell.kasl.gradle.GenerateThirdPartyNotices
import dev.isaacwell.kasl.gradle.KaslSiteExtension
import dev.isaacwell.kasl.gradle.KaslVersions
import dev.isaacwell.kasl.gradle.WriteKaslModules
import dev.isaacwell.kasl.gradle.stripBuildVcsReferences
import groovy.json.JsonSlurper
import org.gradle.api.artifacts.component.ComponentIdentifier
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import org.cyclonedx.gradle.CyclonedxAggregateTask
import org.cyclonedx.gradle.CyclonedxDirectTask
import org.gradle.jvm.application.tasks.CreateStartScripts
import org.springframework.boot.gradle.plugin.ResolveMainClassName
import org.springframework.boot.gradle.tasks.bundling.BootJar

// 사이트의 백엔드 모듈용 플러그인.
// 공통 규칙(dev.isaacwell.kasl.base), kasl-bom과 코어 의존성, 실행 jar, OpenAPI 명세 추출,
// 프론트용 사이트 설정 파일, 프론트 산출물을 jar에 넣기, 운영 jar의 테스트 코드 검사를 한다.
plugins {
    id("dev.isaacwell.kasl.base")
    id("org.springframework.boot")
    // 백엔드 SBOM(CycloneDX). Spring Boot 플러그인이 이것을 보고 SBOM을 실행 jar의 META-INF/sbom/application.cdx.json에 넣는다
    id("org.cyclonedx.bom")
}

val kaslGroup = "dev.isaacwell.kasl"

// ── 권장 인프라를 쓰는가 ─────────────────────────────────────
// 사이트의 gradle.properties에 kaslInfra=recommended|none을 꼭 적는다. 생성기가 늘 쓴다. 없거나 모르는 값이면 빌드가 멈춘다:
// 값이 없을 때 한쪽으로 정하면, 권장 인프라를 쓰지 않는 사이트가 모르는 새 서버 도구를 받거나 쓰는 사이트가 배포 명령을 잃는다.
// recommended면 installKaslDev가 권장 인프라의 도구(kasl-infra-tools)와 서버 도구 번들을 함께 받고, none이면 프레임워크 명령만 받는다.
val kaslInfraValues = listOf("recommended", "none")
val kaslInfra: String =
    (findProperty("kaslInfra") as String?)?.trim().let { value ->
        when {
            value.isNullOrEmpty() ->
                throw GradleException(
                    "gradle.properties에 kaslInfra가 없습니다. 권장 인프라(Podman Quadlet, Caddy, Cloudflare, 서버 도구 번들)로 운영하면 " +
                        "kaslInfra=recommended, 다른 운영 환경을 쓰면 kaslInfra=none을 적으세요.",
                )

            value !in kaslInfraValues ->
                throw GradleException(
                    "gradle.properties의 kaslInfra=$value 를 모릅니다. recommended(권장 인프라 사용) 또는 none(사용하지 않음)을 적으세요.",
                )

            else -> value
        }
    }
val kaslInfraRecommended = kaslInfra == "recommended"

// 권장 인프라를 쓰는 사이트는 deploy/site.conf가 늘 있어야 한다: 새 사이트 생성기가 만들고, 따로 만드는 명령은 없다.
// 지운 것을 배포 때가 아니라 빌드에서 알린다. KASL 저장소 안의 데모는 생성한 사이트가 아니라 이 파일이 없다
if (kaslInfraRecommended && rootProject.findProject(":kasl-core") == null &&
    !rootProject.layout.projectDirectory.file("deploy/site.conf").asFile.isFile
) {
    throw GradleException(
        "deploy/site.conf가 없습니다. 권장 인프라(kaslInfra=recommended)를 쓰는 사이트는 이 파일이 늘 있어야 합니다.\n" +
            "  지웠다면: git restore deploy/site.conf\n" +
            "  kaslInfra를 none에서 recommended로 바꿨다면: 같은 버전의 새 사이트 생성기로 같은 사이트 코드·도메인의 사이트를 만들어 " +
            "그 deploy/ 폴더를 옮기세요(KASL 사이트 가이드 \"새 사이트 만들기\")",
    )
}

val kasl = extensions.create<KaslSiteExtension>("kasl")
kasl.frontendDir.convention(layout.projectDirectory.dir("../frontend"))
kasl.frontendBuild.convention(true)
kasl.siteYaml.convention(layout.projectDirectory.file("src/main/resources/application.yaml"))

dependencies {
    "implementation"(platform("$kaslGroup:kasl-bom:${KaslVersions.KASL}"))
    "implementation"("$kaslGroup:kasl-core")
    "testImplementation"("$kaslGroup:kasl-test")
    // 개발·테스트에서만 사용하는 의존성(모의 결제 kasl-commerce-mock)도 버전을 적지 않고 선언하게 한다. Spring Boot 플러그인은 실행 jar에서
    // 제외할 파일을 찾을 때 이 두 구성만 따로 풀므로, implementation의 BOM이 적용되지 않는다
    "developmentOnly"(platform("$kaslGroup:kasl-bom:${KaslVersions.KASL}"))
    "testAndDevelopmentOnly"(platform("$kaslGroup:kasl-bom:${KaslVersions.KASL}"))
}

// 운영에 배포하는 실행 jar(bootJar)의 의존성. 개발 전용 의존성(developmentOnly, testAndDevelopmentOnly)이 들어 있는 runtimeClasspath와 다르다
val productionClasspath = configurations.named("productionRuntimeClasspath")

// KASL 저장소 안의 사이트(데모 사이트)는 배포된 모듈 대신 같은 빌드의 프로젝트를 쓴다.
// 사이트의 빌드 파일은 템플릿으로 만든 사이트와 같은 글자(좌표)로 적는다.
if (rootProject.findProject(":kasl-core") != null) {
    configurations.configureEach {
        resolutionStrategy.dependencySubstitution {
            substitute(platform(module("$kaslGroup:kasl-bom"))).using(platform(project(":kasl-bom")))
            listOf(
                "kasl-core",
                "kasl-board",
                "kasl-moderation",
                "kasl-member",
                "kasl-comment",
                "kasl-commerce",
                "kasl-commerce-mock",
                "kasl-ai",
                "kasl-ai-anthropic",
                "kasl-ai-openai",
                "kasl-test",
                "kasl-devtools",
                "kasl-infra-tools",
            ).filter { rootProject.findProject(":$it") != null }
                .forEach { name ->
                    substitute(module("$kaslGroup:$name")).using(project(":$name"))
                }
        }
    }
}

// ── OpenAPI 명세 ─────────────────────────────────────────────
// 명세는 테스트에서 띄운 앱에서 뽑는다(springdoc은 kasl-test를 따라 테스트에만 들어온다).
// 사이트는 kasl-test의 SiteOpenApiExportTest를 상속한 테스트(이름이 OpenApiExportTest로 끝난다)를 하나 둔다.
// 보통의 test가 그 테스트를 돌며 build/openapi/site.json을 쓰고, 프론트의 API 타입(frontendGenApi)이 이 파일을 읽는다.
val openApiFile = layout.buildDirectory.file("openapi/site.json")
tasks.withType<Test>().configureEach {
    systemProperty("kasl.openapi.output", openApiFile.get().asFile.absolutePath)
}
val testSourceSet = the<SourceSetContainer>()["test"]
tasks.named<Test>("test") {
    // 명세를 test의 출력으로 둔다: 파일만 지워졌으면 test가 UP-TO-DATE로 건너뛰지 않고 다시 돌아 명세를 쓴다
    outputs.file(openApiFile).withPropertyName("openApiSpec")
}

// ── 계약 테스트 ───────────────────────────────────────────────
// 모든 사이트에 똑같이 필요한 계약 테스트 다섯(앱 시작, 경계 규칙, API 명세 내보내기, 권한 표, 개인정보 열람 기록)을 만들어 테스트에 넣는다.
// 사이트가 같은 계약을 상속한 테스트를 두면 그것을 만들지 않고, kasl { siteTests { exclude("…") } }로 뺄 수 있다.
val kaslSiteTestsDir = layout.buildDirectory.dir("generated/sources/kaslSiteTests")
val kaslSiteTestsSummary = layout.buildDirectory.file("kasl/site-tests.txt")
val generateKaslSiteTests =
    tasks.register<GenerateKaslSiteTests>("generateKaslSiteTests") {
        description = "계약 테스트(앱 시작, 경계 규칙, API 명세, 권한 표, 개인정보 열람 기록)를 build/generated/sources/kaslSiteTests에 만듭니다"
        group = "kasl"
        mainClassFile = tasks.named<ResolveMainClassName>("resolveMainClassName").flatMap { it.outputFile }
        excludes = kasl.siteTests.excludes
        // 사이트가 직접 쓴 테스트(같은 계약을 상속했으면 만들지 않는다). 만든 폴더까지 넣으면 작업이 자기 출력에 의존하게 된다.
        siteTestSources.from(fileTree("src/test/java") { include("**/*.java") })
        outputDir = kaslSiteTestsDir
        summary = kaslSiteTestsSummary
    }
testSourceSet.java.srcDir(generateKaslSiteTests.flatMap { it.outputDir })
tasks.named<Test>("test") {
    val summaryFile = kaslSiteTestsSummary
    inputs.files(generateKaslSiteTests.flatMap { it.summary }).withPropertyName("kaslSiteTests")
    doFirst {
        val names = summaryFile.get().asFile.readLines().filter { it.isNotBlank() }
        logger.lifecycle(
            "KASL 계약 테스트 ${names.size}개를 더함" +
                (if (names.isEmpty()) "" else ": ${names.joinToString(", ")}") +
                " (빼려면 kasl { siteTests { exclude(\"…\") } }, build/generated/sources/kaslSiteTests)",
        )
    }
}

// ── 프론트 빌드 설정 파일 ─────────────────────────────────────
// 원본은 yaml 하나다. 코어의 BuildSettingsExport가 앱이 시작할 때와 같은 코드로 값을 읽어 파일 내용을 만든다.
// 커밋하는 생성 파일이다. check(build)가 다시 만들고, 바뀌었으면 알린다. 커밋에서 빠지면 ./kasl check all(CI)이 실패한다.
val frontendExists = kasl.frontendDir.map { it.asFile.isDirectory }
val renderedBuildSettings = layout.buildDirectory.file("kasl/build-settings.ts")
// 관리자 주소(kasl.admin.path). 프론트의 파일에는 쓰지 않고, 프론트 빌드에 환경 변수로만 넘긴다
val renderedAdminPath = layout.buildDirectory.file("kasl/admin-path.txt")
val buildSettingsTarget = kasl.frontendDir.file("src/generated/build-settings.ts")
val renderBuildSettings =
    tasks.register<JavaExec>("renderBuildSettings") {
        description = "application.yaml에서 프론트 빌드 설정의 내용을 만듭니다"
        group = "kasl"
        classpath = configurations["runtimeClasspath"]
        mainClass = "dev.isaacwell.kasl.autoconfigure.BuildSettingsExport"
        jvmArgs(ChildProcesses.UTF8_OUTPUT_JVM_ARGS)
        inputs.files(kasl.siteYaml).withPropertyName("siteYaml").withPathSensitivity(PathSensitivity.NONE)
        outputs.file(renderedBuildSettings)
        outputs.file(renderedAdminPath)
        argumentProviders.add(
            CommandLineArgumentProvider {
                listOf(
                    kasl.siteYaml
                        .get()
                        .asFile.absolutePath,
                    renderedBuildSettings.get().asFile.absolutePath,
                    renderedAdminPath.get().asFile.absolutePath,
                )
            },
        )
    }
val generateBuildSettings =
    tasks.register<GenerateBuildSettings>("generateBuildSettings") {
        description = "프론트의 src/generated/build-settings.ts를 application.yaml에서 다시 만듭니다. 바뀌었으면 알립니다"
        group = "kasl"
        source = renderBuildSettings.flatMap { renderedBuildSettings }
        target = buildSettingsTarget
        displayRoot = rootProject.layout.projectDirectory
        dependsOn(renderBuildSettings)
        onlyIf("프론트 폴더가 있을 때") { frontendExists.get() }
    }

// ── SBOM, 라이선스 검사, 고지 파일, 릴리스 정보 ───────────────────────────
// 백엔드 SBOM은 CycloneDX 플러그인이 만들고(실행 의존성만), Spring Boot 플러그인이 실행 jar의 META-INF/sbom/application.cdx.json에 넣는다
// (매니페스트 Sbom-Location). 프론트 SBOM은 Vite 플러그인(kasl())이 dist/kasl-sbom.cdx.json으로 쓰고 아래 bootJar가 kasl-frontend/에 넣는다.
// 서버의 kasl-cmd <사이트> sbom과 릴리스 빌드(./kasl release build)가 jar에서 둘을 읽는다.
tasks.named<CyclonedxDirectTask>("cyclonedxDirectBom") {
    includeConfigs.set(listOf(productionClasspath.name))
    // 빌드한 기기의 환경 값(CI 주소 등)을 싣지 않는다
    includeBuildSystem.set(false)
}
tasks.named<CyclonedxAggregateTask>("cyclonedxBom") {
    includeBuildSystem.set(false)
    // 이 빌드의 저장소 주소(git remote)를 싣지 않는다: 사이트의 비공개 저장소 주소가 실행 jar에 들어간다
    doLast { stripBuildVcsReferences(jsonOutput.get().asFile) }
}
val backendSbom = tasks.named<CyclonedxAggregateTask>("cyclonedxBom").flatMap { it.jsonOutput }
val runtimeArtifacts = productionClasspath.flatMap { it.incoming.artifacts.resolvedArtifacts }

// 허용 라이선스 목록 검사: GPL·AGPL 등이 섞이면 check와 bootJar가 멈춘다. 예외는 kasl { licenses { allow("group:name", "사유") } }
val checkKaslLicenses =
    tasks.register<CheckKaslLicenses>("checkKaslLicenses") {
        description = "백엔드 SBOM의 라이선스가 허용 목록에 드는지 확인합니다(GPL·AGPL 등이면 실패). 결과는 build/kasl/licenses/backend.txt"
        group = "verification"
        sbom = backendSbom
        allowed = kasl.licenses.allowed
        ownGroups.add(kaslGroup)
        report = layout.buildDirectory.file("kasl/licenses/backend.txt")
    }

// 고지 파일: SBOM의 목록, 모듈 jar의 META-INF/kasl/third-party/*.txt, 의존성 jar의 LICENSE·NOTICE 원문.
// 평문(법적 고지 원본)과 관리자 화면이 그리는 같은 내용의 JSON(META-INF/kasl/third-party-notices.json)을 함께 쓴다
val runtimeComponents = productionClasspath.flatMap { it.incoming.resolutionResult.rootComponent }
val generateThirdPartyNotices =
    tasks.register<GenerateThirdPartyNotices>("generateThirdPartyNotices") {
        description = "SBOM으로 고지 파일 META-INF/THIRD-PARTY-NOTICES.txt와 관리자 화면용 JSON을 만듭니다 (실행 jar에 들어갑니다)"
        group = "kasl"
        sbom = backendSbom
        classpath.from(productionClasspath)
        // 파일 이름 → group:name:version. 같은 빌드의 프로젝트(KASL 저장소 안의 데모)도 project ':…'가 아니라 좌표로 적는다
        artifactNames.set(
            runtimeArtifacts.zip(runtimeComponents) { artifacts, root ->
                val coordinates = mutableMapOf<String, String>()
                val seen = mutableSetOf<ResolvedComponentResult>()

                fun walk(component: ResolvedComponentResult) {
                    if (!seen.add(component)) return
                    component.moduleVersion?.let { coordinates[component.id.displayName] = "${it.group}:${it.name}:${it.version}" }
                    component.dependencies.filterIsInstance<ResolvedDependencyResult>().forEach { walk(it.selected) }
                }
                walk(root)
                artifacts.associate { artifact ->
                    val id = artifact.id.componentIdentifier
                    artifact.file.name to (coordinates[id.displayName] ?: id.displayName)
                }
            },
        )
        // KASL 자신의 라이선스. 같은 빌드의 모듈과 kasl-bom은 SBOM에 라이선스가 없다
        groupLicenses.put(kaslGroup, "Apache-2.0")
        outputDir = layout.buildDirectory.dir("generated/kasl-notices")
    }

// 릴리스 정보: 관리자 화면의 버전 정보. 릴리스 빌드가 -Pkasl.release.tag·-Pkasl.release.commit을 준다
val generateKaslReleaseInfo =
    tasks.register<GenerateKaslReleaseInfo>("generateKaslReleaseInfo") {
        description = "실행 jar의 릴리스 정보 META-INF/kasl/release.properties(KASL 버전, 사이트 버전, 릴리스 태그·커밋)를 씁니다"
        group = "kasl"
        values.put("kasl.version", KaslVersions.KASL)
        values.put("site.version", provider { project.version.toString() })
        listOf("tag", "commit").forEach { name ->
            providers.gradleProperty("kasl.release.$name").orNull?.let { values.put("release.$name", it) }
        }
        outputDir = layout.buildDirectory.dir("generated/kasl-release-info")
    }
the<SourceSetContainer>()["main"].resources.srcDir(generateThirdPartyNotices.flatMap { it.outputDir })
the<SourceSetContainer>()["main"].resources.srcDir(generateKaslReleaseInfo.flatMap { it.outputDir })

// ── 개발용 DB의 부트스트랩 SQL ─────────────────────────────────────────
// 역할과 스키마를 처음 만드는 SQL은 kasl-core의 jar에 있다. 개발용 컨테이너(./kasl start --no-app)가 쓰게 꺼내 둔다.
tasks.register<Sync>("extractBootstrapSql") {
    description = "kasl-core의 부트스트랩 SQL을 build/kasl/bootstrap/bootstrap.sql로 꺼냅니다 (./kasl start --no-app가 씁니다)"
    group = "kasl"
    val runtimeClasspath = configurations["runtimeClasspath"]
    from({ runtimeClasspath.filter { it.name.startsWith("kasl-core") }.map { zipTree(it) } }) {
        include("db/bootstrap/bootstrap.sql")
        eachFile { path = name }
        includeEmptyDirs = false
    }
    into(layout.buildDirectory.dir("kasl/bootstrap"))
}

// ── 개발 도구 (kasl-devtools) ─────────────────────────
// 사이트의 실행 스크립트(루트의 kasl, kasl.cmd)가 이 작업으로 도구를 <루트>/build/kasl-dev/에 설치하고, 설치된 시작 스크립트를 부른다.
// lib/에 jar, bin/에 시작 스크립트가 놓이고, kaslInfra=recommended면 lib/에 권장 인프라의 도구, share/에 서버 도구 번들이 더 놓인다.
// 도구는 KASL과 같은 버전이다. Gradle은 설치만 하고, 도구가 띄우는 컨테이너·앱은 Gradle 밖에서 돈다.
// 사이트의 잠금 파일에는 넣지 않는다: 버전이 kaslVersion으로 정해지고 kasl-devtools가 내보낸 POM이 아래 의존성의 버전을 고정한다.
val kaslDevtools =
    configurations.create("kaslDevtools") {
        description = "사이트 개발 도구(kasl-devtools)와 그 실행 의존성"
        isCanBeConsumed = false
        isCanBeResolved = true
        resolutionStrategy.deactivateDependencyLocking()
    }
dependencies {
    "kaslDevtools"("$kaslGroup:kasl-devtools:${KaslVersions.KASL}")
    // 권장 인프라의 명령(deploy, push secrets, install server-tools)과 릴리스의 pgaudit DB 이미지. 진입점(KaslDevtools)이 ServiceLoader로 찾는다
    if (kaslInfraRecommended) {
        "kaslDevtools"("$kaslGroup:kasl-infra-tools:${KaslVersions.KASL}")
    }
}
// 서버 도구 번들: 같은 버전의 kasl-infra-server.tar.gz. 운영자 PC의 ./kasl ops install server-tools가 서버로 보낸다.
// KASL 저장소 안의 사이트(데모 사이트)는 배포된 번들 대신 같은 빌드의 :kasl-infra-server가 만든 번들을 받는다. kasl-devtools도 같은
// 빌드의 프로젝트로 바꿔 쓰지만, 번들은 모듈 좌표가 아니라 파일이라 의존성 치환을 쓰지 못해 프로젝트에 직접 의존한다.
// 그 프로젝트는 속성(attribute) Category=kasl-infra-server-bundle인 내보내기 설정(serverToolsBundle)으로 번들을 내놓는다(infra/kasl-infra-server).
val kaslServerToolsInBuild = rootProject.findProject(":kasl-infra-server") != null
val kaslServerTools =
    configurations.create("kaslServerTools") {
        description = "서버 도구 번들(kasl-infra-server.tar.gz). kaslVersion과 같은 버전"
        isCanBeConsumed = false
        isCanBeResolved = true
        isTransitive = false
        resolutionStrategy.deactivateDependencyLocking()
        if (kaslServerToolsInBuild) {
            attributes { attribute(Category.CATEGORY_ATTRIBUTE, objects.named("kasl-infra-server-bundle")) }
        }
    }
// kaslInfra=none이면 번들을 받지 않는다(설정은 비어 있다).
dependencies {
    if (kaslInfraRecommended) {
        if (kaslServerToolsInBuild) {
            "kaslServerTools"(project(":kasl-infra-server"))
        } else {
            "kaslServerTools"("$kaslGroup:kasl-infra-server:${KaslVersions.KASL}@tar.gz")
        }
    }
}
val kaslDevStartScripts =
    tasks.register<CreateStartScripts>("kaslDevStartScripts") {
        description = "개발 도구의 시작 스크립트(kasl-dev, kasl-dev.bat)를 만듭니다"
        group = "kasl"
        mainClass = "dev.isaacwell.kasl.devtools.KaslDevtools"
        applicationName = "kasl-dev"
        classpath = kaslDevtools
        outputDir = layout.buildDirectory.dir("kasl/kasl-dev-scripts").get().asFile
        // 짧게 돌고 끝나는 명령이라 시작 시간을 줄인다. 바꾸려면 JAVA_OPTS나 KASL_DEV_OPTS
        // zstd-jni(deploy의 이미지 압축)가 네이티브 라이브러리를 읽을 때의 JDK 경고를 끈다
        // -Dkasl.infra: none이면 모르는 명령(권장 인프라의 명령)에 kaslInfra를 안내한다(KaslDevtools.INFRA_PROPERTY)
        // attach·core dump 끄기: ops push secrets가 보관소를 한 번에 읽는 동안 값이 heap dump·core 파일로 남지 않게 한다.
        // 명령이 실행 때 이 둘을 확인하고 빠졌으면 보관소를 열지 않는다(MemoryGuard)
        defaultJvmOpts =
            listOf(
                "-XX:+UseSerialGC",
                "-XX:TieredStopAtLevel=1",
                "-Xshare:auto",
                "--enable-native-access=ALL-UNNAMED",
                "-XX:+DisableAttachMechanism",
                "-XX:-CreateCoredumpOnCrash",
                "-Dkasl.infra=$kaslInfra",
            )
    }
// 사이트가 켠 KASL 선택 모듈의 목록: 권장 인프라의 ops check site-conf가 deploy/site.conf의 MODULES와 비교한다.
// 빌드 파일에 적은 의존성만 본다(풀지 않는다: 잠금 파일을 갱신하기 전에도 ./kasl이 돌아야 한다)
val writeKaslModules =
    tasks.register<WriteKaslModules>("writeKaslModules") {
        description = "백엔드 의존성에 적은 KASL 선택 모듈(board, moderation, member, comment, ai, commerce)의 목록을 씁니다. installKaslDev가 설치합니다"
        group = "kasl"
        declaredModules.set(
            productionClasspath.map { configuration ->
                configuration.allDependencies.filter { it.group == kaslGroup }.map { it.name }.toSet()
            },
        )
        output = layout.buildDirectory.file("kasl/kasl-modules.txt")
    }
tasks.register<Sync>("installKaslDev") {
    description = "개발 도구(kasl-devtools, kaslInfra=recommended면 권장 인프라의 도구와 서버 도구 번들)를 <루트>/build/kasl-dev/에 설치합니다. 실행 스크립트 kasl이 실행합니다"
    group = "kasl"
    into(rootProject.layout.buildDirectory.dir("kasl-dev"))
    into("lib") { from(kaslDevtools) }
    into("bin") { from(kaslDevStartScripts) }
    // 도구가 찾는 자리는 버전이 없는 이름이다(ServerToolsCommand.SITE_BUNDLE)
    into("share") {
        from(kaslServerTools)
        rename { "kasl-infra-server.tar.gz" }
    }
    // 권장 인프라의 ops check site-conf가 읽는 선택 모듈 목록(share/kasl-modules.txt)
    if (kaslInfraRecommended) {
        into("share") { from(writeKaslModules) }
    }
}

// ── 버전과 모듈의 일치 검사 ─────────────────────────────────────────
val checkKaslNpmVersions =
    tasks.register<CheckKaslNpmVersions>("checkKaslNpmVersions") {
        description = "frontend/package.json의 KASL npm 패키지(@isaacwell/*) 버전이 kaslVersion과 같은지 확인합니다"
        group = "verification"
        packageJson = kasl.frontendDir.file("package.json")
        kaslVersion = KaslVersions.KASL
    }
val checkKaslModules =
    tasks.register<CheckKaslModules>("checkKaslModules") {
        description = "백엔드의 KASL 선택 모듈 의존성과 frontend/src/site.ts의 modules가 같은지 확인합니다"
        group = "verification"
        siteTs = kasl.frontendDir.file("src/site.ts")
        val root = productionClasspath.flatMap { it.incoming.resolutionResult.rootComponent }
        backendModules.set(
            root.map { component ->
                val names = mutableSetOf<String>()
                val seen = mutableSetOf<Any>()
                val queue = ArrayDeque(listOf(component))
                while (queue.isNotEmpty()) {
                    val next = queue.removeFirst()
                    if (!seen.add(next.id)) {
                        continue
                    }
                    when (val id = next.id) {
                        is ModuleComponentIdentifier -> if (id.group == kaslGroup) names += id.module
                        is ProjectComponentIdentifier -> if (id.projectName.startsWith("kasl-")) names += id.projectName
                    }
                    next.dependencies.filterIsInstance<ResolvedDependencyResult>().forEach { queue.add(it.selected) }
                }
                names
            },
        )
    }
val checkKaslGradleVersion =
    tasks.register<CheckKaslGradleVersion>("checkKaslGradleVersion") {
        description = "Gradle이 KASL이 요구하는 최소 버전(${KaslVersions.MIN_GRADLE}) 이상인지 확인합니다"
        group = "verification"
        minimum = KaslVersions.MIN_GRADLE
    }

// ── KASL이 관리하는 파일 검사 ───────────────────────────────────────────────
// KASL이 관리하는 사이트 파일(실행 스크립트, CI, Renovate, 스킬, Gradle wrapper 등)이 이 버전의 원본과 같은지 kasl-devtools의
// `upgrade --check`로 본다. 다르면 `./kasl upgrade`로 덮어쓴다. 종료 코드만 본다(0 같음, 1 다름, 그 밖은 실패):
// kasl-devtools는 이 플러그인과 같은 버전(KaslVersions.KASL)을 받으므로 명령이 없는 경우는 없다.
// 이 작업, installKaslDev, 설치 자리 build/kasl-dev/와 시작 스크립트 이름 kasl-dev는 실행 스크립트와 플러그인 사이의 계약이라 이름을 바꾸지 않는다.
// KASL 저장소 안의 사이트(데모)는 KASL이 관리하는 파일을 갖지 않으므로 건너뛴다.
val kaslInRepository = rootProject.findProject(":kasl-core") != null

val checkKaslManagedFiles =
    tasks.register<JavaExec>("checkKaslManagedFiles") {
        description = "KASL이 관리하는 사이트 파일이 이 버전의 원본과 같은지 확인합니다 (kasl-devtools upgrade --check)"
        group = "verification"
        classpath = kaslDevtools
        mainClass = "dev.isaacwell.kasl.devtools.KaslDevtools"
        args("upgrade", "--check")
        // 다른 파일 목록을 Windows에서도 UTF-8로 찍게 한다
        jvmArgs(ChildProcesses.UTF8_OUTPUT_JVM_ARGS)
        val siteRoot = rootProject.layout.projectDirectory.asFile
        workingDir = siteRoot
        environment("KASL_DEV_ROOT", siteRoot.absolutePath)
        isIgnoreExitValue = true
        onlyIf("KASL 저장소 밖의 사이트일 때") {
            if (kaslInRepository) {
                // 건너뛴 검사가 아니라 대상이 없다: 데모는 생성한 사이트가 아니어서 KASL이 관리하는 파일이 없다(생성한 사이트의 것은 test new-site ④·⑤-2가 본다)
                logger.lifecycle("KASL이 관리하는 파일: KASL 저장소 안의 사이트라 대상이 없습니다(생성한 사이트는 test new-site가 확인합니다)")
            }
            !kaslInRepository
        }
        doLast {
            when (val exit = executionResult.get().exitValue) {
                0 -> {}

                1 ->
                    throw GradleException(
                        "KASL이 관리하는 파일이 kaslVersion(${KaslVersions.KASL})의 원본과 다릅니다. ./kasl upgrade로 맞추세요.",
                    )

                2 ->
                    throw GradleException(
                        "KASL이 관리하는 파일 검사(kasl-devtools upgrade --check)가 멈췄습니다(종료 코드 2). 위 출력의 안내를 보세요(예: gradle.properties의 kaslCi).",
                    )

                else ->
                    throw GradleException("KASL이 관리하는 파일 검사(kasl-devtools upgrade --check)가 실패했습니다(종료 코드 $exit).")
            }
        }
    }

// ── 프론트 빌드와 산출물 ───────────────
val frontendInstall =
    tasks.register<Exec>("frontendInstall") {
        description = "프론트 의존성을 잠금 파일대로 설치합니다 (npm ci --ignore-scripts). 설치된 node_modules가 잠금 파일과 같으면 건너뜁니다"
        group = "kasl"
        workingDir = kasl.frontendDir.get().asFile
        // 의존성의 설치 스크립트(preinstall·install·postinstall)를 돌리지 않는다. 공급망 공격이 흔히 쓰는 길이다
        commandLine(ChildProcesses.npm(), "ci", "--ignore-scripts")
        // 새 사이트에는 잠금 파일이 없다(생성기가 만들지 않는다). 건너뛰면 뒤의 npm 명령이 "not found"로만 실패해 까닭을 알 수 없으므로,
        // 설치할 의존성이 있는데 잠금 파일이 없으면 만드는 법을 알리며 여기서 멈춘다
        val needsLock = {
            val packageJson = workingDir.resolve("package.json")
            !workingDir.resolve("package-lock.json").isFile &&
                packageJson.isFile &&
                Regex("\"(devD|d)ependencies\"").containsMatchIn(packageJson.readText())
        }
        // 폴더가 있어도 잠금 파일과 다르면 다시 설치한다: 패키지가 늘어난 변경을 받은 뒤 그대로 빌드하면 "failed to resolve import"로만 실패한다.
        // 규칙과 표시 파일은 개발용 명령의 자동 설치(FrontendModules)와 같다(InstalledModules)
        val modules = { InstalledModules.state(workingDir.toPath()) { JsonSlurper().parseText(it) } }
        onlyIf("프론트를 빌드하고 node_modules가 없거나 잠금 파일과 다를 때") {
            kasl.frontendBuild.get() &&
                (workingDir.resolve("package-lock.json").isFile || needsLock()) &&
                modules() != InstalledModules.State.CURRENT
        }
        doFirst {
            if (modules() == InstalledModules.State.STALE) {
                logger.lifecycle("frontend/node_modules가 package-lock.json과 달라 npm ci로 다시 설치합니다")
            }
            InstalledModules.beforeInstall(workingDir.toPath())
        }
        doLast { InstalledModules.afterInstall(workingDir.toPath()) }
        doFirst {
            if (needsLock()) {
                throw GradleException(
                    "프론트의 잠금 파일(package-lock.json)이 없습니다. 처음 한 번 ./kasl update dependency-locks로 만들고 커밋한 뒤 다시 실행하세요.",
                )
            }
        }
    }
val frontendBuild =
    tasks.register<Exec>("frontendBuild") {
        description = "프론트를 빌드합니다 (npm run build → dist/)"
        group = "kasl"
        workingDir = kasl.frontendDir.get().asFile
        commandLine(ChildProcesses.npm(), "run", "build")
        // 프론트를 빌드하지 않는 사이트에서는 jar를 만든다고 프론트의 파일을 쓰지 않는다.
        dependsOn(kasl.frontendBuild.map { if (it) listOf(generateBuildSettings, frontendInstall) else emptyList() })
        // "관리자 주소가 빌드 파일에 없다" 검사가 실제로 돌게 사이트 설정의 관리자 주소를 넘긴다.
        // 설정 파일에 값이 없는 사이트(주소를 서버의 환경 변수로만 주는 경우)는 넘길 값이 없어 그 검사가 돌지 않는다:
        // 그때는 프론트 빌드가 건너뛰었다고 알린다. 미리 준 환경 변수 KASL_ADMIN_PATH가 있으면 그대로 둔다.
        val adminPathFile = renderedAdminPath
        doFirst {
            val file = adminPathFile.get().asFile
            val adminPath = if (file.isFile) file.readText().trim() else ""
            if (adminPath.isNotEmpty()) {
                environment("KASL_ADMIN_PATH", adminPath)
            }
        }
        // 검사와 빌드가 node_modules/.vite 같은 폴더를 함께 쓰므로 나란히 돌리지 않는다.
        mustRunAfter("frontendCheck")
        onlyIf("프론트를 빌드하게 돼 있고 package.json이 있을 때") {
            kasl.frontendBuild.get() && workingDir.resolve("package.json").isFile
        }
    }

// ── 프론트의 API 타입 ─────────────────────────────────────────
// 커밋하는 생성 파일(src/generated/site-api.ts)을 백엔드의 test가 쓴 명세(build/openapi/site.json)로 다시 만든다(npm run gen:api).
// 내용이 같으면 쓰지 않고, 다시 썼으면 한 줄 알린다. 커밋에서 빠지면 ./kasl check all(CI)이 실패한다.
// test를 건너뛴 실행(-x test)에서는 만들지 않는다: 남은 명세는 지난 것이라 커밋된 파일을 지난 내용으로 되돌리게 된다.
val testTask = tasks.named<Test>("test")
val frontendGenApi =
    tasks.register<Exec>("frontendGenApi") {
        description = "백엔드 테스트가 쓴 API 명세로 프론트의 API 타입(src/generated/site-api.ts)을 다시 만듭니다 (npm run gen:api)"
        group = "kasl"
        workingDir = kasl.frontendDir.get().asFile
        commandLine(ChildProcesses.npm(), "run", "--silent", "gen:api")
        dependsOn(frontendInstall, testTask)
        inputs.files(openApiFile).withPropertyName("openApiSpec").withPathSensitivity(PathSensitivity.NONE)
        val packageJson = kasl.frontendDir.file("package.json")
        val graph = gradle.taskGraph
        val testPath = testTask.map { it.path }
        onlyIf("package.json에 gen:api 스크립트가 있을 때") {
            val file = packageJson.get().asFile
            kasl.frontendBuild.get() && file.isFile && file.readText().contains("\"gen:api\"")
        }
        onlyIf("이번 실행에서 백엔드 테스트가 돌 때") {
            val ran = graph.hasTask(testPath.get())
            if (!ran) {
                logger.lifecycle("테스트를 건너뛰어 API 타입(src/generated/site-api.ts)을 다시 만들지 않았습니다")
            }
            ran
        }
    }

// 프론트의 검사: 타입, 린트, 포맷, 단위 테스트(npm run check). 새 API 타입으로 타입을 검사하도록 frontendGenApi 뒤에 돈다.
val frontendCheck =
    tasks.register<Exec>("frontendCheck") {
        description = "프론트를 검사합니다 (npm run check: 타입, 린트, 테스트)"
        group = "verification"
        workingDir = kasl.frontendDir.get().asFile
        commandLine(ChildProcesses.npm(), "run", "check")
        dependsOn(
            kasl.frontendBuild.map {
                if (it) listOf(generateBuildSettings, frontendInstall, testTask, frontendGenApi) else emptyList()
            },
        )
        onlyIf("프론트를 빌드하게 돼 있고 package.json이 있을 때") {
            kasl.frontendBuild.get() && workingDir.resolve("package.json").isFile
        }
    }
// 릴리스·실행 jar(bootJar → frontendBuild)는 테스트를 돌리지 않으므로 frontendGenApi에 기대지 않고, 함께 돌 때만 그 뒤에 돈다
frontendBuild.configure { mustRunAfter(frontendGenApi) }

// 운영 jar에 테스트 지원 코드가 들어가면 안 된다.
// kasl-test에는 테스트용 인증기와 테스트용 검사기·이미지 처리기가 있다. kasl-test가 끌고 오는 테스트 전용 라이브러리도 같다:
// springdoc(운영에서 API 명세를 내주지 않는다), Testcontainers, JUnit·Mockito·AssertJ·ArchUnit, Spring의 테스트 모듈.
// H2는 어디서도 쓰지 않는다(실제 PostgreSQL만 쓴다).
val forbiddenProductionGroups =
    setOf(
        "org.springdoc",
        "org.testcontainers",
        "org.junit.jupiter",
        "org.junit.platform",
        "org.junit.vintage",
        "junit",
        "org.mockito",
        "org.assertj",
        "com.tngtech.archunit",
        "com.h2database",
    )
val forbiddenProductionModules =
    setOf("org.springframework:spring-test", "org.springframework.security:spring-security-test")

fun forbiddenInProduction(
    group: String,
    module: String,
): Boolean =
    (group == kaslGroup && module == "kasl-test") ||
        group in forbiddenProductionGroups ||
        "$group:$module" in forbiddenProductionModules ||
        (group == "org.springframework.boot" && (module == "spring-boot-test" || module.endsWith("-test") || module.contains("-test-")))

/** 이 구성이 데려오는 모든 구성 요소에서 조건에 맞는 것의 이름. */
fun findComponents(
    root: ResolvedComponentResult,
    matches: (ComponentIdentifier) -> Boolean,
): List<String> {
    val seen = mutableSetOf<Any>()
    val queue = ArrayDeque(listOf(root))
    val found = mutableListOf<String>()
    while (queue.isNotEmpty()) {
        val component = queue.removeFirst()
        if (!seen.add(component.id)) {
            continue
        }
        if (matches(component.id)) {
            found += component.id.displayName
        }
        component.dependencies.filterIsInstance<ResolvedDependencyResult>().forEach { queue.add(it.selected) }
    }
    return found.sorted()
}

// 모의 결제는 실제로 결제하지 않고 주문을 결제 완료로 처리한다. testAndDevelopmentOnly로 선언하면 개발용 실행 jar(bootDevJar)와 테스트에만
// 들어가고 배포하는 실행 jar에는 들어가지 않는다. 다른 구성으로 선언하면 여기서 실패하므로, 배포하기 전에 사람이 의존성을 제거할 일이 없다
val commerceMock = "kasl-commerce-mock"

val checkProductionClasspath =
    tasks.register("checkProductionClasspath") {
        description = "운영 jar의 의존성에 kasl-test, 테스트 전용 라이브러리(springdoc, Testcontainers, JUnit 등), 모의 결제(kasl-commerce-mock)가 없는지 확인합니다"
        group = "verification"
        val components = configurations["runtimeClasspath"].incoming.resolutionResult.rootComponent
        val productionComponents = productionClasspath.flatMap { it.incoming.resolutionResult.rootComponent }
        doLast {
            val mock =
                findComponents(productionComponents.get()) { id ->
                    (id is ModuleComponentIdentifier && id.group == kaslGroup && id.module == commerceMock) ||
                        (id is ProjectComponentIdentifier && id.projectName == commerceMock)
                }
            if (mock.isNotEmpty()) {
                throw GradleException(
                    "운영 의존성(productionRuntimeClasspath)에 모의 결제가 들어 있습니다: $mock\n" +
                        "모의 결제는 실제로 결제하지 않고 주문을 결제 완료로 처리하므로 운영 jar에 들어가면 안 됩니다. " +
                        "backend/build.gradle.kts에서 testAndDevelopmentOnly(\"$kaslGroup:$commerceMock\")로 선언하세요. " +
                        "개발용 실행(./kasl start, ./kasl dev)과 테스트에서는 그대로 사용할 수 있습니다.",
                )
            }
            val found =
                findComponents(components.get()) { id ->
                    (id is ModuleComponentIdentifier && forbiddenInProduction(id.group, id.module)) ||
                        (id is ProjectComponentIdentifier && id.projectName == "kasl-test")
                }
            if (found.isNotEmpty()) {
                val kaslTest = found.any { it.contains("kasl-test") }
                throw GradleException(
                    (if (kaslTest) "운영 의존성(runtimeClasspath)에 kasl-test가 들어 있습니다" else "운영 의존성(runtimeClasspath)에 테스트 전용 라이브러리가 들어 있습니다") +
                        ": $found\n" +
                        "kasl-test와 테스트 전용 라이브러리(springdoc, Testcontainers, JUnit, Mockito, AssertJ, ArchUnit, Spring의 테스트 모듈, H2)는 " +
                        "testImplementation으로만 씁니다. 테스트용 인증기와 API 명세 화면이 운영 jar에 들어가면 안 됩니다.",
                )
            }
        }
    }

// 개발용 실행 jar: bootJar와 같은 내용에 개발 전용 의존성(developmentOnly, testAndDevelopmentOnly)을 더한다. 이 PC에서 사이트를 실행하는 명령
// (./kasl start, dev, test e2e, site conditions)이 사용한다. 배포 이미지를 만드는 명령은 build/libs의 jar만 읽으므로 폴더를 나눠 둔다
val mainRuntimeClasspath = the<SourceSetContainer>()["main"].runtimeClasspath
val bootDevJar =
    tasks.register<BootJar>("bootDevJar") {
        description = "개발용 실행 jar를 build/dev-libs에 만듭니다. bootJar의 내용에 개발 전용 의존성(모의 결제 등)을 더합니다. 배포하지 않습니다"
        group = "build"
        val production = tasks.named<BootJar>("bootJar")
        destinationDirectory = layout.buildDirectory.dir("dev-libs")
        mainClass = production.flatMap { it.mainClass }
        targetJavaVersion = production.flatMap { it.targetJavaVersion }
        classpath(mainRuntimeClasspath)
        resolvedArtifacts(configurations.named("runtimeClasspath").flatMap { it.incoming.artifacts.resolvedArtifacts })
    }

listOf(tasks.named<BootJar>("bootJar"), bootDevJar).forEach { jar ->
    jar.configure {
        dependsOn(checkProductionClasspath, frontendBuild, checkKaslLicenses)
        // 백엔드의 FrontendManifest가 읽는 자리: classpath:kasl-frontend/kasl-manifest.json과 그 옆의 client/, prerendered/.
        // 프론트 SBOM(kasl-sbom.cdx.json)도 함께 넣는다: 서버 명령 sbom과 릴리스 빌드가 읽는다. client/ 밖이라 공개로 내주지 않는다.
        // 화면 고지의 JSON(kasl-notices.json)도 넣는다: 관리자 화면의 오픈소스 고지가 읽는다. 역시 client/ 밖이라 공개로 내주지 않는다.
        // 테스트의 클래스패스에는 넣지 않는다: 사이트의 테스트는 프론트 산출물 없이 돈다.
        from(kasl.frontendDir.dir("dist")) {
            into("BOOT-INF/classes/kasl-frontend")
            include("kasl-manifest.json", "kasl-sbom.cdx.json", "kasl-notices.json", "client/**", "prerendered/**")
        }
    }
}

tasks.named("check") {
    dependsOn(
        generateBuildSettings,
        frontendGenApi,
        checkProductionClasspath,
        frontendCheck,
        checkKaslNpmVersions,
        checkKaslModules,
        checkKaslGradleVersion,
        checkKaslManagedFiles,
        checkKaslLicenses,
    )
}
