package dev.isaacwell.kasl.gradle

import groovy.json.JsonSlurper
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import org.gradle.util.GradleVersion
import org.gradle.work.DisableCachingByDefault

/** `package.json`의 KASL 패키지(`@isaacwell` 범위) 버전 값에서 버전을 읽는다. 정확한 버전이나 `file:…/isaacwell-kasl-<버전>.tgz`만 받는다. */
internal fun npmPackageVersion(spec: String): String? {
    if (Regex("""[0-9]+\.[0-9]+\.[0-9]+(?:-[0-9A-Za-z.-]+)?""").matches(spec)) {
        return spec
    }
    return Regex("""^file:.*-([0-9]+\.[0-9]+\.[0-9]+(?:-[0-9A-Za-z.-]+)?)\.tgz$""").find(spec)?.groupValues?.get(1)
}

/**
 * 프론트 `package.json`의 KASL npm 패키지(`@isaacwell` 범위) 버전이 `kaslVersion`과 같은지 본다.
 * `package.json`이 없으면 건너뛴다.
 */
@DisableCachingByDefault(because = "파일 하나를 읽어 비교하기만 합니다")
abstract class CheckKaslNpmVersions : DefaultTask() {
    /** 없을 수 있어 직접 읽는다. */
    @get:Internal
    abstract val packageJson: RegularFileProperty

    @get:Input
    abstract val kaslVersion: Property<String>

    @TaskAction
    fun check() {
        val file = packageJson.get().asFile
        if (!file.isFile) {
            logger.lifecycle("SKIPPED: 프론트의 package.json이 없어 KASL npm 버전을 보지 않았습니다 ($file)")
            return
        }
        val json = JsonSlurper().parse(file) as? Map<*, *> ?: throw GradleException("package.json을 읽지 못했습니다: $file")
        val expected = kaslVersion.get()
        val wrong = mutableListOf<String>()
        var seen = 0
        for (section in listOf("dependencies", "devDependencies")) {
            val dependencies = json[section] as? Map<*, *> ?: continue
            for ((name, value) in dependencies) {
                if (name !is String || !name.startsWith("@isaacwell/")) {
                    continue
                }
                seen++
                val spec = value.toString()
                if (npmPackageVersion(spec) != expected) {
                    wrong += "  $section.$name: $spec"
                }
            }
        }
        if (wrong.isNotEmpty()) {
            throw GradleException(
                "frontend/package.json의 KASL 패키지 버전이 kaslVersion($expected)과 다릅니다:\n" + wrong.joinToString("\n") +
                    "\ngradle.properties의 kaslVersion과 package.json의 @isaacwell/* 버전을 함께 바꾸세요(정확한 버전, 범위 표기 없이). " +
                    "버전을 고친 뒤 ./kasl update dependency-locks frontend로 package-lock.json도 맞추세요.",
            )
        }
        logger.info("KASL npm 패키지 {}개가 kaslVersion({})과 같습니다", seen, expected)
    }
}

/** `site.ts`에서 `modules: [ … ]` 안의 호출 이름(`board()` → `board`)을 읽는다. 주석은 뺀다. `modules`가 없으면 빈 집합. */
internal fun frontendModules(siteTs: String): Set<String> {
    val code =
        siteTs
            .replace(Regex("""/\*[\s\S]*?\*/"""), "")
            .replace(Regex("""//[^\n]*"""), "")
    val list = Regex("""\bmodules\s*:\s*\[([^\]]*)]""").find(code)?.groupValues?.get(1) ?: return emptySet()
    return Regex("""([A-Za-z_$][\w$]*)\s*\(""")
        .findAll(list)
        .map { it.groupValues[1].removeSuffix("Module") }
        .toSet()
}

/**
 * 백엔드의 KASL 선택 모듈 의존성(`kasl-board` 등)과 프론트 `src/site.ts`의 `defineSite({ modules: [...] })`가 같은지 본다.
 * `site.ts`가 없으면 건너뛴다.
 */
@DisableCachingByDefault(because = "파일 하나와 의존성 목록을 비교하기만 합니다")
abstract class CheckKaslModules : DefaultTask() {
    /** 없을 수 있어 직접 읽는다. */
    @get:Internal
    abstract val siteTs: RegularFileProperty

    /** 백엔드 실행 의존성에 든 KASL 모듈 이름(`kasl-board` 등). */
    @get:Input
    abstract val backendModules: SetProperty<String>

    @TaskAction
    fun check() {
        val file = siteTs.get().asFile
        if (!file.isFile) {
            logger.lifecycle("SKIPPED: 프론트의 src/site.ts가 없어 백엔드·프론트 모듈 목록을 비교하지 않았습니다 ($file)")
            return
        }
        val declared = backendModules.get().filter { it in MODULES }.map { MODULES.getValue(it) }.toSet()
        val backend = withImpliedModules(declared)
        val frontend = frontendModules(file.readText()).filter { it in MODULES.values }.toSet()
        val backendOnly = (backend - frontend).sorted()
        val frontendOnly = (frontend - backend).sorted()
        if (backendOnly.isEmpty() && frontendOnly.isEmpty()) {
            logger.info("KASL 모듈이 백엔드와 프론트에서 같습니다: {}", backend.sorted())
            return
        }
        val lines = mutableListOf<String>()
        backendOnly.forEach {
            lines +=
                if (it in declared) {
                    "  $it: backend/build.gradle.kts에 kasl-$it 의존성이 있는데 site.ts의 modules에 $it()가 없습니다"
                } else {
                    "  $it: kasl-member나 kasl-comment가 kasl-$it 모듈을 데려오는데 site.ts의 modules에 $it()가 없습니다"
                }
        }
        frontendOnly.forEach { lines += "  $it: site.ts의 modules에 $it()가 있는데 backend/build.gradle.kts에 kasl-$it 의존성이 없습니다" }
        throw GradleException(
            "KASL 모듈이 백엔드와 프론트에서 다릅니다:\n" + lines.joinToString("\n") +
                "\n모듈은 두 곳에 함께 넣고 함께 뺍니다: implementation(\"dev.isaacwell.kasl:kasl-<모듈>\")과 " +
                "defineSite({ modules: [<모듈>()] }).",
        )
    }

    companion object {
        /** 프론트가 있는 선택 모듈: 백엔드 모듈 이름 → site.ts의 이름. AI 공급자 모듈(kasl-ai-*)과 모의 결제(kasl-commerce-mock)는 백엔드에만 있다. */
        val MODULES =
            mapOf(
                "kasl-board" to "board",
                "kasl-moderation" to "moderation",
                "kasl-member" to "member",
                "kasl-comment" to "comment",
                "kasl-ai" to "ai",
                "kasl-commerce" to "commerce",
            )
    }
}

/**
 * 다른 모듈이 함께 데려오는 선택 모듈을 더한다: 회원(`member`)과 댓글(`comment`)은 신고 모듈(`moderation`)에 기대므로
 * 빌드 파일에 `kasl-moderation`을 따로 적지 않아도 켜진 것으로 본다. 프론트의 `site.ts`에는 `moderation()`을 함께 넣는다(신고 처리 관리자 화면).
 */
internal fun withImpliedModules(modules: Set<String>): Set<String> =
    if ("member" in modules || "comment" in modules) modules + "moderation" else modules

/**
 * KASL 모듈 이름을 사이트가 켠 선택 모듈의 이름으로 바꾼다: `kasl-board` → `board`, `kasl-moderation` → `moderation`, `kasl-member` → `member`, `kasl-comment` → `comment`, `kasl-commerce` → `commerce`, `kasl-ai`와 AI 공급자 모듈
 * `kasl-ai-<공급자>` → `ai`(공급자 모듈이 `kasl-ai`를 함께 데려온다). 선택 모듈이 아니면(코어, BOM, 테스트 지원, 모의 결제 등) null.
 */
internal fun kaslOptionalModule(name: String): String? =
    CheckKaslModules.MODULES[name] ?: if (name.startsWith("kasl-ai-")) "ai" else null

/**
 * 사이트 백엔드가 기대는 KASL 선택 모듈의 목록을 파일로 남긴다. `installKaslDev`가 `build/kasl-dev/share/kasl-modules.txt`로
 * 설치하고, 권장 인프라의 `./kasl ops check site-conf`가 `deploy/site.conf`의 `MODULES`와 비교한다.
 *
 * 목록은 빌드 파일에 **적은** 의존성(`productionRuntimeClasspath`가 물려받는 `implementation`·`runtimeOnly` 등)에서 얻는다: 빌드 파일을 정규식으로
 * 읽으면 주석·변수·다른 설정에 깨지고, 의존성을 풀면(resolve) 잠금 파일을 갱신하기 전에는 실패해 `./kasl`의 모든 명령이 멈춘다.
 */
@DisableCachingByDefault(because = "작은 글 파일 하나를 씁니다")
abstract class WriteKaslModules : DefaultTask() {
    /** 빌드 파일에 적은 KASL 모듈의 이름(`kasl-board` 등). */
    @get:Input
    abstract val declaredModules: SetProperty<String>

    @get:OutputFile
    abstract val output: RegularFileProperty

    @TaskAction
    fun write() {
        val modules = withImpliedModules(declaredModules.get().mapNotNull { kaslOptionalModule(it) }.toSet()).toSortedSet()
        output.get().asFile.writeText(
            "# 사이트 백엔드가 기대는 KASL 선택 모듈(backend/build.gradle.kts의 의존성). installKaslDev가 쓴다. 고치지 않는다.\n" +
                "# ./kasl ops check site-conf가 deploy/site.conf의 MODULES와 비교한다\n" +
                modules.joinToString(" ") + "\n",
        )
    }
}

/**
 * 이 빌드를 돌리는 Gradle이 KASL이 요구하는 최소 버전 이상인지 본다. 사이트의 Gradle wrapper는 KASL이 관리하는 파일이라
 * `./kasl upgrade`가 KASL 버전에 맞춰 올린다.
 */
@DisableCachingByDefault(because = "버전 둘을 비교하기만 합니다")
abstract class CheckKaslGradleVersion : DefaultTask() {
    @get:Input
    abstract val minimum: Property<String>

    @TaskAction
    fun check() {
        val current = GradleVersion.current()
        val required = GradleVersion.version(minimum.get())
        if (current.baseVersion < required) {
            throw GradleException(
                "KASL ${KaslVersions.KASL}에는 Gradle ${required.version} 이상이 필요합니다(지금 ${current.version}). " +
                    "./kasl upgrade로 Gradle wrapper를 KASL 버전에 맞추세요.",
            )
        }
    }
}
