plugins {
    application
    id("dev.isaacwell.kasl.base")
}

// kasl-repo-tools: KASL 저장소에서만 쓰는 개발 도구. 검사(check …), 빌드·테스트, 새 사이트 만들기, 데모 실행, 설명서, E2E.
// 내보내지 않는다. 루트의 실행 스크립트 kasl-repo가 이 모듈의 installDist를 부른다. kasl-devtools(공통 부품과 사이트·운영자 명령)도
// 함께 담는다.
description = "KASL 저장소 검사 도구(내보내지 않음)"

application {
    mainClass = "dev.isaacwell.kasl.repotools.KaslDev"
    applicationName = "kasl-dev"
    // 짧게 돌고 끝나는 명령이라 시작 시간을 줄인다
    // --enable-native-access: zstd-jni(ops deploy의 이미지 압축)가 네이티브 라이브러리를 읽을 때의 JDK 경고를 끈다
    applicationDefaultJvmArgs =
        listOf("-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1", "-Xshare:auto", "--enable-native-access=ALL-UNNAMED")
}

dependencies {
    implementation(platform(project(":kasl-bom")))
    implementation(project(":kasl-devtools"))
    // 권장 인프라의 릴리스 확장(pgaudit DB 이미지)과 check deploy·test new-site가 쓰는 site.conf 검사. ops 명령은 사이트 저장소에서만
    // 쓴다: ./kasl-repo에는 나오지 않는다
    implementation(project(":kasl-infra-tools"))
    // 새 사이트 생성기. new site, test new-site, check deploy가 작업 폴더의 템플릿 원본으로 사이트를 만들 때 쓴다
    implementation(project(":kasl-new-site"))
    // YAML(application.yaml, 워크플로) 읽기
    implementation("tools.jackson.dataformat:jackson-dataformat-yaml")
    // YAML 1.1 읽기(check deploy ⑦의 워크플로, test new-site ③-3의 application.yaml)
    implementation("org.yaml:snakeyaml")
    // 작업 결과 파일을 형식 정의(JSON 스키마 2020-12)로 검증 (check deploy ⑧)
    implementation("com.networknt:json-schema-validator")
    // npm 패키지(.tgz)의 목록 (test new-site ②)
    implementation(libs.commons.compress)
    // json-schema-validator가 쓰는 로그 API(SLF4J)의 빈 구현. 없으면 실행마다 "No SLF4J providers" 경고가 찍힌다
    runtimeOnly("org.slf4j:slf4j-nop")

    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.assertj:assertj-core")
}

// 금지 표현 검사(ForbiddenTermsTest)가 읽는 한국어 문구와 사용 설명서. 이것만 바뀌어도 테스트를 다시 돌린다
fun repoTree(
    dir: String,
    pattern: String,
) = layout.settingsDirectory
    .dir(dir)
    .asFileTree
    .matching { include(pattern) }

val forbiddenTermsSources =
    files(
        repoTree("docs/manual", "**/*.md"),
        repoTree("frontend/packages/kasl/src", "**/messages/ko*.ts"),
        repoTree("backend", "*/src/main/resources/messages/**/*.properties"),
        repoTree("examples/demo-site/backend/src/main/resources/messages", "**/*.properties"),
        repoTree("examples/demo-site/frontend/src", "**/*.ts"),
        repoTree("tools/kasl-new-site/src/main/site-template", "backend/src/main/resources/messages/**/*.properties"),
        repoTree("tools/kasl-new-site/src/main/site-template", "frontend/src/i18n.ts.tmpl"),
    )

// 설명서 원고 검사(ManualPdfCommandTest)가 부르는 검사 코드와 테스트용 원고, 저장소의 운영자 설명서
val manualCheckSources =
    files(
        repoTree("frontend/scripts/manual", "**/*"),
        repoTree("docs/manual", "**/*"),
    )

// 개발 도구·문서 용어 검사(DevTermsTest)가 읽는 개발 도구와 문서. 빌드 결과와 내려받은 의존성은 뺀다
val devTermsSources =
    files(
        listOf("tools", "infra", "scripts", "backend/gradle-plugin").map { dir ->
            layout.settingsDirectory
                .dir(dir)
                .asFileTree
                .matching { exclude("**/build/**", "**/node_modules/**", "**/.gradle/**") }
        },
        listOf("docs/dev-setup", "docs/site-guide", "docs/environment", "docs/recipes", "docs/manual/operator").map { dir ->
            repoTree(dir, "**/*.md")
        },
        layout.settingsDirectory.file("CLAUDE.md"),
        layout.settingsDirectory.file("README.md"),
    )

// 공개 문서 문체 검사(DocStyleTest)가 읽는 문서와 공개 트리 제외 목록. 빌드 결과, 내려받은 의존성, 작업 트리 사본은 뺀다
val docStyleSources =
    files(
        layout.settingsDirectory
            .asFileTree
            .matching {
                include("**/*.md", "**/*.md.tmpl")
                exclude("**/build/**", "**/node_modules/**", "**/.gradle/**", ".claude/worktrees/**", "internal-docs/**", "spikes/**")
            },
        layout.settingsDirectory.file("scripts/public/exclude.txt"),
    )

// 워크플로 검사(RepoWorkflowsTest, CiWorkflowTest, ReleaseWorkflowTest)가 읽는 워크플로와, 배포와 묶인 프론트의 값
val workflowSources =
    files(
        repoTree(".github/workflows", "*"),
        layout.settingsDirectory.file("frontend/.nvmrc"),
        repoTree("frontend/packages", "*/package.json"),
    )

// 의존성 검증 예외 검사(VerificationMetadataTest)가 읽는 검증 파일 두 개
val verificationMetadataSources =
    files(
        layout.settingsDirectory.file("gradle/verification-metadata.xml"),
        layout.settingsDirectory.file("backend/gradle-plugin/gradle/verification-metadata.xml"),
    )

// 법령 인용 검사(LawCitationsTest)가 읽는 기준 자료와 공개 파일. 빌드 결과와 내려받은 의존성, 법령 원문 사본은 뺀다
val lawCitationSources =
    files(
        repoTree("backend", "*/src/main/**"),
        repoTree("frontend/packages", "*/src/**"),
        listOf("docs", "examples").map { dir ->
            layout.settingsDirectory
                .dir(dir)
                .asFileTree
                .matching { exclude("**/build/**", "**/node_modules/**", "**/.gradle/**", "**/dist/**", "legal-sources/**") }
        },
    )

// 실행 비트 검사(ExecutableBitsRepositoryTest)가 읽는 git의 권한. 파일 입력은 내용만 보므로, 권한만 바꾼 커밋에도 테스트가 다시
// 돌도록 경로와 권한을 따로 입력으로 준다. 내용의 해시는 뺀다: 넣으면 다른 파일을 고칠 때마다 다시 돈다. git이 없으면 빈 값이다
val trackedFileModes =
    providers
        .provider {
            try {
                val output =
                    providers.exec {
                        commandLine("git", "-C", layout.settingsDirectory.asFile.path, "ls-files", "-s", "-z")
                        isIgnoreExitValue = true
                    }
                if (output.result.get().exitValue == 0) {
                    output.standardOutput.asText
                        .get()
                        .split('\u0000')
                        .filter { it.isNotEmpty() }
                        .joinToString("\n") { it.substringBefore(' ') + " " + it.substringAfter('\t') }
                } else {
                    ""
                }
            } catch (e: Exception) {
                ""
            }
        }

// 커밋하는 사이트용 API 목록(scripts/public-api/의 java.txt·settings.txt)을 모듈의 컴파일 결과로 다시 만든다. 루트의 check가 부른다. 목록이
// 아직 하나도 없으면 만들지 않는다(처음에는 ./kasl-repo update public-api). 내용이 같으면 쓰지 않는다
val publicApiModules =
    layout.settingsDirectory
        .dir("backend")
        .asFile
        .listFiles { dir -> dir.name.startsWith("kasl-") && dir.name != "kasl-bom" && File(dir, "build.gradle.kts").isFile }
        .orEmpty()
        .map { it.name }
        .sorted()
val generatePublicApiList =
    tasks.register<JavaExec>("generatePublicApiList") {
        description = "사이트용 API 목록(scripts/public-api/의 java.txt·settings.txt)을 다시 만듭니다"
        group = "build"
        classpath = sourceSets.main.get().runtimeClasspath
        mainClass = "dev.isaacwell.kasl.repotools.checkpublicapi.PublicApiFiles"
        args(layout.settingsDirectory.asFile.path)
        dependsOn(publicApiModules.map { ":$it:classes" })
    }

tasks.test {
    inputs.property("trackedFileModes", trackedFileModes)
    inputs.files(forbiddenTermsSources).withPropertyName("forbiddenTermsSources").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.files(devTermsSources).withPropertyName("devTermsSources").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.files(manualCheckSources).withPropertyName("manualCheckSources").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.files(workflowSources).withPropertyName("workflowSources").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.files(docStyleSources).withPropertyName("docStyleSources").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.files(lawCitationSources).withPropertyName("lawCitationSources").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs
        .files(verificationMetadataSources)
        .withPropertyName("verificationMetadataSources")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    // 데모 프론트의 생성 파일(src/generated)도 읽으므로, 같은 빌드에서 다시 만들면 그 뒤에 돈다
    mustRunAfter(":demo-site:generateBuildSettings", ":generateDemoApiTypes")
    // 용어 검사가 scripts/를 읽는다
    mustRunAfter(generatePublicApiList)
}
