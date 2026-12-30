package dev.isaacwell.kasl.infra;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;

import dev.isaacwell.kasl.devtools.KaslDevtools;
import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Dispatcher;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.devtools.release.ReleaseCommand;
import dev.isaacwell.kasl.devtools.release.ReleaseExtension;
import dev.isaacwell.kasl.infra.dbimage.PgauditDbImage;

/** 권장 인프라의 명령 제공자와 릴리스 확장이 ServiceLoader로 붙는지, ops 경로, 모듈의 경계. */
class InfraCommandsTest {

    @Nested
    @DisplayName("commands 테스트")
    class CommandsTest {

        @Test
        @DisplayName("진입점은 프레임워크 명령 뒤에 권장 인프라의 명령(이름 순)을 찾고 이름이 겹치지 않는다")
        void commands_serviceLoader_frameworkThenInfra() {
            // When
            List<Command> commands = KaslDevtools.commands();

            // Then
            assertThat(commands).extracting(Command::name)
                    .containsExactly("build", "build backend", "build frontend", "test unit", "test unit backend",
                            "test unit frontend", "format", "format backend", "format frontend", "test e2e",
                            "update dependency-locks", "update dependency-locks backend",
                            "update dependency-locks frontend", "start", "stop", "status", "restart", "reset", "dev",
                            "pull images", "build image", "check image", "check leaks", "check code", "check all",
                            "site init", "site customize",
                            "site conditions", "new feature", "extract samples", "upgrade", "release build",
                            "release scan",
                            "release verify",
                            "release load", "sbom find", "sbom scan", "ops prepare server", "ops add server",
                            "ops deploy",
                            "ops check site-conf",
                            "ops push secrets", "ops install server-tools");
            assertThat(new Dispatcher(KaslDevtools.PROGRAM, commands).commands()).hasSize(commands.size());
        }

        @Test
        @DisplayName("권장 인프라의 명령은 모두 ops 구역의 ops 경로이고 사용법은 ./kasl과 그 경로로 시작하며, 사이트 저장소에서만 쓴다")
        void commands_infra_opsPathsAndUsage() {
            // When
            List<Command> commands = new InfraCommands().commands();

            // Then
            assertThat(commands).allSatisfy(command -> {
                assertThat(command.name()).startsWith("ops ");
                assertThat(command.section()).isEqualTo(Section.OPS);
                assertThat(command.usage()).startsWith("사용법: ./kasl " + command.name() + " ");
                // KASL 저장소의 ./kasl-repo에는 ops가 없다: 생성한 사이트에서 테스트한다
                assertThat(command.workspaces()).containsExactly(Workspace.Kind.SITE);
            });
        }

        @Test
        @DisplayName("릴리스는 확장으로 pgaudit DB 이미지를 찾는다")
        void loadExtensions_serviceLoader_findsDbImage() {
            // When
            List<ReleaseExtension> extensions = ReleaseCommand.loadExtensions();

            // Then
            assertThat(extensions).hasSize(1)
                    .first()
                    .isInstanceOf(PgauditDbImage.class);
        }
    }

    @Nested
    @DisplayName("경계 테스트")
    class BoundaryTest {

        @Test
        @DisplayName("권장 인프라는 kasl-devtools의 core·release와 안내 글 도우미(newsite.text)에만 기대고 사이트 개발 명령(site)에는 기대지 않는다")
        void infra_dependsOnCoreAndReleaseOnly() {
            // Given
            JavaClasses imported = new ClassFileImporter().withImportOption(
                    ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                    .importPackages("dev.isaacwell.kasl.infra");

            // When, Then: com.sun.management는 ops push secrets가 보관소를 열기 전에 JVM 옵션(attach·core dump)을 보는 데만
            // 쓴다(MemoryGuard)
            classes().that()
                    .resideInAPackage("dev.isaacwell.kasl.infra..")
                    .should()
                    .onlyDependOnClassesThat()
                    .resideInAnyPackage("dev.isaacwell.kasl.infra..", "dev.isaacwell.kasl.devtools.core..",
                            "dev.isaacwell.kasl.devtools.release..", "dev.isaacwell.kasl.newsite.text..", "java..",
                            "org.jspecify..", "com.github.luben..",
                            "com.sun.management..")
                    .check(imported);
        }

        @Test
        @DisplayName("zstd-jni는 ZstdStreams만 쓴다: 네이티브 라이브러리를 OS의 임시 폴더에 풀지 않게 처음 쓰기 전에 폴더를 준다")
        void zstdJni_onlyThroughZstdStreams() {
            // Given
            JavaClasses imported = new ClassFileImporter().withImportOption(
                    ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                    .importPackages("dev.isaacwell.kasl.infra");

            // When, Then
            noClasses().that()
                    .doNotHaveFullyQualifiedName("dev.isaacwell.kasl.infra.deploy.ZstdStreams")
                    .should()
                    .dependOnClassesThat()
                    .resideInAPackage("com.github.luben..")
                    .check(imported);
        }
    }
}
