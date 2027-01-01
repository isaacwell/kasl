// 루트 프로젝트. 모듈은 backend/ 아래에 있고 공통 규칙은 backend/gradle-plugin이 준다.
import dev.isaacwell.kasl.devtools.core.InstalledModules
import groovy.json.JsonSlurper

plugins {
    base
    // 적용하지 않고 코드만 쓴다: node_modules가 잠금 파일과 맞는지 보는 규칙(InstalledModules)
    id("dev.isaacwell.kasl.base") apply false
}

allprojects {
    group = providers.gradleProperty("group").get()
    version = providers.gradleProperty("version").get()
}

// Gradle 플러그인은 포함 빌드라 루트의 작업에 저절로 딸려 오지 않는다. 플러그인의 테스트(TestKit)를 전체 검사에 넣는다.
tasks.named("check") {
    dependsOn(gradle.includedBuild("gradle-plugin").task(":check"))
}

// ── 커밋하는 API 타입을 백엔드의 명세로 다시 만든다 ─────────────────────────────
// 명세는 모듈과 데모 사이트의 테스트(…OpenApiExportTest)가 쓰고, 타입은 프론트의 생성기(openapi-typescript)가 만든다.
// build(check)가 테스트 뒤에 다시 만들고, 다시 쓴 파일은 생성기가 한 줄씩 알린다(내용이 같으면 쓰지 않는다).
// ./kasl-repo build도 끝에 바뀐 생성 파일을 모아 알리고, 커밋에서 빠지면 ./kasl-repo check all(--check-generated)이 실패한다.
// 명세를 쓰는 테스트를 건너뛴 실행(-x test 등)에서는 만들지 않는다: 남아 있는 명세는 지난 실행의 것이라 커밋된 파일을 되돌리게 된다.
val frontendDir = layout.projectDirectory.dir("frontend")
val windows = System.getProperty("os.name").startsWith("Windows")

// Exec에 이름만 주면 데몬 JVM이 처음 뜰 때의 PATH에서 찾는다. 다른 셸(PATH에 node가 없던)이 띄운 데몬을 다시 쓰면 못 찾으므로,
// 이번 빌드를 부른 셸의 PATH에서 직접 찾는다. Windows에서는 PATHEXT의 확장자를 붙인다(npm → npm.cmd)
fun onPath(name: String): String {
    val extensions = if (windows) (System.getenv("PATHEXT") ?: ".COM;.EXE;.BAT;.CMD").split(';').map { it.lowercase() } else listOf("")
    return (System.getenv("PATH") ?: "")
        .split(File.pathSeparatorChar)
        .filter { it.isNotBlank() }
        .flatMap { dir -> extensions.map { File(dir, name + it) } }
        .firstOrNull { it.isFile && it.canExecute() }
        ?.absolutePath
        ?: throw GradleException("${name}을(를) PATH에서 찾지 못했습니다. API 타입 생성(generateCoreApiTypes·generateDemoApiTypes)에 Node가 필요합니다 (docs/dev-setup/).")
}
// Node의 컴파일 캐시와 Playwright의 변환 캐시를 /tmp(RAM일 수 있다)가 아니라 build/ 아래에 둔다. 모듈의 작업은 공통 플러그인
// (NodeCaches)이 주고, 루트의 작업(API 타입 생성)은 여기서 준다. 이미 정한 값(실행 스크립트, 사용자)은 그대로 둔다
val nodeCacheEnvironment =
    mapOf("NODE_COMPILE_CACHE" to "build/node-compile-cache", "PLAYWRIGHT_TRANSFORM_CACHE_DIR" to "build/playwright-transform-cache")
        .filterKeys { System.getenv(it).isNullOrEmpty() }
        .mapValues { (_, relative) -> layout.projectDirectory.file(relative).asFile.absolutePath }
tasks.withType<Exec>().configureEach {
    environment(nodeCacheEnvironment)
}
// 명세를 쓰는 테스트(testPaths)가 모두 이번 실행의 작업 그래프에 있을 때만 돈다. 없으면 건너뛰고 그렇다고 알린다
fun onlyWhenTestsRun(
    task: Task,
    testPaths: List<String>,
    what: String,
) {
    val graph = gradle.taskGraph
    task.onlyIf("기대는 테스트가 이번 실행에서 돌 때") {
        val ran = testPaths.all { graph.hasTask(it) }
        if (!ran) {
            task.logger.lifecycle("테스트를 건너뛰어 $what 다시 만들지 않았습니다")
        }
        ran
    }
}
val apiTypesInstall =
    tasks.register<Exec>("apiTypesInstall") {
        description = "API 타입 생성에 쓸 프론트 의존성을 잠금 파일대로 설치합니다 (frontend/node_modules가 없거나 잠금 파일과 다를 때만)"
        group = "verification"
        workingDir = frontendDir.asFile
        // 설치 스크립트는 frontend/.npmrc(ignore-scripts=true)가 막는다
        commandLine("npm", "ci", "--no-audit", "--no-fund")
        doFirst { executable = onPath("npm") }
        // 개발용 명령의 자동 설치(FrontendModules), 사이트의 frontendInstall과 같은 규칙과 표시 파일이다
        val frontend = frontendDir.asFile.toPath()
        onlyIf("frontend/node_modules가 없거나 잠금 파일과 다를 때") {
            InstalledModules.state(frontend) { JsonSlurper().parseText(it) } != InstalledModules.State.CURRENT
        }
        doFirst { InstalledModules.beforeInstall(frontend) }
        doLast { InstalledModules.afterInstall(frontend) }
    }
val coreTests = listOf("kasl-core", "kasl-board", "kasl-moderation", "kasl-member", "kasl-comment", "kasl-commerce", "kasl-ai").map { ":$it:test" }
val generateCoreApiTypes =
    tasks.register<Exec>("generateCoreApiTypes") {
        description = "코어 프론트의 API 타입(src/*/generated/schema.ts)을 코어·선택 모듈의 명세로 다시 만듭니다 (scripts/gen-api.js)"
        group = "build"
        workingDir = frontendDir.dir("packages/kasl").asFile
        commandLine("node", "scripts/gen-api.js")
        doFirst { executable = onPath("node") }
        dependsOn(apiTypesInstall)
        dependsOn(coreTests)
        onlyWhenTestsRun(this, coreTests, "코어의 API 타입(frontend/packages/kasl/src/*/generated/schema.ts)을")
    }
val generateDemoApiTypes =
    tasks.register<Exec>("generateDemoApiTypes") {
        description = "데모 사이트 프론트의 API 타입(src/generated/site-api.ts)을 데모 백엔드의 명세로 다시 만듭니다 (kasl-gen-api)"
        group = "build"
        // 데모의 `kasl-gen-api`와 같은 파일을 부른다. 사이트 프론트 폴더에서 돌아야 하고, 의존성은 frontend/node_modules에서 찾는다
        workingDir = layout.projectDirectory.dir("examples/demo-site/frontend").asFile
        commandLine("node", frontendDir.file("packages/kasl-config/cli/gen-api.js").asFile.absolutePath)
        doFirst { executable = onPath("node") }
        dependsOn(apiTypesInstall, ":demo-site:test")
        onlyWhenTestsRun(this, listOf(":demo-site:test"), "데모의 API 타입(examples/demo-site/frontend/src/generated/site-api.ts)을")
    }
// 사이트용 API 목록(scripts/public-api/의 java.txt·settings.txt)도 커밋하는 생성 파일이다. 모듈의 컴파일 결과로 만든다
tasks.named("check") {
    dependsOn(generateCoreApiTypes, generateDemoApiTypes, ":kasl-repo-tools:generatePublicApiList")
}
