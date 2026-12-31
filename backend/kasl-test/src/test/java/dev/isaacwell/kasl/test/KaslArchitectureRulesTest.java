package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import dev.isaacwell.kasl.test.archfixture.alpha.DelegatingScanner;
import dev.isaacwell.kasl.test.archfixture.alpha.UsesInjectedDataSource;
import dev.isaacwell.kasl.test.archfixture.alpha.UsesModuleApi;
import dev.isaacwell.kasl.test.archfixture.alpha.UsesServiceImplementations;
import dev.isaacwell.kasl.test.sharedfixture.SiteDates;
import dev.isaacwell.kasl.test.sharedfixture.event.Event;
import dev.isaacwell.kasl.test.sharedfixture.jobs.LockedJobs;
import dev.isaacwell.kasl.test.sharedfixture.leaky.ReferencesFeature;
import dev.isaacwell.kasl.test.sharedfixture.notice.Notice;
import dev.isaacwell.kasl.test.sharedfixture.shared.PhoneNumbers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 경계 규칙({@link KaslArchitectureRules})이 위반을 실제로 잡는지 본다. 규칙을 어긴 견본 패키지({@code archfixture})에 규칙을 건다.
 */
class KaslArchitectureRulesTest {

    private static final String FIXTURE = "dev.isaacwell.kasl.test.archfixture";

    private static final String SHARED_FIXTURE = "dev.isaacwell.kasl.test.sharedfixture";

    private static JavaClasses importFixture() {
        return new ClassFileImporter().importPackages(FIXTURE);
    }

    @Nested
    @DisplayName("siteDoesNotUseCoreInternals 테스트")
    class SiteDoesNotUseCoreInternalsTest {

        @Test
        @DisplayName("코어의 internal 패키지를 쓰는 사이트 코드를 잡는다")
        void check_siteUsingCoreInternals_fails() {
            // Given
            JavaClasses classes = importFixture();

            // When, Then
            assertThatThrownBy(() -> KaslArchitectureRules.siteDoesNotUseCoreInternals(FIXTURE)
                    .check(classes)).isInstanceOf(AssertionError.class)
                    .hasMessageContaining("UsesCoreInternals");
        }

        @Test
        @DisplayName("서비스의 코어 전용 구현을 쓰는 사이트 코드를 잡고, 사이트용 인터페이스는 두어 둔다")
        void check_siteUsingServiceImplementations_reportsImplementationsOnly() {
            // Given
            JavaClasses classes = new ClassFileImporter().importClasses(UsesServiceImplementations.class);

            // When, Then
            assertThatThrownBy(() -> KaslArchitectureRules.siteDoesNotUseCoreInternals(FIXTURE)
                    .check(classes)).isInstanceOf(AssertionError.class)
                    .hasMessageContaining("FormSubmissionService")
                    .hasMessageContaining("ExposureService")
                    .hasMessageNotContaining(".allowed");
        }
    }

    @Nested
    @DisplayName("siteDoesNotUseAutoConfiguration 테스트")
    class SiteDoesNotUseAutoConfigurationTest {

        @Test
        @DisplayName("KaslProperties를 주입받는 사이트 코드를 잡고, 위반 메시지에 대신 쓸 것을 적는다")
        void check_siteInjectingKaslProperties_fails() {
            // Given
            JavaClasses classes = importFixture();

            // When, Then
            assertThatThrownBy(() -> KaslArchitectureRules.siteDoesNotUseAutoConfiguration(FIXTURE)
                    .check(classes)).isInstanceOf(AssertionError.class)
                    .hasMessageContaining("InjectsKaslProperties")
                    .hasMessageContaining("@ConfigurationProperties");
        }
    }

    @Nested
    @DisplayName("siteDoesNotUseModuleApi 테스트")
    class SiteDoesNotUseModuleApiTest {

        @Test
        @DisplayName("@ModuleApi 타입, 그 안의 중첩 타입, @ModuleApi 애너테이션과 메서드를 쓰는 사이트 코드를 잡고, 표시가 없는 타입은 두어 둔다")
        void check_siteUsingModuleApi_reportsMarkedTypesOnly() {
            // Given
            JavaClasses classes = new ClassFileImporter().importClasses(UsesModuleApi.class);

            // When, Then
            assertThatThrownBy(() -> KaslArchitectureRules.siteDoesNotUseModuleApi(FIXTURE)
                    .check(classes)).isInstanceOf(AssertionError.class)
                    .hasMessageContaining("TypeNames")
                    .hasMessageContaining("PolicyViews$")
                    .hasMessageContaining("SuperAdminOnly")
                    .hasMessageContaining("DataSubjectKind.consents()")
                    .hasMessageContaining("레시피(docs/recipes)")
                    .hasMessageNotContaining("PageResponse");
        }

        @Test
        @DisplayName("서비스의 모듈용 구현을 쓰는 사이트 코드를 잡고, 사이트용 인터페이스는 두어 둔다")
        void check_siteUsingServiceImplementations_reportsImplementationsOnly() {
            // Given
            JavaClasses classes = new ClassFileImporter().importClasses(UsesServiceImplementations.class);

            // When, Then
            assertThatThrownBy(() -> KaslArchitectureRules.siteDoesNotUseModuleApi(FIXTURE)
                    .check(classes)).isInstanceOf(AssertionError.class)
                    .hasMessageContaining("TrashOperations")
                    .hasMessageContaining("RetentionHoldOperations")
                    .hasMessageContaining("StoredFileOperations")
                    .hasMessageNotContaining(".allowed");
        }
    }

    @Nested
    @DisplayName("publicTypesDoNotExposeInternals 테스트")
    class PublicTypesDoNotExposeInternalsTest {

        @Test
        @DisplayName("공개 메서드의 반환 타입과 record 구성 요소의 제네릭 인자에 든 내부 타입을 잡고, 패키지 공개 메서드와 생성자는 두어 둔다")
        void check_publicTypesExposingInternals_reportsOnlyExposedMembers() {
            // Given
            JavaClasses classes = importFixture();

            // When, Then
            assertThatThrownBy(() -> KaslArchitectureRules.publicTypesDoNotExposeInternals(FIXTURE)
                    .check(classes)).isInstanceOf(AssertionError.class)
                    .hasMessageContaining("ExposesInternals.texts()")
                    .hasMessageContaining("UsesCoreInternals.text()")
                    .hasMessageNotContaining("packageOnly")
                    .hasMessageNotContaining("<init>");
        }
    }

    @Nested
    @DisplayName("requestPathIsReadThroughRequestPaths 테스트")
    class RequestPathIsReadThroughRequestPathsTest {

        @Test
        @DisplayName("getRequestURI를 직접 불러 경로를 비교하는 코드를 잡는다")
        void check_classReadingRawRequestPath_fails() {
            // Given
            JavaClasses classes = importFixture();

            // When, Then
            assertThatThrownBy(() -> KaslArchitectureRules.requestPathIsReadThroughRequestPaths(FIXTURE)
                    .check(classes)).isInstanceOf(AssertionError.class)
                    .hasMessageContaining("ReadsRawRequestPath");
        }
    }

    @Nested
    @DisplayName("multipartContentIsReadByFilesOnly 테스트")
    class MultipartContentIsReadByFilesOnlyTest {

        @Test
        @DisplayName("올린 파일의 내용을 직접 읽는 코드를 잡고, 위반 메시지에 고치는 법을 적는다")
        void check_classReadingUploadedPart_fails() {
            // Given
            JavaClasses classes = importFixture();

            // When, Then
            assertThatThrownBy(() -> KaslArchitectureRules.multipartContentIsReadByFilesOnly(FIXTURE)
                    .check(classes)).isInstanceOf(AssertionError.class)
                    .hasMessageContaining("ReadsUploadedPart")
                    .hasMessageContaining("FileUploads.Upload.of");
        }
    }

    @Nested
    @DisplayName("malwareScanIsCalledByFilesOnly 테스트")
    class MalwareScanIsCalledByFilesOnlyTest {

        @Test
        @DisplayName("검사기를 직접 부르는 코드를 잡는다")
        void check_classCallingScanner_fails() {
            // Given
            JavaClasses classes = importFixture();

            // When, Then
            assertThatThrownBy(() -> KaslArchitectureRules.malwareScanIsCalledByFilesOnly(FIXTURE)
                    .check(classes)).isInstanceOf(AssertionError.class)
                    .hasMessageContaining("ScansUploadDirectly");
        }

        @Test
        @DisplayName("다른 검사기에 넘기는 검사기 구현은 잡지 않는다")
        void check_delegatingScanner_passes() {
            // Given
            JavaClasses classes = new ClassFileImporter().importClasses(DelegatingScanner.class);

            // When, Then
            KaslArchitectureRules.malwareScanIsCalledByFilesOnly(FIXTURE)
                    .check(classes);
        }
    }

    @Nested
    @DisplayName("siteStoresSanitizedBodiesOnly 테스트")
    class SiteStoresSanitizedBodiesOnlyTest {

        @Test
        @DisplayName("편집기가 보낸 HTML을 꺼내거나 저장본을 직접 만드는 사이트 코드를 잡는다")
        void check_siteReadingRawHtml_fails() {
            // Given
            JavaClasses classes = importFixture();

            // When, Then
            assertThatThrownBy(() -> KaslArchitectureRules.siteStoresSanitizedBodiesOnly(FIXTURE)
                    .check(classes)).isInstanceOf(AssertionError.class)
                    .hasMessageContaining("BodyRequest.html()")
                    .hasMessageContaining("SavedBody.<init>");
        }

        @Test
        @DisplayName("출력본을 직접 만드는 사이트 코드를 호출과 메서드 참조 모두 잡는다")
        void check_siteWrappingRawHtml_fails() {
            // Given
            JavaClasses classes = importFixture();

            // When, Then
            assertThatThrownBy(() -> KaslArchitectureRules.siteStoresSanitizedBodiesOnly(FIXTURE)
                    .check(classes)).isInstanceOf(AssertionError.class)
                    .hasMessageContaining("WrapsRawHtml.firstHtml")
                    .hasMessageContaining("WrapsRawHtml.response")
                    .hasMessageContaining("StoresRawBody.read");
        }
    }

    @Nested
    @DisplayName("renderedHtmlIsCreatedByRenderersOnly 테스트")
    class RenderedHtmlIsCreatedByRenderersOnlyTest {

        @Test
        @DisplayName("출력 코드가 아닌 클래스가 출력본을 만들면 잡고, 메시지에 고치는 법을 적는다")
        void check_otherClassWrappingHtml_fails() {
            // Given
            JavaClasses classes = importFixture();

            // When, Then
            assertThatThrownBy(() -> KaslArchitectureRules.renderedHtmlIsCreatedByRenderersOnly(FIXTURE)
                    .check(classes)).isInstanceOf(AssertionError.class)
                    .hasMessageContaining("WrapsRawHtml.firstHtml")
                    .hasMessageContaining("WrapsRawHtml.response")
                    .hasMessageContaining("HtmlBodies.render");
        }
    }

    @Nested
    @DisplayName("siteDoesNotUseSpringCache 테스트")
    class SiteDoesNotUseSpringCacheTest {

        @Test
        @DisplayName("@Cacheable을 붙인 사이트 코드를 잡고, 위반 메시지에 이유와 고치는 법을 적는다")
        void check_siteUsingCacheable_fails() {
            // Given
            JavaClasses classes = importFixture();

            // When, Then
            assertThatThrownBy(() -> KaslArchitectureRules.siteDoesNotUseSpringCache(FIXTURE)
                    .check(classes)).isInstanceOf(AssertionError.class)
                    .hasMessageContaining("CachesMembersOnlyPosts")
                    .hasMessageContaining("코어가 막지 못하기 때문입니다");
        }
    }

    @Nested
    @DisplayName("siteDoesNotCreateDataSources 테스트")
    class SiteDoesNotCreateDataSourcesTest {

        @Test
        @DisplayName("데이터 소스를 직접 만들거나 DriverManager로 연결하는 사이트 코드를 잡는다")
        void check_siteCreatingDataSource_fails() {
            // Given
            JavaClasses classes = importFixture();

            // When, Then
            assertThatThrownBy(() -> KaslArchitectureRules.siteDoesNotCreateDataSources(FIXTURE)
                    .check(classes)).isInstanceOf(AssertionError.class)
                    .hasMessageContaining("CreatesDataSource")
                    .hasMessageContaining("DriverManager");
        }

        @Test
        @DisplayName("주입받은 DataSource를 쓰는 코드는 잡지 않는다")
        void check_injectedDataSourceOnly_passes() {
            // Given
            JavaClasses classes = new ClassFileImporter().importClasses(UsesInjectedDataSource.class);

            // When, Then
            KaslArchitectureRules.siteDoesNotCreateDataSources(FIXTURE)
                    .check(classes);
        }
    }

    @Nested
    @DisplayName("featuresDoNotDependOnEachOther 테스트")
    class FeaturesDoNotDependOnEachOtherTest {

        @Test
        @DisplayName("다른 기능의 패키지를 참조하는 기능을 잡는다")
        void check_featureReferencingAnotherFeature_fails() {
            // Given
            JavaClasses classes = importFixture();

            // When, Then
            assertThatThrownBy(() -> KaslArchitectureRules.featuresDoNotDependOnEachOther(FIXTURE)
                    .check(classes)).isInstanceOf(AssertionError.class);
        }

        @Test
        @DisplayName("사이트 최상위 패키지에 직접 둔 클래스는 모든 기능이 참조할 수 있다")
        void check_featureReferencingRootPackage_passes() {
            // Given
            JavaClasses classes = new ClassFileImporter().importClasses(SiteDates.class, Event.class);

            // When, Then
            assertThatCode(() -> KaslArchitectureRules.featuresDoNotDependOnEachOther(SHARED_FIXTURE)
                    .check(classes)).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("공용 패키지를 정하지 않으면 하위 패키지의 참조를 잡고, 둘 곳을 알린다")
        void check_sharedPackageNotDeclared_failsWithGuide() {
            // Given
            JavaClasses classes = new ClassFileImporter().importPackagesOf(PhoneNumbers.class, Notice.class)
                    .that(DescribedPredicate.not(JavaClass.Predicates.resideInAPackage(SHARED_FIXTURE + ".leaky..")));

            // When, Then
            assertThatThrownBy(() -> KaslArchitectureRules.featuresDoNotDependOnEachOther(SHARED_FIXTURE)
                    .check(classes)).isInstanceOf(AssertionError.class)
                    .hasMessageContaining("최상위 패키지(" + SHARED_FIXTURE + ")에 직접 두거나")
                    .hasMessageContaining("sharedPackage()");
        }

        @Test
        @DisplayName("공용 패키지로 정한 하위 패키지는 모든 기능이 참조할 수 있다")
        void check_sharedPackageDeclared_passes() {
            // Given
            JavaClasses classes = new ClassFileImporter().importPackagesOf(PhoneNumbers.class, Notice.class)
                    .that(DescribedPredicate.not(JavaClass.Predicates.resideInAPackage(SHARED_FIXTURE + ".leaky..")));

            // When, Then
            assertThatCode(() -> KaslArchitectureRules.featuresDoNotDependOnEachOther(SHARED_FIXTURE, "shared")
                    .check(classes)).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("공용 패키지가 기능을 참조하는 것은 공용 패키지로 정해도 잡는다")
        void check_sharedPackageReferencingFeature_fails() {
            // Given
            JavaClasses classes = new ClassFileImporter().importPackagesOf(ReferencesFeature.class, Notice.class);

            // When, Then
            assertThatThrownBy(() -> KaslArchitectureRules.featuresDoNotDependOnEachOther(SHARED_FIXTURE, "leaky")
                    .check(classes)).isInstanceOf(AssertionError.class)
                    .hasMessageContaining("ReferencesFeature");
        }

        @ParameterizedTest
        @DisplayName("공용 패키지는 최상위 패키지 바로 아래의 이름 하나만 받는다")
        @ValueSource(strings = {"", "..", "shared.dates", "dev.isaacwell.kasl.test.sharedfixture.shared"})
        void rule_sharedPackageNotSingleName_isRejected(String sharedPackage) {
            // Given & When & Then
            assertThatThrownBy(() -> KaslArchitectureRules.featuresDoNotDependOnEachOther(SHARED_FIXTURE,
                    sharedPackage)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("lockedJobsDoNotReturnPrimitives 테스트")
    class LockedJobsDoNotReturnPrimitivesTest {

        @Test
        @DisplayName("잠금을 붙이고 기본형을 반환하는 메소드만 잡는다")
        void check_lockedJobReturningInt_reportsOnlyThatMethod() {
            // Given
            JavaClasses classes = new ClassFileImporter().importPackagesOf(LockedJobs.class);

            // When, Then
            assertThatThrownBy(() -> KaslArchitectureRules.lockedJobsDoNotReturnPrimitives(SHARED_FIXTURE)
                    .check(classes)).isInstanceOf(AssertionError.class)
                    .hasMessageContaining("(1 times)")
                    .hasMessageContaining("runCount");
        }
    }

    @Nested
    @DisplayName("siteDeclaresMenuPermissionsOnly 테스트")
    class SiteDeclaresMenuPermissionsOnlyTest {

        @Test
        @DisplayName("사이트 코드의 최고관리자 전용 선언을 잡는다")
        void check_siteUsingSuperAdminOnly_fails() {
            // Given
            JavaClasses classes = importFixture();

            // When, Then
            assertThatThrownBy(() -> KaslArchitectureRules.siteDeclaresMenuPermissionsOnly(FIXTURE)
                    .check(classes)).isInstanceOf(AssertionError.class)
                    .hasMessageContaining("superOnly");
        }
    }

    @Nested
    @DisplayName("trashableEntitiesHideDeletedRows 테스트")
    class TrashableEntitiesHideDeletedRowsTest {

        @Test
        @DisplayName("@SQLRestriction이 없는 휴지통 엔티티를 잡는다")
        void check_trashableEntityWithoutRestriction_fails() {
            // Given
            JavaClasses classes = importFixture();

            // When, Then
            assertThatThrownBy(() -> KaslArchitectureRules.trashableEntitiesHideDeletedRows(FIXTURE)
                    .check(classes)).isInstanceOf(AssertionError.class)
                    .hasMessageContaining("UnrestrictedTrashable");
        }
    }

    @Nested
    @DisplayName("publishableFeaturesInheritContractTest 테스트")
    class PublishableFeaturesInheritContractTestTest {

        @Test
        @DisplayName("계약 테스트가 없는 공개 상태 기능을 잡는다")
        void check_publishableFeatureWithoutContractTest_fails() {
            // Given
            JavaClasses classes = importFixture();

            // When, Then
            assertThatThrownBy(() -> KaslArchitectureRules.publishableFeaturesInheritContractTest(FIXTURE, classes)
                    .check(classes)).isInstanceOf(AssertionError.class)
                    .hasMessageContaining("UnrestrictedTrashable");
        }
    }
}
