package dev.isaacwell.kasl.gradle

import groovy.json.JsonSlurper
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.io.File
import java.util.zip.ZipFile

// SBOM으로 하는 라이선스 검사, 고지 파일, 릴리스 정보.

/** SBOM(CycloneDX JSON)의 구성 요소 하나. */
internal data class SbomComponent(
    val group: String?,
    val name: String,
    val version: String?,
    val licenses: List<LicensePolicy.Judgement>,
    val website: String?,
) {
    /** 사람이 읽는 이름(`group:name`). */
    val key: String get() = if (group.isNullOrEmpty()) name else "$group:$name"

    /** 구성 요소의 라이선스 판정: 고를 수 있는 것 가운데 하나라도 허용이면 허용. */
    val judgement: LicensePolicy.Judgement
        get() =
            if (licenses.isEmpty()) {
                LicensePolicy.Judgement(LicensePolicy.Verdict.UNKNOWN, "(라이선스 정보 없음)")
            } else {
                LicensePolicy.pick(licenses, licenses.joinToString(" / ") { it.label })
            }
}

/** CycloneDX JSON의 구성 요소(중첩 포함)를 읽는다. 라이선스는 SPDX 식별자·식이 있으면 그것, 없으면 이름과 주소로 판정한다. */
internal fun readSbom(file: File): List<SbomComponent> {
    val json = JsonSlurper().parse(file) as? Map<*, *> ?: throw GradleException("SBOM을 읽지 못했습니다: $file")
    val found = mutableListOf<SbomComponent>()

    fun walk(components: Any?) {
        (components as? List<*>)?.forEach { item ->
            val component = item as? Map<*, *> ?: return@forEach
            val judged =
                (component["licenses"] as? List<*>).orEmpty().mapNotNull { choice ->
                    val entry = choice as? Map<*, *> ?: return@mapNotNull null
                    val expression = entry["expression"] as? String
                    val license = entry["license"] as? Map<*, *>
                    when {
                        expression != null -> LicensePolicy.expression(expression)
                        license?.get("id") is String -> LicensePolicy.id(license["id"] as String)
                        license != null -> LicensePolicy.named(license["name"] as? String, license["url"] as? String)
                        else -> null
                    }
                }
            val website =
                (component["externalReferences"] as? List<*>)
                    .orEmpty()
                    .mapNotNull { it as? Map<*, *> }
                    .firstOrNull { it["type"] == "website" || it["type"] == "vcs" }
                    ?.get("url") as? String
            found +=
                SbomComponent(
                    group = component["group"] as? String,
                    name = component["name"] as? String ?: "(이름 없음)",
                    version = component["version"] as? String,
                    licenses = judged,
                    website = website,
                )
            walk(component["components"])
        }
    }
    walk(json["components"])
    return found.distinctBy { "${it.key}:${it.version}" }.sortedWith(compareBy({ it.key }, { it.version }))
}

/**
 * SBOM에서 이 빌드의 저장소 주소(CycloneDX 플러그인이 `git remote get-url origin`으로 적는 `vcs` 참조)를 지운다.
 * 사이트의 비공개 저장소 주소(와 ssh 사용자 이름)가 실행 jar와 릴리스 기록에 실리지 않게 한다. 외부 구성 요소의 참조는 그대로 둔다.
 */
internal fun stripBuildVcsReferences(file: File) {
    @Suppress("UNCHECKED_CAST")
    val json = JsonSlurper().parse(file) as? MutableMap<String, Any?> ?: return

    fun strip(component: Any?) {
        @Suppress("UNCHECKED_CAST")
        val map = component as? MutableMap<String, Any?> ?: return
        val references = map["externalReferences"] as? List<*> ?: return
        val kept = references.filterNot { (it as? Map<*, *>)?.get("type") == "vcs" }
        if (kept.isEmpty()) {
            map.remove("externalReferences")
        } else {
            map["externalReferences"] = kept
        }
    }
    strip((json["metadata"] as? Map<*, *>)?.get("component"))
    (json["components"] as? List<*>).orEmpty().forEach { component ->
        if (((component as? Map<*, *>)?.get("purl") as? String)?.contains("project_path=") == true) {
            strip(component)
        }
    }
    file.writeText(groovy.json.JsonOutput.prettyPrint(groovy.json.JsonOutput.toJson(json)) + "\n")
}

/**
 * 라이선스 검사의 예외(`kasl { licenses { allow("group:name", "사유") } }`). 사람이 판단한 구성 요소만 적는다.
 * 예외로 넘긴 구성 요소는 검사 결과(`build/kasl/licenses/<작업>.txt`)에 사유와 함께 남는다.
 */
abstract class KaslLicensesSpec {
    /** 구성 요소(`group:name`, npm은 프론트의 `kasl({ licenses })`) → 사유. */
    abstract val allowed: MapProperty<String, String>

    /** 허용 목록에 없는 라이선스의 구성 요소를 판단해 받아들인다. 사유를 꼭 적는다. */
    fun allow(
        component: String,
        reason: String,
    ) {
        if (reason.isBlank()) {
            throw GradleException("kasl { licenses { allow(\"$component\", …) } }에 사유를 적습니다")
        }
        allowed.put(component, reason)
    }
}

/**
 * 허용 라이선스 목록 검사. SBOM의 구성 요소마다 라이선스를 판정해 거부(GPL·AGPL 등)나 모름이 있으면 빌드를 멈춘다.
 * KASL 자신(`dev.isaacwell.kasl`, Apache-2.0)과 이 빌드의 프로젝트는 보지 않는다.
 */
@CacheableTask
abstract class CheckKaslLicenses : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val sbom: RegularFileProperty

    /** 사이트가 판단해 받아들인 구성 요소와 사유. */
    @get:Input
    abstract val allowed: MapProperty<String, String>

    /** 보지 않는 그룹(KASL과 이 빌드의 프로젝트). */
    @get:Input
    abstract val ownGroups: SetProperty<String>

    /** 판정 결과(구성 요소, 버전, 라이선스, 판정). */
    @get:OutputFile
    abstract val report: RegularFileProperty

    @TaskAction
    fun check() {
        val components = readSbom(sbom.get().asFile)
        val exceptions = allowed.get()
        val own = ownGroups.get()
        val lines = mutableListOf<String>()
        val problems = mutableListOf<String>()
        for (component in components) {
            if (component.group != null && own.any { component.group == it || component.group.startsWith("$it.") }) {
                continue
            }
            val judgement = component.judgement
            val reason = exceptions[component.key]
            val result =
                when {
                    reason != null -> "예외($reason)"
                    judgement.verdict == LicensePolicy.Verdict.ALLOWED -> "허용"
                    judgement.verdict == LicensePolicy.Verdict.DENIED -> "거부"
                    else -> "모름"
                }
            lines += "${component.key}\t${component.version ?: ""}\t${judgement.label}\t$result"
            if (reason == null && judgement.verdict != LicensePolicy.Verdict.ALLOWED) {
                problems += "  ${component.key}:${component.version ?: "?"} — ${judgement.label} ($result)"
            }
        }
        val reportFile = report.get().asFile
        reportFile.parentFile.mkdirs()
        reportFile.writeText(lines.joinToString("\n", postfix = "\n"))
        val unused = exceptions.keys - components.map { it.key }.toSet()
        if (unused.isNotEmpty()) {
            logger.warn("kasl { licenses { allow(…) } }에 적었지만 의존성에 없는 구성 요소: ${unused.sorted()}")
        }
        if (problems.isNotEmpty()) {
            throw GradleException(
                "허용 라이선스 목록에 없는 의존성이 있습니다 (결과 ${reportFile.name}):\n" +
                    problems.joinToString("\n") +
                    "\nGPL·AGPL·LGPL·SSPL 등은 쓰지 않습니다(사이트 코드 공개나 서비스 제한 의무가 생길 수 있습니다). " +
                    "다른 라이브러리로 바꾸거나, 라이선스를 확인해 받아들일 수 있으면 " +
                    "kasl { licenses { allow(\"group:name\", \"사유\") } }에 사유와 함께 적습니다.",
            )
        }
        logger.info("라이선스 검사: 구성 요소 ${lines.size}개를 봤습니다 (${reportFile.name})")
    }
}

/**
 * 라이선스 원문을 찾을 수 없는 의존성의 좌표: jar에 `LICENSE*`가 없고 플러그인에 둔 그 버전의 원문도 없다. NOTICE만 있는 것은 원문이 아니다.
 *
 * @param artifacts 의존성 jar → 좌표(`group:name:version`)
 */
internal fun missingLicenseTexts(artifacts: Map<File, String>): List<String> {
    val known = licenseTextEntries().filter { it.kind == "LICENSE" }.map { "${it.component}:${it.version}" }.toSet()
    return artifacts
        .filter { (file, coordinate) -> coordinate !in known && !hasLicenseText(file) }
        .values
        .distinct()
        .sorted()
}

private fun hasLicenseText(jar: File): Boolean =
    ZipFile(jar).use { zip ->
        zip.entries().asSequence().any {
            !it.isDirectory &&
                GenerateThirdPartyNotices.isLicenseFile(it.name) &&
                !it.name.substringAfterLast('/').startsWith("NOTICE", ignoreCase = true)
        }
    }

/**
 * 사이트의 실행 jar에 따라가는 의존성마다 고지에 실을 라이선스 원문이 있는지 본다. KASL의 라이브러리 모듈마다 돌므로 데모가 쓰지 않는
 * 선택 모듈의 의존성도 빠지지 않는다.
 */
@CacheableTask
abstract class CheckKaslLicenseTexts : DefaultTask() {
    /** 실행 의존성의 jar(같은 빌드의 프로젝트는 뺀다). */
    @get:Classpath
    abstract val classpath: ConfigurableFileCollection

    /** jar의 파일 이름 → 좌표(`group:name:version`). */
    @get:Input
    abstract val artifactNames: MapProperty<String, String>

    /** 본 의존성의 목록. */
    @get:OutputFile
    abstract val report: RegularFileProperty

    @TaskAction
    fun check() {
        val names = artifactNames.get()
        val artifacts = classpath.files.associateWith { names[it.name] ?: it.name }
        val missing = missingLicenseTexts(artifacts)
        val reportFile = report.get().asFile
        reportFile.parentFile.mkdirs()
        reportFile.writeText(artifacts.values.sorted().joinToString("") { "$it\n" })
        if (missing.isNotEmpty()) {
            throw GradleException(
                "라이선스 원문이 jar에도 플러그인에도 없는 의존성이 있습니다:\n" +
                    missing.joinToString("\n") { "  $it" } +
                    "\n그 버전의 태그에서 원문을 받아 backend/gradle-plugin/src/main/resources/kasl/license-texts/에 두고 " +
                    "index.tsv에 버전·주소·sha256을 적습니다.",
            )
        }
    }
}

/**
 * 고지 파일(`META-INF/THIRD-PARTY-NOTICES.txt`)과 관리자 화면이 그리는 같은 내용의 JSON(`META-INF/kasl/third-party-notices.json`)을
 * 만든다: SBOM의 구성 요소 목록(이름, 버전, 라이선스, 주소), 모듈 jar의 `META-INF/kasl/third-party/` 아래 `.txt`(SBOM에
 * 나오지 않는 데이터의 출처), 구성 요소 jar의 `LICENSE*`·`NOTICE*` 원문(같은 글은 한 번만 싣고 쓰는 구성 요소를 모은다).
 * jar에 원문이 없는 구성 요소는 플러그인에 둔 원문([supplementaryLicenses])을 싣는다.
 * KASL 모듈도 다른 구성 요소와 같이 싣는다(화면 고지가 `@isaacwell/kasl`을 싣는 것과 맞춘다).
 */
@CacheableTask
abstract class GenerateThirdPartyNotices : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val sbom: RegularFileProperty

    /** 실행 의존성(jar와 폴더). */
    @get:Classpath
    abstract val classpath: ConfigurableFileCollection

    /**
     * 실행 의존성 파일 이름 → 구성 요소 좌표(`group:name:version`). 원문을 어느 구성 요소가 쓰는지 적는다.
     * 같은 빌드의 프로젝트도 `project ':…'`가 아니라 좌표로 준다.
     */
    @get:Input
    abstract val artifactNames: MapProperty<String, String>

    /** SBOM에 라이선스가 없을 때 쓸 그룹의 라이선스(KASL 자신, Apache-2.0). 같은 빌드의 모듈은 SBOM에 라이선스가 없다. */
    @get:Input
    abstract val groupLicenses: MapProperty<String, String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val components = readSbom(sbom.get().asFile)
        val names = artifactNames.get()
        val dataFiles = mutableListOf<DataNoticeFile>()
        val licenseFiles = mutableListOf<LicenseFile>()
        for (entry in classpath.files.sortedBy { it.name }) {
            val owner = names[entry.name] ?: entry.name
            readEntries(entry) { path, text ->
                when {
                    path.startsWith(THIRD_PARTY_DIR) && path.endsWith(".txt") -> dataFiles += DataNoticeFile(owner, text)
                    isLicenseFile(path) -> licenseFiles += LicenseFile(owner, path.substringAfterLast('/'), text)
                }
            }
        }
        licenseFiles += supplementaryLicenses(components, licenseFiles.map { it.owner }.toSet())
        val notices = buildNotices(components, dataFiles, licenseFiles, groupLicenses.get())
        val out = outputDir.get().file(NOTICES_PATH).asFile
        out.parentFile.mkdirs()
        out.writeText(renderNotices(notices))
        val json = outputDir.get().file(NOTICES_JSON_PATH).asFile
        json.parentFile.mkdirs()
        json.writeText(renderNoticesJson(notices))
    }

    private fun readEntries(
        entry: File,
        consume: (String, String) -> Unit,
    ) {
        when {
            entry.isDirectory ->
                entry
                    .walkTopDown()
                    .filter { it.isFile }
                    .forEach { file -> consume(file.relativeTo(entry).invariantSeparatorsPath, file.readText()) }

            entry.isFile && entry.name.endsWith(".jar") ->
                ZipFile(entry).use { zip ->
                    zip
                        .entries()
                        .asSequence()
                        .filter { !it.isDirectory && (it.name.startsWith(THIRD_PARTY_DIR) || isLicenseFile(it.name)) }
                        .sortedBy { it.name }
                        .forEach { zipEntry ->
                            consume(zipEntry.name, zip.getInputStream(zipEntry).use { it.readBytes().toString(Charsets.UTF_8) })
                        }
                }
        }
    }

    companion object {
        /** 실행 jar 안(클래스 경로)의 자리. 관리자 화면의 고지 링크(`/api/admin/system/notices`)가 읽는다. */
        const val NOTICES_PATH = "META-INF/THIRD-PARTY-NOTICES.txt"

        /** 같은 내용의 JSON. 관리자 화면(`/api/admin/system/notices/data`)이 읽는다. */
        const val NOTICES_JSON_PATH = "META-INF/kasl/third-party-notices.json"

        /** 모듈이 SBOM에 나오지 않는 데이터의 출처를 두는 곳. */
        const val THIRD_PARTY_DIR = "META-INF/kasl/third-party/"

        /**
         * jar 안의 라이선스·NOTICE 파일인지. 자리는 jar 루트, `META-INF/`와 그 바로 아래 폴더(jsoup), `licenses/`·`META-INF/licenses/`
         * 아래 전부(aspectjweaver, 다른 라이브러리를 담은 postgresql)다.
         */
        internal fun isLicenseFile(path: String): Boolean {
            val name = path.substringAfterLast('/').uppercase()
            if (name.endsWith(".CLASS") || LICENSE_PREFIXES.none { name.startsWith(it) }) {
                return false
            }
            val folder = path.substringBeforeLast('/', "")
            return folder.isEmpty() ||
                (folder.startsWith("META-INF") && folder.count { it == '/' } <= 1) ||
                "$folder/".startsWith("licenses/") ||
                "$folder/".startsWith("META-INF/licenses/")
        }

        private val LICENSE_PREFIXES = listOf("LICENSE", "LICENCE", "NOTICE")
    }
}

/**
 * 실행 jar의 릴리스 정보(`META-INF/kasl/release.properties`). 관리자 화면의 버전 정보가 읽는다.
 * 릴리스 빌드(`./kasl release build`)가 `-Pkasl.release.tag`·`-Pkasl.release.commit`을 준다. 주지 않으면 그 줄이 없다(개발 빌드).
 */
@CacheableTask
abstract class GenerateKaslReleaseInfo : DefaultTask() {
    @get:Input
    abstract val values: MapProperty<String, String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val file = outputDir.get().file(RELEASE_INFO_PATH).asFile
        file.parentFile.mkdirs()
        file.writeText(
            "# KASL 빌드가 쓴 릴리스 정보. 고치지 않는다.\n" +
                values.get().toSortedMap().entries.joinToString("") { "${it.key}=${it.value}\n" },
        )
    }

    companion object {
        const val RELEASE_INFO_PATH = "META-INF/kasl/release.properties"
    }
}
