package dev.isaacwell.kasl.gradle

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/**
 * 모든 사이트에 똑같이 필요한 계약 테스트 하나. `generateKaslSiteTests`가 사이트의 맨 위 패키지(main 클래스의 패키지)에 만든다.
 *
 * @property id `kasl { siteTests { exclude(id) } }`에 쓰는 이름
 * @property contract 상속하는 kasl-test의 클래스(단순 이름, 패키지 `dev.isaacwell.kasl.test`)
 * @property className 만들 테스트 클래스의 이름
 * @property integration `@KaslIntegrationTest`로 앱을 띄우는가
 */
data class SiteContract(
    val id: String,
    val contract: String,
    val className: String,
    val integration: Boolean,
    val summary: String,
) {
    companion object {
        const val PACKAGE = "dev.isaacwell.kasl.test"

        val ALL =
            listOf(
                SiteContract("startup", "SiteStartupTest", "KaslStartupTest", true, "사이트 앱이 실제 PostgreSQL 위에서 뜨는지 확인한다"),
                SiteContract(
                    "architecture",
                    "SiteArchitectureTest",
                    "KaslArchitectureRulesTest",
                    false,
                    "경계 규칙 검사: 코어의 internal·autoconfigure 패키지와 @ModuleApi 타입, 기능 패키지끼리의 참조, 휴지통 엔티티의 조회 제한, 계약 테스트 상속, Spring Cache·직접 만든 DataSource 금지",
                ),
                SiteContract(
                    "openapi",
                    "SiteOpenApiExportTest",
                    "KaslOpenApiExportTest",
                    true,
                    "API 명세를 build/openapi/site.json으로 내보낸다(./kasl build의 테스트, 프론트 API 타입의 입력)",
                ),
                SiteContract(
                    "permissions",
                    "AdminPermissionTableTest",
                    "KaslPermissionTableTest",
                    true,
                    "권한 표 자동 검사: 모든 관리자 API가 로그인 없이 401, 권한 없는 계정으로 403인지 본다",
                ),
                SiteContract(
                    "personal-data",
                    "PersonalDataAccessRecordTest",
                    "KaslPersonalDataRecordTest",
                    true,
                    "개인정보 열람 기록의 누락 검사: 개인정보 조회 API가 감사 로그에 열람 기록을 남기는지 본다",
                ),
            )

        val IDS = ALL.map { it.id }
    }

    /** 이 계약을 상속하는 사이트 테스트 소스인가(`extends SiteStartupTest`, `extends dev.isaacwell.kasl.test.SiteStartupTest`). */
    fun isExtendedBy(source: String): Boolean = Regex("""\bextends\s+(?:${Regex.escape(PACKAGE)}\.)?${Regex.escape(contract)}\b""").containsMatchIn(source)

    fun render(
        packageName: String,
        mainClass: String,
    ): String {
        val simpleMain = mainClass.substringAfterLast('.')
        val mainImport = if (mainClass.substringBeforeLast('.', "") == packageName) "" else "import $mainClass;\n"
        val imports =
            (if (integration) "import $PACKAGE.KaslIntegrationTest;\n" else "") +
                "import $PACKAGE.$contract;\n" + mainImport
        val annotation = if (integration) "@KaslIntegrationTest(classes = $simpleMain.class)\n" else ""
        return "package $packageName;\n\n" +
            imports +
            "\n/**\n * $summary.\n *\n * <p>\n * KASL 사이트 플러그인이 만든 파일이다(generateKaslSiteTests). 고치지 않는다. 빼려면 {@code kasl { siteTests { exclude(\"$id\") } }}, " +
            "바꾸려면 사이트에 {@code $contract}를 상속한 테스트를 두면 이 파일을 만들지 않는다.\n */\n" +
            annotation +
            "class $className extends $contract {\n}\n"
    }
}

/**
 * 사이트의 계약 테스트를 `build/generated/sources/kaslSiteTests`에 만든다. 테스트 소스 세트에 들어가 `test`가 함께 돌린다.
 *
 * - 패키지는 사이트의 main 클래스(`resolveMainClassName`)의 패키지다.
 * - `kasl { siteTests { exclude(...) } }`로 뺀 것과, 사이트의 테스트 소스에 같은 계약을 상속한 클래스가 있는 것은 만들지 않는다.
 * - 만든 클래스의 이름을 [summary]에 한 줄씩 적는다(`test`가 시작할 때 알린다).
 */
@CacheableTask
abstract class GenerateKaslSiteTests : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val mainClassFile: RegularFileProperty

    @get:Input
    abstract val excludes: SetProperty<String>

    /** 사이트가 직접 쓴 테스트 소스(만든 폴더는 빼고). */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val siteTestSources: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @get:OutputFile
    abstract val summary: RegularFileProperty

    @TaskAction
    fun generate() {
        val unknown = excludes.get() - SiteContract.IDS.toSet()
        if (unknown.isNotEmpty()) {
            throw GradleException(
                "kasl { siteTests { exclude(...) } }에 모르는 이름이 있습니다: ${unknown.sorted()}. 쓸 수 있는 이름: ${SiteContract.IDS}",
            )
        }
        val mainClass = mainClassFile.get().asFile.readText().trim()
        if (mainClass.isEmpty() || !mainClass.contains('.')) {
            throw GradleException(
                "계약 테스트를 만들 패키지를 정하지 못했습니다: main 클래스가 ${if (mainClass.isEmpty()) "없습니다" else "기본 패키지에 있습니다($mainClass)"}. " +
                    "사이트의 @SpringBootApplication 클래스를 패키지 안에 둡니다.",
            )
        }
        val packageName = mainClass.substringBeforeLast('.')
        val sources = siteTestSources.files.filter { it.isFile && it.name.endsWith(".java") }.map { it.readText() }
        val dir = outputDir.get().asFile
        dir.deleteRecursively()
        val packageDir = dir.resolve(packageName.replace('.', '/'))
        packageDir.mkdirs()
        val generated = mutableListOf<String>()
        for (contract in SiteContract.ALL) {
            if (contract.id in excludes.get() || sources.any { contract.isExtendedBy(it) }) {
                continue
            }
            packageDir.resolve("${contract.className}.java").writeText(contract.render(packageName, mainClass))
            generated += contract.className
        }
        summary.get().asFile.apply {
            parentFile.mkdirs()
            writeText(generated.joinToString("") { "$it\n" })
        }
    }
}
