package dev.isaacwell.kasl.gradle

import org.assertj.core.api.Assertions.assertThat
import org.gradle.testkit.runner.BuildResult
import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.api.io.TempDirDeletionStrategy
import java.io.File
import java.util.jar.JarOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import javax.tools.ToolProvider

/**
 * 사이트용 플러그인(`dev.isaacwell.kasl`)을 테스트용 사이트에 적용해 작업을 실제로 돌려 본다 (Gradle TestKit).
 *
 * 코어 모듈은 테스트 폴더의 폴더 저장소에 흉내로 둔다: `kasl-bom`(버전만), `kasl-core`(yaml의 줄을 그대로 옮겨 적는
 * `BuildSettingsExport`), `kasl-test`(빈 jar). 실제 코어와의 연결은 데모 사이트의 빌드와 `./kasl-repo test new-site`가 본다.
 */
class KaslSitePluginTest {
    // Windows에서는 TestKit이 띄운 Gradle 데몬이 테스트가 끝난 뒤에도 폴더 저장소의 jar를 열어 두어 지우지 못한다.
    // 테스트는 통과했는데 정리 실패로 FAILED가 되지 않게, 지우지 못한 파일은 경고만 남긴다(빌드 폴더 아래라 clean이 지운다)
    @TempDir(deletionStrategy = TempDirDeletionStrategy.IgnoreFailures::class)
    lateinit var dir: File

    private val version: String = System.getProperty("kasl.version")

    private fun createSite(
        buildScript: String = "",
        yaml: String = "kasl:\n  theme:\n    dark: system\n",
        frontend: Boolean = true,
        kaslInfra: String? = "recommended",
    ): File {
        createRepository()
        if (kaslInfra != null) {
            File(dir, "gradle.properties").writeText("kaslInfra=$kaslInfra\n")
        }
        if (kaslInfra == "recommended") {
            // 생성기가 만드는 사이트 설정(권장 인프라를 쓰는 사이트에는 늘 있다)
            File(dir, "deploy").mkdirs()
            File(dir, "deploy/site.conf").writeText("SITE=site\n")
        }
        val backend = File(dir, "backend")
        File(backend, "src/main/resources").mkdirs()
        File(dir, "settings.gradle.kts").writeText(
            """
            dependencyResolutionManagement {
                repositories {
                    maven { url = uri("repo") }
                }
            }
            rootProject.name = "site"
            include("backend")
            """.trimIndent(),
        )
        File(backend, "build.gradle.kts").writeText(
            """
            plugins {
                id("dev.isaacwell.kasl")
            }
            springBoot {
                mainClass = "org.example.site.SiteApplication"
            }
            """.trimIndent() + "\n" + buildScript + "\n",
        )
        File(backend, "src/main/resources/application.yaml").writeText(yaml)
        if (frontend) {
            File(dir, "frontend").mkdirs()
        }
        return backend
    }

    /** 코어 모듈을 흉내 낸 폴더 저장소. */
    private fun createRepository() {
        val group = File(dir, "repo/dev/isaacwell/kasl")
        val modules =
            listOf(
                "kasl-core",
                "kasl-test",
                "kasl-board",
                "kasl-member",
                "kasl-commerce",
                "kasl-commerce-mock",
                "kasl-devtools",
                "kasl-infra-tools",
            )
        val managed =
            modules.joinToString("") {
                "<dependency><groupId>dev.isaacwell.kasl</groupId><artifactId>$it</artifactId><version>$version</version></dependency>"
            }
        writePom(group, "kasl-bom", "pom", "<dependencyManagement><dependencies>$managed</dependencies></dependencyManagement>")
        for (module in modules) {
            val body =
                if (module == "kasl-commerce-mock") {
                    "<dependencies><dependency><groupId>dev.isaacwell.kasl</groupId><artifactId>kasl-commerce</artifactId>" +
                        "<version>$version</version></dependency></dependencies>"
                } else {
                    ""
                }
            writePom(group, module, "jar", body)
            val jar = File(group, "$module/$version/$module-$version.jar")
            JarOutputStream(jar.outputStream()).use { output ->
                if (module == "kasl-core") {
                    val name = "dev/isaacwell/kasl/autoconfigure/BuildSettingsExport.class"
                    output.putNextEntry(ZipEntry(name))
                    output.write(File(compileExportStub(), name).readBytes())
                    output.closeEntry()
                }
                if (module.startsWith("kasl-commerce")) {
                    // 내용이 없는 jar는 Spring Boot 플러그인이 라이브러리로 보지 않아 실행 jar에 넣지 않는다
                    output.putNextEntry(ZipEntry("META-INF/kasl/$module.txt"))
                    output.closeEntry()
                }
                if (module == "kasl-devtools") {
                    val name = "dev/isaacwell/kasl/devtools/KaslDevtools.class"
                    output.putNextEntry(ZipEntry(name))
                    output.write(File(compileDevtoolsStub(), name).readBytes())
                    output.closeEntry()
                }
            }
        }
        writePom(group, "kasl-infra-server", "tar.gz", "")
        File(group, "kasl-infra-server/$version/kasl-infra-server-$version.tar.gz").writeText("server tools $version")
    }

    /** 바깥 라이브러리를 흉내 낸 빈 jar(버전 0.0.0)를 폴더 저장소에 둔다. */
    private fun createThirdParty(
        group: String,
        artifact: String,
        body: String = "",
    ) {
        val folder = File(dir, "repo/${group.replace('.', '/')}/$artifact/0.0.0")
        folder.mkdirs()
        File(folder, "$artifact-0.0.0.pom").writeText(
            "<project xmlns=\"http://maven.apache.org/POM/4.0.0\"><modelVersion>4.0.0</modelVersion>" +
                "<groupId>$group</groupId><artifactId>$artifact</artifactId><version>0.0.0</version>$body</project>",
        )
        JarOutputStream(File(folder, "$artifact-0.0.0.jar").outputStream()).close()
    }

    private fun writePom(
        group: File,
        artifact: String,
        packaging: String,
        body: String,
    ) {
        val folder = File(group, "$artifact/$version")
        folder.mkdirs()
        File(folder, "$artifact-$version.pom").writeText(
            "<project xmlns=\"http://maven.apache.org/POM/4.0.0\"><modelVersion>4.0.0</modelVersion>" +
                "<groupId>dev.isaacwell.kasl</groupId><artifactId>$artifact</artifactId><version>$version</version>" +
                "<packaging>$packaging</packaging>$body</project>",
        )
    }

    /** 테스트용 kasl-devtools의 `main` 본문. 기본은 KASL이 관리하는 파일이 원본과 같은 것(0)이다. */
    private var devtoolsMain = "System.exit(0);"

    /** [devtoolsMain]을 본문으로 하는 흉내 `KaslDevtools`를 컴파일한다. 받은 인자와 KASL_DEV_ROOT를 작업 폴더의 args.txt에 적는다. */
    private fun compileDevtoolsStub(): File {
        val source = File(dir, "stub-src/dev/isaacwell/kasl/devtools/KaslDevtools.java")
        source.parentFile.mkdirs()
        source.writeText(
            """
            package dev.isaacwell.kasl.devtools;

            import java.nio.file.Files;
            import java.nio.file.Path;

            public final class KaslDevtools {
                public static void main(String[] args) throws Exception {
                    Files.writeString(Path.of("args.txt"), String.join(" ", args) + "\n" +System.getenv("KASL_DEV_ROOT"));
                    $devtoolsMain
                }
            }
            """.trimIndent(),
        )
        val classes = File(dir, "stub-devtools-classes")
        classes.mkdirs()
        val exit =
            ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "17", "-d", classes.path, source.path)
        check(exit == 0) { "테스트용 kasl-devtools를 컴파일하지 못했습니다" }
        return classes
    }

    /** yaml의 줄을 값으로 옮겨 적는 흉내 `BuildSettingsExport`를 컴파일한다. */
    private fun compileExportStub(): File {
        val source = File(dir, "stub-src/dev/isaacwell/kasl/autoconfigure/BuildSettingsExport.java")
        source.parentFile.mkdirs()
        source.writeText(
            """
            package dev.isaacwell.kasl.autoconfigure;

            import java.nio.file.Files;
            import java.nio.file.Path;

            public final class BuildSettingsExport {
                public static void main(String[] args) throws Exception {
                    StringBuilder text = new StringBuilder("// 만든 파일\n");
                    for (String line : Files.readAllLines(Path.of(args[0]))) {
                        text.append("value: ").append(line.strip()).append('\n');
                    }
                    Files.createDirectories(Path.of(args[1]).getParent());
                    Files.writeString(Path.of(args[1]), text.toString());
                    if (args.length == 3) {
                        String admin = "";
                        for (String line : Files.readAllLines(Path.of(args[0]))) {
                            if (line.strip().startsWith("path:")) {
                                admin = line.strip().substring(5).strip();
                            }
                        }
                        Files.writeString(Path.of(args[2]), admin);
                    }
                }
            }
            """.trimIndent(),
        )
        val classes = File(dir, "stub-classes")
        classes.mkdirs()
        val exit =
            ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "17", "-d", classes.path, source.path)
        check(exit == 0) { "테스트용 클래스를 컴파일하지 못했습니다" }
        return classes
    }

    private fun runner(vararg arguments: String): GradleRunner =
        GradleRunner
            .create()
            .withProjectDir(dir)
            .withTestKitDir(File(System.getProperty("kasl.testkit.dir")))
            .withPluginClasspath()
            .withArguments(*arguments, "--stacktrace")

    private fun buildSettings(): File = File(dir, "frontend/src/generated/build-settings.ts")

    private fun outcome(
        result: BuildResult,
        task: String,
    ): TaskOutcome? = result.task(task)?.outcome

    @Nested
    @DisplayName("installKaslDev 테스트")
    inner class InstallKaslDevTest {
        @Test
        @DisplayName("KASL과 같은 버전의 kasl-devtools를 <루트>/build/kasl-dev의 lib에 두고 bin에 시작 스크립트를 만든다")
        fun installKaslDev_site_installsToolWithStartScripts() {
            // Given
            createSite()

            // When
            runner(":backend:installKaslDev").build()

            // Then
            val home = File(dir, "build/kasl-dev")
            assertThat(File(home, "lib/kasl-devtools-$version.jar")).isFile()
            val script = File(home, "bin/kasl-dev")
            assertThat(script).isFile()
            assertThat(script.canExecute()).isTrue()
            assertThat(script.readText())
                .contains("dev.isaacwell.kasl.devtools.KaslDevtools")
                .contains("\$APP_HOME/lib/kasl-devtools-$version.jar")
                .contains("KASL_DEV_OPTS")
            assertThat(File(home, "bin/kasl-dev.bat").readText()).contains("dev.isaacwell.kasl.devtools.KaslDevtools")
        }

        @Test
        @DisplayName("저장소의 jar와 서버 도구 번들을 버전이 같은 새 파일로 바꾸면 다시 설치하고, 바뀌지 않았으면 최신으로 건너뛴다")
        fun installKaslDev_sameVersionNewJar_reinstalls() {
            // Given: 폴더 저장소(새 사이트 검사의 build/repo, 공개 전 kaslRepo)는 Gradle이 캐시하지 않고 파일 내용으로 입력을 비교한다
            createSite()
            runner(":backend:installKaslDev").build()
            val group = File(dir, "repo/dev/isaacwell/kasl")
            val newJar = File(group, "kasl-devtools/$version/kasl-devtools-$version.jar")
            JarOutputStream(newJar.outputStream()).use { output ->
                output.putNextEntry(ZipEntry("dev/isaacwell/kasl/devtools/Rebuilt.txt"))
                output.write("다시 만든 jar".toByteArray())
                output.closeEntry()
            }
            File(group, "kasl-infra-server/$version/kasl-infra-server-$version.tar.gz").writeText("server tools rebuilt")

            // When
            val changed = runner(":backend:installKaslDev").build()
            val unchanged = runner(":backend:installKaslDev").build()

            // Then
            val home = File(dir, "build/kasl-dev")
            assertThat(outcome(changed, ":backend:installKaslDev")).isEqualTo(TaskOutcome.SUCCESS)
            assertThat(File(home, "lib/kasl-devtools-$version.jar").readBytes()).isEqualTo(newJar.readBytes())
            assertThat(File(home, "share/kasl-infra-server.tar.gz").readText()).isEqualTo("server tools rebuilt")
            assertThat(outcome(unchanged, ":backend:installKaslDev")).isEqualTo(TaskOutcome.UP_TO_DATE)
        }

        @Test
        @DisplayName("KASL과 같은 버전의 서버 도구 번들을 버전이 없는 이름(share/kasl-infra-server.tar.gz)으로 두고, 선택 모듈의 목록을 share/kasl-modules.txt에 쓴다")
        fun installKaslDev_site_installsServerToolsBundle() {
            // Given: 선택 모듈은 빌드 파일에 적은 것만 본다(주석은 의존성이 아니다). AI 공급자 모듈은 ai다.
            // 회원 모듈은 신고 모듈(moderation)을 데려오므로 목록에 함께 적힌다
            createSite(
                buildScript =
                    """
                    dependencies {
                        implementation("dev.isaacwell.kasl:kasl-member")
                        // implementation("dev.isaacwell.kasl:kasl-board")
                        runtimeOnly("dev.isaacwell.kasl:kasl-ai-anthropic")
                        testImplementation("dev.isaacwell.kasl:kasl-board")
                    }
                    """.trimIndent(),
            )

            // When
            runner(":backend:installKaslDev").build()

            // Then
            val share = File(dir, "build/kasl-dev/share")
            assertThat(share.list()).containsExactlyInAnyOrder("kasl-infra-server.tar.gz", "kasl-modules.txt")
            assertThat(File(share, "kasl-infra-server.tar.gz").readText()).isEqualTo("server tools $version")
            assertThat(File(share, "kasl-modules.txt").readLines().filterNot { it.startsWith("#") })
                .containsExactly("ai member moderation")
        }

        @Test
        @DisplayName("선택 모듈이 없는 사이트의 모듈 목록은 빈 줄이다")
        fun installKaslDev_noModules_writesEmptyList() {
            // Given
            createSite()

            // When
            runner(":backend:installKaslDev").build()

            // Then
            assertThat(File(dir, "build/kasl-dev/share/kasl-modules.txt").readLines().filterNot { it.startsWith("#") })
                .containsExactly("")
        }

        @Test
        @DisplayName("kaslInfra=recommended면 권장 인프라의 도구(kasl-infra-tools)를 lib에 함께 두고 시작 스크립트에 -Dkasl.infra=recommended와 attach·core dump를 끄는 옵션을 준다")
        fun installKaslDev_recommended_installsInfraTools() {
            // Given
            createSite(kaslInfra = "recommended")

            // When
            runner(":backend:installKaslDev").build()

            // Then
            val home = File(dir, "build/kasl-dev")
            assertThat(File(home, "lib/kasl-infra-tools-$version.jar")).isFile()
            assertThat(File(home, "bin/kasl-dev").readText()).contains("-Dkasl.infra=recommended")
            // ops push secrets가 보관소를 읽는 동안 heap dump·core 파일이 남지 않게
            assertThat(File(home, "bin/kasl-dev").readText())
                .contains("-XX:+DisableAttachMechanism", "-XX:-CreateCoredumpOnCrash")
                .doesNotContain("HeapDumpOnOutOfMemoryError")
            assertThat(File(home, "bin/kasl-dev.bat").readText())
                .contains("-XX:+DisableAttachMechanism", "-XX:-CreateCoredumpOnCrash")
        }

        @Test
        @DisplayName("kaslInfra=none이면 프레임워크 도구만 두고 서버 도구 번들을 받지 않으며, 시작 스크립트가 -Dkasl.infra=none을 준다")
        fun installKaslDev_none_frameworkOnly() {
            // Given
            createSite(kaslInfra = "none")

            // When
            runner(":backend:installKaslDev").build()

            // Then
            val home = File(dir, "build/kasl-dev")
            assertThat(File(home, "lib").list()).containsExactly("kasl-devtools-$version.jar")
            assertThat(File(home, "share")).doesNotExist()
            assertThat(File(home, "bin/kasl-dev").readText()).contains("-Dkasl.infra=none")
            assertThat(File(home, "bin/kasl-dev.bat").readText()).contains("-Dkasl.infra=none")
        }

        @Test
        @DisplayName("KASL 저장소 안의 사이트는 배포된 번들 대신 같은 빌드의 :kasl-infra-server가 만든 번들을 둔다")
        fun installKaslDev_inKaslBuild_usesServerToolsProject() {
            // Given: KASL 저장소처럼 코어·도구 모듈이 같은 빌드에 있다. 폴더 저장소의 번들과 내용을 다르게 둔다
            createSite()
            val modules =
                listOf(
                    "kasl-bom",
                    "kasl-core",
                    "kasl-board",
                    "kasl-member",
                    "kasl-ai",
                    "kasl-ai-anthropic",
                    "kasl-ai-openai",
                    "kasl-test",
                    "kasl-devtools",
                    "kasl-infra-tools",
                    "kasl-infra-server",
                )
            File(dir, "settings.gradle.kts").appendText("\ninclude(${modules.joinToString { "\"$it\"" }})\n")
            modules.forEach { File(dir, it).mkdirs() }
            File(dir, "kasl-devtools/build.gradle.kts").writeText("plugins { `java-library` }\n")
            File(dir, "kasl-infra-tools/build.gradle.kts").writeText("plugins { `java-library` }\n")
            // infra/kasl-infra-server/build.gradle.kts의 serverToolsBundle과 같은 속성으로 번들을 내놓는다
            File(dir, "kasl-infra-server/build.gradle.kts").writeText(
                """
                val bundle = layout.buildDirectory.file("kasl-infra-server.tar.gz")
                val packageServerTools =
                    tasks.register("packageServerTools") {
                        outputs.file(bundle)
                        doLast { bundle.get().asFile.writeText("in-build server tools") }
                    }
                configurations.create("serverToolsBundle") {
                    isCanBeConsumed = true
                    isCanBeResolved = false
                    attributes { attribute(Category.CATEGORY_ATTRIBUTE, objects.named("kasl-infra-server-bundle")) }
                    outgoing.artifact(bundle) { builtBy(packageServerTools) }
                }
                """.trimIndent(),
            )

            // When
            val result = runner(":backend:installKaslDev").build()

            // Then
            assertThat(outcome(result, ":kasl-infra-server:packageServerTools")).isEqualTo(TaskOutcome.SUCCESS)
            val share = File(dir, "build/kasl-dev/share")
            assertThat(share.list()).containsExactlyInAnyOrder("kasl-infra-server.tar.gz", "kasl-modules.txt")
            assertThat(File(share, "kasl-infra-server.tar.gz").readText()).isEqualTo("in-build server tools")
            assertThat(File(dir, "build/kasl-dev/lib/kasl-devtools.jar")).isFile()
            assertThat(File(dir, "build/kasl-dev/lib/kasl-infra-tools.jar")).isFile()
        }
    }

    @Nested
    @DisplayName("kaslInfra 테스트")
    inner class KaslInfraTest {
        @Test
        @DisplayName("gradle.properties에 kaslInfra가 없으면 두 값을 알리며 빌드가 멈춘다")
        fun kaslInfra_missing_fails() {
            // Given
            createSite(kaslInfra = null)

            // When
            val result = runner(":backend:help").buildAndFail()

            // Then
            assertThat(result.output)
                .contains("gradle.properties에 kaslInfra가 없습니다")
                .contains("kaslInfra=recommended")
                .contains("kaslInfra=none")
        }

        @Test
        @DisplayName("모르는 값이면 그 값을 알리며 빌드가 멈춘다")
        fun kaslInfra_unknown_fails() {
            // Given
            createSite(kaslInfra = "reference")

            // When
            val result = runner(":backend:help").buildAndFail()

            // Then
            assertThat(result.output)
                .contains("gradle.properties의 kaslInfra=reference 를 모릅니다")
                .contains("recommended(권장 인프라 사용) 또는 none(사용하지 않음)")
        }

        @Test
        @DisplayName("recommended인데 deploy/site.conf가 없으면 되살리는 법을 알리며 빌드가 멈춘다")
        fun kaslInfra_recommendedWithoutSiteConf_fails() {
            // Given
            createSite(kaslInfra = "recommended")
            File(dir, "deploy/site.conf").delete()

            // When
            val result = runner(":backend:help").buildAndFail()

            // Then
            assertThat(result.output)
                .contains("deploy/site.conf가 없습니다")
                .contains("git restore deploy/site.conf")
                .contains("같은 버전의 새 사이트 생성기")
        }

        @Test
        @DisplayName("recommended와 none은 받아들인다")
        fun kaslInfra_known_configures() {
            for (value in listOf("recommended", "none")) {
                // Given
                createSite(kaslInfra = value)

                // When
                val result = runner(":backend:help").build()

                // Then
                assertThat(outcome(result, ":backend:help")).`as`(value).isEqualTo(TaskOutcome.SUCCESS)
            }
        }
    }

    @Nested
    @DisplayName("generateBuildSettings 테스트")
    inner class GenerateBuildSettingsTest {
        @Test
        @DisplayName("yaml의 값으로 프론트의 src/generated/build-settings.ts를 만들고, 다시 만들었다고 사이트 루트 기준 경로로 알린다")
        fun generateBuildSettings_frontendExists_writesFileAndAnnounces() {
            // Given
            createSite()

            // When
            val result = runner(":backend:generateBuildSettings").build()

            // Then
            assertThat(buildSettings().readText()).isEqualTo("// 만든 파일\nvalue: kasl:\nvalue: theme:\nvalue: dark: system\n")
            assertThat(result.output).contains("다시 만들었습니다: frontend/src/generated/build-settings.ts")
        }

        @Test
        @DisplayName("내용이 같으면 파일을 건드리지 않고 알리지도 않는다")
        fun generateBuildSettings_sameContent_leavesFile() {
            // Given
            createSite()
            runner(":backend:generateBuildSettings").build()
            buildSettings().setLastModified(1_000_000_000_000)

            // When
            val result = runner(":backend:generateBuildSettings", "--rerun-tasks").build()

            // Then
            assertThat(buildSettings().lastModified()).isEqualTo(1_000_000_000_000)
            assertThat(result.output).doesNotContain("다시 만들었습니다")
        }

        @Test
        @DisplayName("머리 주석만 달라도 다시 쓴다: 커밋된 파일이 만든 내용과 글자까지 같아야 check all이 통과한다")
        fun generateBuildSettings_onlyCommentDiffers_rewrites() {
            // Given
            createSite()
            runner(":backend:generateBuildSettings").build()
            buildSettings().writeText(buildSettings().readText().replace("// 만든 파일", "// 손으로 옮긴 파일"))

            // When
            runner(":backend:generateBuildSettings").build()

            // Then
            assertThat(buildSettings().readText()).startsWith("// 만든 파일\n")
        }

        @Test
        @DisplayName("yaml의 값이 바뀌면 check가 파일을 다시 만들고 통과한다")
        fun check_yamlChanged_regeneratesAndSucceeds() {
            // Given
            val backend = createSite()
            runner(":backend:generateBuildSettings").build()
            File(backend, "src/main/resources/application.yaml").writeText("kasl:\n  theme:\n    dark: off\n")

            // When
            val result = runner(":backend:check", "-x", "test", "-x", "spotlessCheck").build()

            // Then
            assertThat(buildSettings().readText()).contains("value: dark: off").doesNotContain("dark: system")
            assertThat(result.output).contains("다시 만들었습니다: frontend/src/generated/build-settings.ts")
        }

        @Test
        @DisplayName("프론트를 빌드하지 않는 사이트(데모)에서도 check가 파일을 다시 만든다")
        fun check_frontendBuildDisabled_stillGeneratesBuildSettings() {
            // Given
            createSite(buildScript = "kasl {\n    frontendBuild = false\n}")

            // When
            val result = runner(":backend:check", "-x", "test", "-x", "spotlessCheck").build()

            // Then
            assertThat(outcome(result, ":backend:generateBuildSettings")).isEqualTo(TaskOutcome.SUCCESS)
            assertThat(outcome(result, ":backend:frontendGenApi")).isEqualTo(TaskOutcome.SKIPPED)
            assertThat(buildSettings()).exists()
        }

        @Test
        @DisplayName("프론트 폴더가 없으면 건너뛴다")
        fun generateBuildSettings_noFrontend_isSkipped() {
            // Given
            createSite(frontend = false)

            // When
            val result = runner(":backend:generateBuildSettings").build()

            // Then
            assertThat(outcome(result, ":backend:generateBuildSettings")).isEqualTo(TaskOutcome.SKIPPED)
        }
    }

    @Nested
    @DisplayName("frontendInstall 테스트")
    inner class FrontendInstallTest {
        @Test
        @DisplayName("설치할 의존성이 있는데 잠금 파일이 없으면 만드는 명령을 알리며 멈춘다")
        fun frontendInstall_noLockFile_failsWithCommand() {
            // Given
            createSite()
            File(dir, "frontend/package.json").writeText("{\"name\":\"site\",\"private\":true,\"dependencies\":{\"a\":\"1.0.0\"}}")

            // When
            val result = runner(":backend:frontendInstall").buildAndFail()

            // Then
            assertThat(outcome(result, ":backend:frontendInstall")).isEqualTo(TaskOutcome.FAILED)
            assertThat(result.output).contains("./kasl update dependency-locks")
        }

        @Test
        @DisplayName("node_modules가 있으면 잠금 파일이 없어도 건너뛴다")
        fun frontendInstall_installed_isSkipped() {
            // Given
            createSite()
            File(dir, "frontend/package.json").writeText("{\"name\":\"site\",\"private\":true,\"dependencies\":{\"a\":\"1.0.0\"}}")
            File(dir, "frontend/node_modules").mkdirs()

            // When
            val result = runner(":backend:frontendInstall").build()

            // Then
            assertThat(outcome(result, ":backend:frontendInstall")).isEqualTo(TaskOutcome.SKIPPED)
        }

        @Test
        @DisplayName("잠금 파일이 바뀌면 다시 설치하고, 맞으면 건너뛴다")
        fun frontendInstall_lockChanged_reinstallsOnce() {
            // Given: 네트워크 없이 설치할 수 있게 폴더 의존성(link)을 쓴다
            createSite()
            for (name in listOf("a", "b")) {
                File(dir, "frontend/local/$name/package.json").apply { parentFile.mkdirs() }.writeText("{\"name\":\"$name\",\"version\":\"1.0.0\"}")
            }

            fun writeLock(vararg names: String) {
                val dependencies = names.joinToString(",", "{", "}") { "\"$it\":\"file:local/$it\"" }
                val entries =
                    names.joinToString("") {
                        ",\"local/$it\":{\"version\":\"1.0.0\"},\"node_modules/$it\":{\"resolved\":\"local/$it\",\"link\":true}"
                    }
                File(dir, "frontend/package.json").writeText("{\"name\":\"site\",\"private\":true,\"dependencies\":$dependencies}")
                File(dir, "frontend/package-lock.json").writeText(
                    "{\"name\":\"site\",\"lockfileVersion\":3,\"requires\":true,\"packages\":{\"\":{\"name\":\"site\",\"dependencies\":$dependencies}$entries}}",
                )
            }
            writeLock("a")
            runner(":backend:frontendInstall").build()

            // When
            val unchanged = runner(":backend:frontendInstall").build()
            writeLock("a", "b")
            val changed = runner(":backend:frontendInstall").build()
            val again = runner(":backend:frontendInstall").build()

            // Then
            assertThat(outcome(unchanged, ":backend:frontendInstall")).isEqualTo(TaskOutcome.SKIPPED)
            assertThat(outcome(changed, ":backend:frontendInstall")).isEqualTo(TaskOutcome.SUCCESS)
            assertThat(changed.output).contains("package-lock.json과 달라 npm ci로 다시 설치합니다")
            assertThat(File(dir, "frontend/node_modules/b/package.json")).exists()
            assertThat(outcome(again, ":backend:frontendInstall")).isEqualTo(TaskOutcome.SKIPPED)
        }
    }

    @Nested
    @DisplayName("frontendGenApi 테스트")
    inner class FrontendGenApiTest {
        /** gen:api가 명세 자리(없으면 "없음")를 적고 알리는 프론트. */
        private fun createGenApiFrontend() {
            File(dir, "frontend/gen.cjs").writeText(
                "const fs = require('fs');" +
                    "fs.mkdirSync('src/generated', { recursive: true });" +
                    "fs.writeFileSync('src/generated/site-api.ts', 'made');" +
                    "console.log('다시 만들었습니다: frontend/src/generated/site-api.ts');",
            )
            File(dir, "frontend/package.json").writeText(
                "{\"name\":\"site\",\"private\":true,\"scripts\":{\"gen:api\":\"node gen.cjs\",\"check\":\"node -e 0\"}}",
            )
        }

        @Test
        @DisplayName("check에서 test 뒤, frontendCheck 앞에 돈다")
        fun check_dryRun_runsGenApiBetweenTestAndFrontendCheck() {
            // Given
            createSite()

            // When
            val result = runner(":backend:check", "--dry-run").build()

            // Then
            val lines = result.output.lines()
            val test = lines.indexOfFirst { it.startsWith(":backend:test ") }
            val genApi = lines.indexOfFirst { it.startsWith(":backend:frontendGenApi ") }
            val frontendCheck = lines.indexOfFirst { it.startsWith(":backend:frontendCheck ") }
            assertThat(test).isNotNegative()
            assertThat(genApi).isGreaterThan(test)
            assertThat(frontendCheck).isGreaterThan(genApi)
        }

        @Test
        @DisplayName("테스트를 건너뛴 실행(-x test)에서는 API 타입을 다시 만들지 않고 그렇다고 알린다: 지난 명세로 커밋된 파일을 덮지 않는다")
        fun check_testExcluded_skipsGenApi() {
            // Given
            createSite()
            createGenApiFrontend()
            File(dir, "frontend/src/generated").mkdirs()
            File(dir, "frontend/src/generated/site-api.ts").writeText("committed")

            // When
            val result = runner(":backend:check", "-x", "test", "-x", "spotlessCheck").build()

            // Then
            assertThat(outcome(result, ":backend:frontendGenApi")).isEqualTo(TaskOutcome.SKIPPED)
            assertThat(result.output).contains("테스트를 건너뛰어 API 타입(src/generated/site-api.ts)을 다시 만들지 않았습니다")
            assertThat(File(dir, "frontend/src/generated/site-api.ts")).hasContent("committed")
        }

        @Test
        @DisplayName("테스트가 함께 돌면 npm run gen:api로 API 타입을 다시 만든다")
        fun frontendGenApi_withTest_runsGenApi() {
            // Given: 계약 테스트를 모두 빼 테스트가 소스 없이 끝나게 한다
            createSite(
                buildScript =
                    "kasl {\n    siteTests {\n        exclude(\"startup\", \"architecture\", \"openapi\", \"permissions\", \"personal-data\")\n    }\n}",
            )
            createGenApiFrontend()

            // When
            val result = runner(":backend:frontendGenApi").build()

            // Then
            assertThat(outcome(result, ":backend:frontendGenApi")).isEqualTo(TaskOutcome.SUCCESS)
            assertThat(File(dir, "frontend/src/generated/site-api.ts")).hasContent("made")
            assertThat(result.output).contains("다시 만들었습니다: frontend/src/generated/site-api.ts")
        }

        @Test
        @DisplayName("package.json에 gen:api가 없으면 건너뛴다")
        fun frontendGenApi_noScript_isSkipped() {
            // Given
            createSite()
            File(dir, "frontend/package.json").writeText("{\"name\":\"site\",\"private\":true,\"scripts\":{}}")

            // When
            val result = runner(":backend:frontendGenApi", "-x", "test").build()

            // Then
            assertThat(outcome(result, ":backend:frontendGenApi")).isEqualTo(TaskOutcome.SKIPPED)
        }
    }

    @Nested
    @DisplayName("checkProductionClasspath 테스트")
    inner class CheckProductionClasspathTest {
        @Test
        @DisplayName("kasl-test가 테스트 의존성으로만 있으면 통과한다")
        fun checkProductionClasspath_testOnly_succeeds() {
            // Given
            createSite()

            // When
            val result = runner(":backend:checkProductionClasspath").build()

            // Then
            assertThat(outcome(result, ":backend:checkProductionClasspath")).isEqualTo(TaskOutcome.SUCCESS)
        }

        @Test
        @DisplayName("kasl-test를 운영 의존성에 넣으면 jar를 만들기 전에 실패한다")
        fun bootJar_kaslTestInImplementation_fails() {
            // Given
            createSite(buildScript = "dependencies {\n    implementation(\"dev.isaacwell.kasl:kasl-test\")\n}")

            // When
            val result = runner(":backend:bootJar").buildAndFail()

            // Then
            assertThat(result.output).contains("kasl-test가 들어 있습니다")
        }

        @Test
        @DisplayName("모의 결제를 implementation으로 선언하면 jar를 만들기 전에 실패하고 선언하는 방법을 알린다")
        fun bootJar_commerceMockInImplementation_fails() {
            // Given
            createSite(buildScript = "dependencies {\n    implementation(\"dev.isaacwell.kasl:kasl-commerce-mock\")\n}")

            // When
            val result = runner(":backend:bootJar").buildAndFail()

            // Then
            assertThat(result.output)
                .contains("모의 결제가 들어 있습니다")
                .contains("testAndDevelopmentOnly(\"dev.isaacwell.kasl:kasl-commerce-mock\")")
        }

        @Test
        @DisplayName("테스트 전용 라이브러리(springdoc)를 운영 의존성에 넣으면 실패한다")
        fun checkProductionClasspath_springdocInImplementation_fails() {
            // Given
            createSite(buildScript = "dependencies {\n    implementation(\"org.springdoc:springdoc-openapi-starter-webmvc-api:0.0.0\")\n}")
            createThirdParty("org.springdoc", "springdoc-openapi-starter-webmvc-api")

            // When
            val result = runner(":backend:checkProductionClasspath").buildAndFail()

            // Then
            assertThat(result.output).contains("테스트 전용 라이브러리가 들어 있습니다").contains("org.springdoc:springdoc-openapi-starter-webmvc-api")
        }

        @Test
        @DisplayName("다른 라이브러리가 끌고 온 테스트 전용 라이브러리(Testcontainers)도 잡는다")
        fun checkProductionClasspath_transitiveTestcontainers_fails() {
            // Given
            createSite(buildScript = "dependencies {\n    implementation(\"org.example:carrier:0.0.0\")\n}")
            createThirdParty("org.testcontainers", "testcontainers")
            createThirdParty(
                "org.example",
                "carrier",
                "<dependencies><dependency><groupId>org.testcontainers</groupId><artifactId>testcontainers</artifactId>" +
                    "<version>0.0.0</version></dependency></dependencies>",
            )

            // When
            val result = runner(":backend:checkProductionClasspath").buildAndFail()

            // Then
            assertThat(result.output).contains("org.testcontainers:testcontainers")
        }

        @Test
        @DisplayName("이름이 비슷할 뿐인 운영 라이브러리는 통과한다")
        fun checkProductionClasspath_ordinaryLibrary_succeeds() {
            // Given
            createSite(buildScript = "dependencies {\n    implementation(\"org.example:latest-tester:0.0.0\")\n}")
            createThirdParty("org.example", "latest-tester")

            // When
            val result = runner(":backend:checkProductionClasspath").build()

            // Then
            assertThat(outcome(result, ":backend:checkProductionClasspath")).isEqualTo(TaskOutcome.SUCCESS)
        }
    }

    @Nested
    @DisplayName("bootJar 테스트")
    inner class BootJarTest {
        private fun entries(
            backend: File,
            path: String = "build/libs/backend.jar",
        ): List<String> =
            ZipFile(File(backend, path)).use { jar -> jar.entries().toList().map { it.name } }

        private fun createDist() {
            val dist = File(dir, "frontend/dist")
            File(dist, "client/assets").mkdirs()
            File(dist, "prerendered/ko").mkdirs()
            File(dist, "kasl-manifest.json").writeText("{}")
            File(dist, "client/index.html").writeText("<html></html>")
            File(dist, "client/assets/app.js").writeText("")
            File(dist, "prerendered/ko/index.html").writeText("<html></html>")
            File(dist, "stats.html").writeText("")
        }

        @Test
        @DisplayName("개발 전용으로 선언한 모의 결제는 개발용 jar(build/dev-libs)에만 들어가고 배포하는 jar와 그 SBOM에는 들어가지 않는다")
        fun bootJar_commerceMockDevelopmentOnly_onlyInDevJar() {
            // Given
            val backend =
                createSite(
                    buildScript =
                        "kasl {\n    frontendBuild = false\n}\ndependencies {\n" +
                            "    implementation(\"dev.isaacwell.kasl:kasl-commerce\")\n" +
                            "    testAndDevelopmentOnly(\"dev.isaacwell.kasl:kasl-commerce-mock\")\n}",
                )
            createDist()
            val mock = "BOOT-INF/lib/kasl-commerce-mock-$version.jar"
            val commerce = "BOOT-INF/lib/kasl-commerce-$version.jar"

            // When
            runner(":backend:bootJar", ":backend:bootDevJar").build()

            // Then
            val production = File(backend, "build/libs/backend.jar")
            val development = entries(backend, "build/dev-libs/backend.jar")
            assertThat(entries(backend)).contains(commerce).doesNotContain(mock)
            assertThat(development).contains(commerce, mock, "BOOT-INF/classes/kasl-frontend/kasl-manifest.json")
            val sbom =
                ZipFile(production).use { jar ->
                    jar.getInputStream(jar.getEntry("META-INF/sbom/application.cdx.json")).reader().readText()
                }
            assertThat(sbom).contains("kasl-commerce").doesNotContain("kasl-commerce-mock")
        }

        @Test
        @DisplayName("프론트 산출물(목록 파일, client, prerendered)만 jar의 kasl-frontend 폴더에 넣는다")
        fun bootJar_distExists_packsFrontendBundle() {
            // Given
            val backend = createSite(buildScript = "kasl {\n    frontendBuild = false\n}")
            createDist()

            // When
            runner(":backend:bootJar").build()

            // Then
            assertThat(entries(backend).filter { it.startsWith("BOOT-INF/classes/kasl-frontend/") && !it.endsWith("/") })
                .containsExactlyInAnyOrder(
                    "BOOT-INF/classes/kasl-frontend/kasl-manifest.json",
                    "BOOT-INF/classes/kasl-frontend/client/index.html",
                    "BOOT-INF/classes/kasl-frontend/client/assets/app.js",
                    "BOOT-INF/classes/kasl-frontend/prerendered/ko/index.html",
                )
        }

        @Test
        @DisplayName("프론트를 빌드하게 돼 있으면 빌드 설정 파일을 만든 뒤 npm run build를 돌려 그 산출물을 넣는다")
        fun bootJar_frontendBuildEnabled_runsNpmBuild() {
            // Given
            val backend = createSite()
            val script =
                "const fs = require('fs');" +
                    "fs.mkdirSync('dist/client', { recursive: true });" +
                    "fs.copyFileSync('src/generated/build-settings.ts', 'dist/client/built.txt');" +
                    "fs.writeFileSync('dist/kasl-manifest.json', '{}');"
            File(dir, "frontend/build.cjs").writeText(script)
            File(dir, "frontend/package.json").writeText("{\"name\":\"site\",\"private\":true,\"scripts\":{\"build\":\"node build.cjs\"}}")

            // When
            runner(":backend:bootJar").build()

            // Then
            assertThat(entries(backend)).contains(
                "BOOT-INF/classes/kasl-frontend/kasl-manifest.json",
                "BOOT-INF/classes/kasl-frontend/client/built.txt",
            )
        }

        @Test
        @DisplayName("프론트 빌드에 사이트 설정의 관리자 주소를 환경 변수로 넘긴다: 빌드 파일에 관리자 주소가 없는지의 검사가 실제로 돈다")
        fun bootJar_adminPathInYaml_passesItToFrontendBuild() {
            // Given
            val backend = createSite(yaml = "kasl:\n  admin:\n    path: /mgr-sample\n")
            val script =
                "const fs = require('fs');" +
                    "fs.mkdirSync('dist/client', { recursive: true });" +
                    "fs.writeFileSync('dist/client/seen.txt', process.env.KASL_ADMIN_PATH ?? 'none');" +
                    "fs.writeFileSync('dist/kasl-manifest.json', '{}');"
            File(dir, "frontend/build.cjs").writeText(script)
            File(dir, "frontend/package.json").writeText("{\"name\":\"site\",\"private\":true,\"scripts\":{\"build\":\"node build.cjs\"}}")

            // When
            runner(":backend:bootJar").build()

            // Then
            assertThat(File(dir, "frontend/dist/client/seen.txt").readText()).isEqualTo("/mgr-sample")
            assertThat(File(dir, "frontend/src/generated/build-settings.ts").readText()).doesNotContain("\nvalue: /mgr-sample")
            assertThat(backend.resolve("build/kasl/admin-path.txt")).hasContent("/mgr-sample")
        }

        @Test
        @DisplayName("프론트 폴더가 없는 사이트도 jar가 만들어진다")
        fun bootJar_noFrontend_succeeds() {
            // Given
            val backend = createSite(frontend = false)

            // When
            runner(":backend:bootJar").build()

            // Then
            assertThat(entries(backend)).contains("BOOT-INF/classes/application.yaml")
        }
    }

    @Nested
    @DisplayName("frontendCheck 테스트")
    inner class FrontendCheckTest {
        private fun createFrontend(checkScript: String) {
            File(dir, "frontend/package.json").writeText(
                "{\"name\":\"site\",\"private\":true,\"scripts\":{\"check\":\"$checkScript\"}}",
            )
        }

        @Test
        @DisplayName("check가 빌드 설정 파일을 만든 뒤 npm run check를 돌린다")
        fun check_frontendCheckPasses_runsNpmCheck() {
            // Given
            createSite()
            createFrontend("node -e \\\"require('fs').copyFileSync('src/generated/build-settings.ts', 'checked.txt')\\\"")

            // When
            val result = runner(":backend:frontendCheck", "-x", "test").build()

            // Then
            assertThat(outcome(result, ":backend:frontendCheck")).isEqualTo(TaskOutcome.SUCCESS)
            assertThat(File(dir, "frontend/checked.txt")).exists()
        }

        @Test
        @DisplayName("npm run check가 실패하면 check가 실패한다")
        fun check_frontendCheckFails_failsBuild() {
            // Given
            createSite()
            runner(":backend:generateBuildSettings").build()
            createFrontend("node -e \\\"process.exit(1)\\\"")

            // When
            val result = runner(":backend:check", "-x", "test", "-x", "spotlessCheck").buildAndFail()

            // Then
            assertThat(outcome(result, ":backend:frontendCheck")).isEqualTo(TaskOutcome.FAILED)
        }

        @Test
        @DisplayName("프론트를 빌드하지 않는 사이트에서는 건너뛴다")
        fun check_frontendBuildDisabled_skips() {
            // Given
            createSite(buildScript = "kasl {\n    frontendBuild = false\n}")
            createFrontend("node -e \\\"process.exit(1)\\\"")

            // When
            val result = runner(":backend:frontendCheck").build()

            // Then
            assertThat(outcome(result, ":backend:frontendCheck")).isEqualTo(TaskOutcome.SKIPPED)
        }
    }

    @Nested
    @DisplayName("작업 목록 테스트")
    inner class TaskListTest {
        @Test
        @DisplayName("생성 작업이 등록돼 있고, 명세만 뽑기·사이트 설정 비교·생성 파일 한 번에 만들기 작업은 없다")
        fun tasks_all_listsGeneratorsWithoutRemovedTasks() {
            // Given
            createSite()

            // When
            val result = runner(":backend:tasks", "--all").build()

            // Then
            assertThat(result.output)
                .contains("generateBuildSettings", "frontendGenApi", "frontendBuild")
                .doesNotContain("exportOpenApi", "checkSiteConfig", "generateSiteConfig", "generateKaslFiles")
        }
    }

    @Nested
    @DisplayName("generateKaslSiteTests 테스트")
    inner class GenerateKaslSiteTestsTest {
        private fun generated(): File = File(dir, "backend/build/generated/sources/kaslSiteTests/org/example/site")

        @Test
        @DisplayName("계약 테스트 다섯을 main 클래스의 패키지에 만든다")
        fun generateKaslSiteTests_site_writesFiveContracts() {
            // Given
            createSite()

            // When
            runner(":backend:generateKaslSiteTests").build()

            // Then
            assertThat(generated().list()).containsExactlyInAnyOrder(
                "KaslStartupTest.java",
                "KaslArchitectureRulesTest.java",
                "KaslOpenApiExportTest.java",
                "KaslPermissionTableTest.java",
                "KaslPersonalDataRecordTest.java",
            )
            assertThat(File(generated(), "KaslPermissionTableTest.java").readText())
                .startsWith("package org.example.site;\n")
                .contains("import dev.isaacwell.kasl.test.AdminPermissionTableTest;")
                .contains("@KaslIntegrationTest(classes = SiteApplication.class)\nclass KaslPermissionTableTest extends AdminPermissionTableTest {")
            assertThat(File(generated(), "KaslArchitectureRulesTest.java").readText())
                .doesNotContain("@KaslIntegrationTest")
                .contains("class KaslArchitectureRulesTest extends SiteArchitectureTest {")
        }

        @Test
        @DisplayName("kasl { siteTests { exclude(...) } }로 뺀 것은 만들지 않고, 만든 것의 이름을 적어 둔다")
        fun generateKaslSiteTests_excluded_skipsContract() {
            // Given
            createSite(buildScript = "kasl {\n    siteTests {\n        exclude(\"architecture\", \"personal-data\")\n    }\n}")

            // When
            runner(":backend:generateKaslSiteTests").build()

            // Then
            assertThat(generated().list()).containsExactlyInAnyOrder(
                "KaslStartupTest.java",
                "KaslOpenApiExportTest.java",
                "KaslPermissionTableTest.java",
            )
            assertThat(File(dir, "backend/build/kasl/site-tests.txt"))
                .hasContent("KaslStartupTest\nKaslOpenApiExportTest\nKaslPermissionTableTest")
        }

        @Test
        @DisplayName("사이트가 같은 계약을 상속한 테스트를 두면 그 계약은 만들지 않는다")
        fun generateKaslSiteTests_siteExtendsContract_skipsContract() {
            // Given
            val backend = createSite()
            val own = File(backend, "src/test/java/org/example/site/admin/MyPermissionTest.java")
            own.parentFile.mkdirs()
            own.writeText("package org.example.site.admin;\n\nclass MyPermissionTest extends dev.isaacwell.kasl.test.AdminPermissionTableTest {\n}\n")

            // When
            runner(":backend:generateKaslSiteTests").build()

            // Then
            assertThat(generated().list()).hasSize(4).doesNotContain("KaslPermissionTableTest.java")
        }

        @Test
        @DisplayName("모르는 이름을 빼려 하면 쓸 수 있는 이름을 알리고 실패한다")
        fun generateKaslSiteTests_unknownExclude_fails() {
            // Given
            createSite(buildScript = "kasl {\n    siteTests {\n        exclude(\"permission\")\n    }\n}")

            // When
            val result = runner(":backend:generateKaslSiteTests").buildAndFail()

            // Then
            assertThat(result.output).contains("모르는 이름이 있습니다: [permission]", "permissions")
        }

        @Test
        @DisplayName("만든 폴더가 테스트 소스에 들어 있다")
        fun testSourceSet_generatedDirectory_isIncluded() {
            // Given
            File(dir, "probe.gradle.kts").writeText(
                "tasks.register(\"printTestSources\") {\n" +
                    "    val dirs = project.the<SourceSetContainer>()[\"test\"].java.srcDirs\n" +
                    "    doLast { dirs.forEach { println(\"src: \" + it) } }\n}\n",
            )
            createSite(buildScript = "apply(from = \"../probe.gradle.kts\")")

            // When
            val result = runner(":backend:printTestSources").build()

            // Then
            assertThat(result.output).contains(File("build/generated/sources/kaslSiteTests").path)
        }
    }

    @Nested
    @DisplayName("checkKaslNpmVersions 테스트")
    inner class CheckKaslNpmVersionsTest {
        private fun createPackageJson(
            kasl: String,
            config: String,
        ) {
            File(dir, "frontend/package.json").writeText(
                "{\"name\":\"site\",\"dependencies\":{\"@isaacwell/kasl\":\"$kasl\",\"react\":\"19.3.1\"}," +
                    "\"devDependencies\":{\"@isaacwell/kasl-config\":\"$config\"}}",
            )
        }

        @Test
        @DisplayName("KASL npm 패키지의 버전이 kaslVersion과 같으면 통과한다")
        fun checkKaslNpmVersions_sameVersion_succeeds() {
            // Given
            createSite()
            createPackageJson(version, version)

            // When
            val result = runner(":backend:checkKaslNpmVersions").build()

            // Then
            assertThat(outcome(result, ":backend:checkKaslNpmVersions")).isEqualTo(TaskOutcome.SUCCESS)
        }

        @Test
        @DisplayName("공개 전의 tgz 경로(file:…-<버전>.tgz)도 버전을 읽어 비교한다")
        fun checkKaslNpmVersions_tgzOfSameVersion_succeeds() {
            // Given
            createSite()
            createPackageJson("file:../../npm/isaacwell-kasl-$version.tgz", "file:C:/npm/isaacwell-kasl-config-$version.tgz")

            // When
            val result = runner(":backend:checkKaslNpmVersions").build()

            // Then
            assertThat(outcome(result, ":backend:checkKaslNpmVersions")).isEqualTo(TaskOutcome.SUCCESS)
        }

        @Test
        @DisplayName("버전이 다르거나 범위로 적었으면 실패하고 그 패키지를 알린다")
        fun checkKaslNpmVersions_versionMismatch_fails() {
            // Given
            createSite()
            createPackageJson("0.0.1", "^$version")

            // When
            val result = runner(":backend:checkKaslNpmVersions").buildAndFail()

            // Then
            assertThat(result.output).contains(
                "kaslVersion($version)과 다릅니다",
                "dependencies.@isaacwell/kasl: 0.0.1",
                "devDependencies.@isaacwell/kasl-config: ^$version",
            )
        }

        @Test
        @DisplayName("package.json이 없으면 건너뛰었다고 알린다")
        fun checkKaslNpmVersions_noPackageJson_reportsSkip() {
            // Given
            createSite()

            // When
            val result = runner(":backend:checkKaslNpmVersions").build()

            // Then
            assertThat(result.output).contains("SKIPPED: 프론트의 package.json이 없어")
        }
    }

    @Nested
    @DisplayName("checkKaslModules 테스트")
    inner class CheckKaslModulesTest {
        private fun createSiteTs(modules: String) {
            File(dir, "frontend/src").mkdirs()
            File(dir, "frontend/src/site.ts").writeText(
                "import { defineSite } from '@isaacwell/kasl';\nimport { board } from '@isaacwell/kasl/board';\n\n" +
                    "export default defineSite({\n  // modules: [member()] 는 주석이다\n  modules: [$modules],\n  features: [],\n});\n",
            )
        }

        @Test
        @DisplayName("백엔드의 모듈 의존성과 site.ts의 modules가 같으면 통과한다")
        fun checkKaslModules_same_succeeds() {
            // Given
            createSite(buildScript = "dependencies {\n    implementation(\"dev.isaacwell.kasl:kasl-board\")\n}")
            createSiteTs("board()")

            // When
            val result = runner(":backend:checkKaslModules").build()

            // Then
            assertThat(outcome(result, ":backend:checkKaslModules")).isEqualTo(TaskOutcome.SUCCESS)
        }

        @Test
        @DisplayName("주문·결제 모듈을 백엔드에만 추가하면 실패하고, 모의 결제는 프론트에 적을 모듈로 보지 않는다")
        fun checkKaslModules_commerceBackendOnly_fails() {
            // Given
            createSite(
                buildScript =
                    "dependencies {\n    implementation(\"dev.isaacwell.kasl:kasl-commerce\")\n" +
                        "    testAndDevelopmentOnly(\"dev.isaacwell.kasl:kasl-commerce-mock\")\n}",
            )
            createSiteTs("")

            // When
            val missing = runner(":backend:checkKaslModules").buildAndFail()
            createSiteTs("commerce()")
            val same = runner(":backend:checkKaslModules").build()

            // Then
            assertThat(missing.output).contains("commerce: backend/build.gradle.kts에 kasl-commerce 의존성이 있는데 site.ts의 modules에 commerce()가 없습니다")
            assertThat(outcome(same, ":backend:checkKaslModules")).isEqualTo(TaskOutcome.SUCCESS)
        }

        @Test
        @DisplayName("백엔드에만 있는 모듈을 알리고 실패한다")
        fun checkKaslModules_backendOnly_fails() {
            // Given
            createSite(buildScript = "dependencies {\n    implementation(\"dev.isaacwell.kasl:kasl-board\")\n}")
            createSiteTs("")

            // When
            val result = runner(":backend:checkKaslModules").buildAndFail()

            // Then
            assertThat(result.output).contains("board: backend/build.gradle.kts에 kasl-board 의존성이 있는데 site.ts의 modules에 board()가 없습니다")
        }

        @Test
        @DisplayName("회원 모듈이 데려오는 신고 모듈이 site.ts에 없으면 알리고 실패한다")
        fun checkKaslModules_impliedModerationMissing_fails() {
            // Given
            createSite(buildScript = "dependencies {\n    implementation(\"dev.isaacwell.kasl:kasl-member\")\n}")
            createSiteTs("member()")

            // When
            val result = runner(":backend:checkKaslModules").buildAndFail()

            // Then
            assertThat(result.output).contains(
                "moderation: kasl-member나 kasl-comment가 kasl-moderation 모듈을 데려오는데 site.ts의 modules에 moderation()가 없습니다",
            )
        }

        @Test
        @DisplayName("회원 모듈과 신고 모듈을 site.ts에 함께 넣으면 빌드 파일에 kasl-moderation을 적지 않아도 통과한다")
        fun checkKaslModules_impliedModerationPresent_succeeds() {
            // Given
            createSite(buildScript = "dependencies {\n    implementation(\"dev.isaacwell.kasl:kasl-member\")\n}")
            createSiteTs("moderation(), member()")

            // When
            val result = runner(":backend:checkKaslModules").build()

            // Then
            assertThat(outcome(result, ":backend:checkKaslModules")).isEqualTo(TaskOutcome.SUCCESS)
        }

        @Test
        @DisplayName("프론트에만 있는 모듈을 알리고 실패한다")
        fun checkKaslModules_frontendOnly_fails() {
            // Given
            createSite()
            createSiteTs("board(), member()")

            // When
            val result = runner(":backend:checkKaslModules").buildAndFail()

            // Then
            assertThat(result.output).contains(
                "board: site.ts의 modules에 board()가 있는데",
                "member: site.ts의 modules에 member()가 있는데",
            )
        }

        @Test
        @DisplayName("site.ts가 없으면 건너뛰었다고 알린다")
        fun checkKaslModules_noSiteTs_reportsSkip() {
            // Given
            createSite()

            // When
            val result = runner(":backend:checkKaslModules").build()

            // Then
            assertThat(result.output).contains("SKIPPED: 프론트의 src/site.ts가 없어")
        }
    }

    @Nested
    @DisplayName("checkKaslGradleVersion 테스트")
    inner class CheckKaslGradleVersionTest {
        @Test
        @DisplayName("이 빌드의 Gradle이 최소 버전 이상이면 통과한다")
        fun checkKaslGradleVersion_currentGradle_succeeds() {
            // Given
            createSite()

            // When
            val result = runner(":backend:checkKaslGradleVersion").build()

            // Then
            assertThat(outcome(result, ":backend:checkKaslGradleVersion")).isEqualTo(TaskOutcome.SUCCESS)
        }
    }

    @Nested
    @DisplayName("checkKaslManagedFiles 테스트")
    inner class CheckKaslManagedFilesTest {
        @Test
        @DisplayName("kasl-devtools의 upgrade --check를 사이트 루트에서 부르고, 같으면(0) 통과한다")
        fun checkKaslManagedFiles_same_succeeds() {
            // Given
            devtoolsMain = "System.exit(0);"
            createSite()

            // When
            val result = runner(":backend:checkKaslManagedFiles").build()

            // Then
            assertThat(outcome(result, ":backend:checkKaslManagedFiles")).isEqualTo(TaskOutcome.SUCCESS)
            assertThat(File(dir, "args.txt")).hasContent("upgrade --check\n${dir.absolutePath}")
        }

        @Test
        @DisplayName("KASL이 관리하는 파일이 다르면(1) 실패하고 ./kasl upgrade를 알린다")
        fun checkKaslManagedFiles_filesDiffer_fails() {
            // Given
            devtoolsMain = "System.err.println(\"다른 파일: renovate.json\"); System.exit(1);"
            createSite()

            // When
            val result = runner(":backend:checkKaslManagedFiles").buildAndFail()

            // Then
            assertThat(result.output).contains("다른 파일: renovate.json", "./kasl upgrade로 맞추세요")
        }

        @Test
        @DisplayName("하위 JVM이 표준 출력·오류를 UTF-8로 쓰게 한다: Windows에서 MS949로 쓰면 한글 문구를 읽지 못한다")
        fun checkKaslManagedFiles_childJvm_writesUtf8() {
            // Given
            File(dir, "probe.gradle.kts").writeText(
                "tasks.named<JavaExec>(\"checkKaslManagedFiles\") {\n" +
                    "    val jvm = allJvmArgs\n" +
                    "    doFirst { println(\"jvm: \" + jvm) }\n}\n",
            )
            createSite(buildScript = "apply(from = \"../probe.gradle.kts\")")

            // When
            val result = runner(":backend:checkKaslManagedFiles").build()

            // Then
            assertThat(result.output).contains("-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8")
        }

        @Test
        @DisplayName("다른 종료 코드면 실패한다")
        fun checkKaslManagedFiles_otherExitCode_fails() {
            // Given
            devtoolsMain = "System.exit(3);"
            createSite()

            // When
            val result = runner(":backend:checkKaslManagedFiles").buildAndFail()

            // Then
            assertThat(result.output).contains("종료 코드 3")
        }
    }

    @Nested
    @DisplayName("check 테스트")
    inner class CheckTest {
        @Test
        @DisplayName("check가 KASL 버전·모듈·Gradle 버전·KASL이 관리하는 파일 검사를 함께 돌린다")
        fun check_dryRun_includesKaslChecks() {
            // Given
            createSite()

            // When
            val result = runner(":backend:check", "--dry-run").build()

            // Then
            assertThat(result.output).contains(
                ":backend:checkKaslNpmVersions",
                ":backend:checkKaslModules",
                ":backend:checkKaslGradleVersion",
                ":backend:checkKaslManagedFiles",
                ":backend:generateKaslSiteTests",
                ":backend:checkKaslLicenses",
            )
        }
    }

    @Nested
    @DisplayName("SBOM·라이선스 검사·고지 파일 테스트")
    inner class ThirdPartyTest {
        private fun license(
            name: String,
            url: String = "",
        ) = "<licenses><license><name>$name</name><url>$url</url></license></licenses>"

        private fun jarText(
            backend: File,
            entry: String,
        ): String? =
            ZipFile(File(backend, "build/libs/backend.jar")).use { jar ->
                jar.getEntry(entry)?.let { jar.getInputStream(it).readBytes().toString(Charsets.UTF_8) }
            }

        @Test
        @DisplayName("GPL 라이브러리가 끌려 들어오면 라이선스 검사가 그 이름과 함께 실패하고 jar를 만들지 않는다")
        fun checkKaslLicenses_gplTransitive_fails() {
            // Given
            createSite(buildScript = "dependencies {\n    implementation(\"org.example:carrier:0.0.0\")\n}")
            createThirdParty("org.example", "copyleft", license("GNU General Public License v3.0", "https://www.gnu.org/licenses/gpl-3.0.txt"))
            createThirdParty(
                "org.example",
                "carrier",
                license("The Apache Software License, Version 2.0") +
                    "<dependencies><dependency><groupId>org.example</groupId><artifactId>copyleft</artifactId>" +
                    "<version>0.0.0</version></dependency></dependencies>",
            )

            // When
            val result = runner(":backend:bootJar").buildAndFail()

            // Then
            assertThat(result.output)
                .contains("허용 라이선스 목록에 없는 의존성이 있습니다")
                .contains("org.example:copyleft:0.0.0 — GNU General Public License v3.0")
                .doesNotContain("org.example:carrier:0.0.0 —")
            assertThat(File(dir, "backend/build/libs/backend.jar")).doesNotExist()
        }

        @Test
        @DisplayName("라이선스 정보가 없는 라이브러리는 모름으로 실패하고, 사유를 적은 예외는 통과해 결과에 사유가 남는다")
        fun checkKaslLicenses_unknownThenAllowed_passesWithReason() {
            // Given
            val buildScript = "dependencies {\n    implementation(\"org.example:nolicense:0.0.0\")\n}\n"
            val backend = createSite(buildScript = buildScript)
            createThirdParty("org.example", "nolicense")
            val failed = runner(":backend:checkKaslLicenses").buildAndFail()
            File(backend, "build.gradle.kts").appendText(
                "kasl {\n    licenses {\n        allow(\"org.example:nolicense\", \"원 저작자에게 MIT로 받았다(메일 보관)\")\n    }\n}\n",
            )

            // When
            val result = runner(":backend:checkKaslLicenses").build()

            // Then
            assertThat(failed.output).contains("org.example:nolicense:0.0.0 — (라이선스 정보 없음) (모름)")
            assertThat(outcome(result, ":backend:checkKaslLicenses")).isEqualTo(TaskOutcome.SUCCESS)
            assertThat(File(backend, "build/kasl/licenses/backend.txt").readText())
                .contains("org.example:nolicense\t0.0.0\t(라이선스 정보 없음)\t예외(원 저작자에게 MIT로 받았다(메일 보관))")
        }

        @Test
        @DisplayName("이중 라이선스(EPL 또는 LGPL)는 허용된 쪽으로 통과한다")
        fun checkKaslLicenses_dualLicensed_passes() {
            // Given
            createSite(buildScript = "dependencies {\n    implementation(\"org.example:dual:0.0.0\")\n}")
            createThirdParty(
                "org.example",
                "dual",
                "<licenses><license><name>EPL 1.0</name></license><license><name>GNU Lesser General Public License</name></license></licenses>",
            )

            // When
            val result = runner(":backend:checkKaslLicenses").build()

            // Then
            assertThat(outcome(result, ":backend:checkKaslLicenses")).isEqualTo(TaskOutcome.SUCCESS)
        }

        @Test
        @DisplayName("실행 jar에 백엔드·프론트 SBOM, 고지 파일(구성 요소, 모듈의 third-party 자료, 원문), 릴리스 정보가 들어간다(META-INF는 jar 루트)")
        fun bootJar_mitLibrary_packsSbomNoticesAndReleaseInfo() {
            // Given
            val backend =
                createSite(
                    buildScript =
                        "kasl {\n    frontendBuild = false\n}\n" +
                            "dependencies {\n    implementation(\"org.example:data:0.0.0\")\n}",
                )
            createThirdParty("org.example", "data", license("MIT License", "https://opensource.org/licenses/MIT"))
            JarOutputStream(File(dir, "repo/org/example/data/0.0.0/data-0.0.0.jar").outputStream()).use { output ->
                output.putNextEntry(ZipEntry("META-INF/kasl/third-party/sample-list.txt"))
                output.write("테스트 목록\n출처: 퍼블릭 도메인입니다.\n\n라이선스 원문: https://example.org/LICENSE\n\nMIT License\n\nCopyright (c) 목록 저작자\n".toByteArray())
                output.closeEntry()
                output.putNextEntry(ZipEntry("META-INF/LICENSE.txt"))
                output.write("Copyright (c) 테스트 저작자\nPermission is hereby granted".toByteArray())
                output.closeEntry()
            }
            File(dir, "frontend/dist/client").mkdirs()
            File(dir, "frontend/dist/kasl-manifest.json").writeText("{}")
            File(dir, "frontend/dist/kasl-sbom.cdx.json").writeText("{\"bomFormat\":\"CycloneDX\",\"components\":[]}")
            File(dir, "frontend/dist/kasl-notices.json").writeText("{\"components\":[],\"dataSources\":[],\"texts\":[]}")

            // When
            runner(":backend:bootJar", "-Pkasl.release.tag=v1.2.3", "-Pkasl.release.commit=abc1234").build()

            // Then
            assertThat(jarText(backend, "META-INF/sbom/application.cdx.json"))
                .contains("\"bomFormat\": \"CycloneDX\"")
                .contains("\"name\": \"data\"")
            assertThat(jarText(backend, "BOOT-INF/classes/kasl-frontend/kasl-sbom.cdx.json")).contains("CycloneDX")
            assertThat(jarText(backend, "BOOT-INF/classes/kasl-frontend/kasl-notices.json")).contains("\"dataSources\"")
            assertThat(jarText(backend, "META-INF/THIRD-PARTY-NOTICES.txt"))
                .contains("org.example:data 0.0.0 — MIT\n")
                .contains("---- 테스트 목록 (org.example:data) ----")
                .contains("출처: 퍼블릭 도메인입니다.")
                .contains("Copyright (c) 목록 저작자")
                .contains("---- org.example:data 0.0.0 ----")
                .contains("Copyright (c) 테스트 저작자")
            assertThat(jarText(backend, "META-INF/kasl/third-party-notices.json"))
                .contains("\"name\": \"org.example:data\"")
                .contains("\"provider\": \"org.example:data\"")
                .contains("\"kind\": \"MIT\"")
                .contains("\"테스트 목록\"")
            assertThat(jarText(backend, "META-INF/kasl/release.properties"))
                .contains("kasl.version=$version")
                .contains("release.tag=v1.2.3")
                .contains("release.commit=abc1234")
        }
    }
}
