package dev.isaacwell.kasl.member;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.codeUnits;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaCodeUnit;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.domain.JavaType;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import dev.isaacwell.kasl.core.internal.Json;
import dev.isaacwell.kasl.test.KaslArchitectureRules;
import jakarta.persistence.Entity;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 회원 모듈의 경계 규칙(ArchUnit). 사이트가 쓰는 공개 API({@code dev.isaacwell.kasl.member})와 구현({@code …member.internal})의 경계, 코어 내부와의
 * 경계를 빌드가 검사한다.
 */
class MemberArchitectureTest {

    private static final String MODULE = "dev.isaacwell.kasl.member";

    private static final String SITE_ROLE = MODULE + ".testapp";

    private static JavaClasses importProduction() {
        JavaClasses classes = new ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages(MODULE);
        if (classes.isEmpty()) {
            throw new IllegalStateException("검사할 클래스를 찾지 못했습니다: " + MODULE);
        }
        return classes;
    }

    @Nested
    @DisplayName("모듈의 경계 테스트")
    class ModuleBoundaryTest {

        @Test
        @DisplayName("모듈은 요청 경로를 RequestPaths로만 읽는다(인코딩한 경로가 검사를 건너뛰지 않게)")
        void memberModule_rawRequestPath_isNotRead() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            KaslArchitectureRules.requestPathIsReadThroughRequestPaths(MODULE)
                    .check(classes);
        }

        @Test
        @DisplayName("회원 모듈은 올린 파일의 내용을 파일 영역에서만 읽는다: 멀티파트 파트를 FileUploads에 넘긴다")
        void production_multipartContent_isReadByFilesOnly() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            KaslArchitectureRules.multipartContentIsReadByFilesOnly(MODULE)
                    .check(classes);
        }

        @Test
        @DisplayName("회원 모듈은 본문 출력본(RenderedHtml)을 출력 코드에서만 만든다")
        void production_renderedHtml_isCreatedByRenderersOnly() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            KaslArchitectureRules.renderedHtmlIsCreatedByRenderersOnly("dev.isaacwell.kasl.member")
                    .check(classes);
        }

        @Test
        @DisplayName("회원 모듈은 악성프로그램 검사기를 파일 영역에서만 부른다")
        void production_malwareScan_isCalledByFilesOnly() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            KaslArchitectureRules.malwareScanIsCalledByFilesOnly(MODULE)
                    .check(classes);
        }

        @Test
        @DisplayName("회원 모듈의 공개 타입은 internal 패키지의 타입을 메서드와 필드로 드러내지 않는다")
        void production_publicTypes_doNotExposeInternals() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            KaslArchitectureRules.publicTypesDoNotExposeInternals(MODULE)
                    .check(classes);
        }

        @Test
        @DisplayName("회원 모듈은 코어의 internal 패키지를 쓰지 않는다(저장용 JSON 변환기 하나만 예외)")
        void memberModule_coreInternals_areNotUsed() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            noClasses().that()
                    .resideInAPackage(MODULE + "..")
                    .should()
                    .dependOnClassesThat(DescribedPredicate.describe("코어의 internal 패키지에 있습니다",
                            (JavaClass target) -> target.getPackageName()
                                    .startsWith("dev.isaacwell.kasl.")
                                    && target.getPackageName()
                                            .matches(".*\\.internal(\\..*)?")
                                    && !target.getPackageName()
                                            .startsWith(MODULE + ".")
                                    && !target.isEquivalentTo(Json.class)))
                    .as("회원 모듈은 코어의 internal 패키지를 쓰지 않습니다")
                    .check(classes);
        }

        @Test
        @DisplayName("사이트가 쓰는 공개 타입의 public·protected 메소드와 생성자는 인자·반환 타입으로 구현(internal) 타입을 드러내지 않는다(자동 구성은 예외)")
        void publicTypes_signatures_doNotExposeModuleInternals() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            // 공개 타입이 안에서 internal을 쓰는 것은 막지 않는다(직접 SQL은 internal의 저장소 클래스에만 두므로).
            // 사이트가 internal 타입을 손에 쥐게 되는 것, 곧 시그니처에 드러나는 것만 막는다
            codeUnits().that()
                    .areDeclaredInClassesThat()
                    .resideInAPackage(MODULE)
                    .and()
                    .areDeclaredInClassesThat()
                    .haveNameNotMatching(".*KaslMemberAutoConfiguration(\\$.*)?")
                    .and(DescribedPredicate.describe("public이거나 protected입니다",
                            (JavaCodeUnit unit) -> unit.getModifiers()
                                    .contains(JavaModifier.PUBLIC)
                                    || unit.getModifiers()
                                            .contains(JavaModifier.PROTECTED)))
                    .should(new ArchCondition<JavaCodeUnit>("인자·반환 타입에 회원 모듈의 internal 타입이 없습니다") {
                        @Override
                        public void check(JavaCodeUnit unit, ConditionEvents events) {
                            Set<JavaClass> involved = new HashSet<>(unit.getReturnType()
                                    .getAllInvolvedRawTypes());
                            for (JavaType parameter : unit.getParameterTypes()) {
                                involved.addAll(parameter.getAllInvolvedRawTypes());
                            }
                            for (JavaClass type : involved) {
                                if (type.getPackageName()
                                        .startsWith(MODULE + ".internal")) {
                                    events.add(SimpleConditionEvent.violated(unit,
                                            unit.getFullName() + "가 " + type.getName() + "를 드러냅니다"));
                                }
                            }
                        }
                    })
                    .as("회원 모듈의 공개 타입은 시그니처로 internal 타입을 드러내지 않습니다")
                    .check(classes);
        }

        @Test
        @DisplayName("사이트가 쓰는 공개 타입은 구현(internal) 타입을 상속하거나 구현하지 않는다")
        void publicTypes_supertypes_areNotModuleInternals() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            noClasses().that()
                    .resideInAPackage(MODULE)
                    .should()
                    .beAssignableTo(DescribedPredicate.describe("회원 모듈의 internal 패키지에 있습니다",
                            (JavaClass target) -> target.getPackageName()
                                    .startsWith(MODULE + ".internal")))
                    .as("회원 모듈의 공개 타입은 internal 타입을 상속하거나 구현하지 않습니다")
                    .check(classes);
        }

        @Test
        @DisplayName("회원 모듈의 테이블은 JPA 엔티티로 만들지 않는다(JdbcClient로 쓴다)")
        void memberModule_jpaEntities_areNotDeclared() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            noClasses().that()
                    .resideInAPackage(MODULE + "..")
                    .should()
                    .beAnnotatedWith(Entity.class)
                    .as("회원 모듈은 JPA 엔티티를 두지 않습니다")
                    .check(classes);
        }
    }

    @Nested
    @DisplayName("2단계 로그인의 표 테스트")
    class TwoStepTicketTest {

        @Test
        @DisplayName("두 번째 확인을 기다리는 표는 두 번째 확인을 처리하는 코드만 읽는다(다른 회원 주소가 로그인으로 보지 않게)")
        void ticket_isReadByTwoStepsOnly() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            noClasses().that()
                    .doNotHaveFullyQualifiedName(MODULE + ".internal.MemberTwoSteps")
                    .and()
                    .doNotHaveFullyQualifiedName(MODULE + ".internal.MemberTwoStepAccess")
                    .should()
                    .callMethodWhere(DescribedPredicate.describe("두 번째 확인을 기다리는 표를 읽습니다",
                            call -> call.getTargetOwner()
                                    .getName()
                                    .equals(MODULE + ".internal.MemberTwoStepAccess")
                                    && Set.of("require", "peek")
                                            .contains(call.getName())))
                    .as("두 번째 확인을 기다리는 표는 MemberTwoSteps만 읽습니다")
                    .check(classes);
        }
    }

    @Nested
    @DisplayName("사이트 역할 코드의 경계 테스트")
    class SiteRoleBoundaryTest {

        @Test
        @DisplayName("사이트 역할을 하는 테스트용 앱은 코어와 회원 모듈의 internal 패키지 없이 연결 지점을 쓴다")
        void siteRoleCode_internals_areNotUsed() {
            // Given
            JavaClasses classes = new ClassFileImporter().importPackages(SITE_ROLE);

            // When, Then
            KaslArchitectureRules.siteDoesNotUseCoreInternals(SITE_ROLE)
                    .allowEmptyShould(false)
                    .check(classes);
        }
    }
}
