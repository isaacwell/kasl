package dev.isaacwell.kasl.devtools;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;

/** 패키지의 경계: core는 아무 패키지에도, site와 release는 서로에게 기대지 않는다. 권장 인프라(dev.isaacwell.kasl.infra)에는 아무도 기대지 않는다. */
class ArchitectureTest {

    private static JavaClasses createClasses() {
        return new ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("dev.isaacwell.kasl.devtools");
    }

    @Test
    @DisplayName("core는 site·release에 기대지 않는다(따로 떼어 쓸 수 있다)")
    void core_dependsOnNoOtherBundle() {
        // Given
        JavaClasses classes = createClasses();

        // When, Then
        noClasses().that()
                .resideInAPackage("..devtools.core..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage("..devtools.site..", "..devtools.release..")
                .check(classes);
    }

    @Test
    @DisplayName("site와 release는 서로에게 기대지 않는다")
    void siteAndRelease_doNotDependOnEachOther() {
        // Given
        JavaClasses classes = createClasses();

        // When, Then
        noClasses().that()
                .resideInAPackage("..devtools.site..")
                .should()
                .dependOnClassesThat()
                .resideInAPackage("..devtools.release..")
                .check(classes);
        noClasses().that()
                .resideInAPackage("..devtools.release..")
                .should()
                .dependOnClassesThat()
                .resideInAPackage("..devtools.site..")
                .check(classes);
    }

    @Test
    @DisplayName("release는 core와 안내의 줄을 만드는 도우미(newsite.text), JDK에만 기댄다(더하는 이미지는 확장점으로 붙는다)")
    void release_dependsOnlyOnCore() {
        // Given
        JavaClasses classes = createClasses();

        // When, Then
        classes().that()
                .resideInAPackage("..devtools.release..")
                .should()
                .onlyDependOnClassesThat()
                .resideInAnyPackage("..devtools.release..", "..devtools.core..", "..newsite.text..", "java..",
                        "org.jspecify..")
                .check(classes);
    }

    @Test
    @DisplayName("어느 클래스도 권장 인프라(dev.isaacwell.kasl.infra)에 기대지 않는다")
    void all_doNotDependOnInfra() {
        // Given
        JavaClasses classes = createClasses();

        // When, Then
        noClasses().should()
                .dependOnClassesThat()
                .resideInAPackage("dev.isaacwell.kasl.infra..")
                .check(classes);
    }
}
