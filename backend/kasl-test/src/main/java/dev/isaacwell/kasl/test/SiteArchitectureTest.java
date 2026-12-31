package dev.isaacwell.kasl.test;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 사이트가 상속해 경계 규칙을 켜는 테스트 ({@link KaslArchitectureRules}).
 *
 * <pre>
 * class SiteRulesTest extends SiteArchitectureTest {
 * }
 * </pre>
 *
 * <p>
 * 검사할 패키지는 기본으로 이 테스트 클래스가 놓인 패키지(사이트의 맨 위 패키지)다. 그 아래의 패키지 하나하나를 기능으로 본다.
 */
public abstract class SiteArchitectureTest {

    /**
     * 사이트의 맨 위 패키지. 기본은 이 테스트 클래스의 패키지다.
     */
    protected String sitePackage() {
        return getClass().getPackageName();
    }

    /**
     * 모든 기능이 참조할 수 있는 공용 패키지. 사이트 최상위 패키지 바로 아래의 이름 하나이고 기본은 없음({@code null})이다.
     *
     * <p>
     * 여러 기능이 함께 사용하는 클래스는 최상위 패키지에 직접 두면 된다. 클래스가 많아 패키지를 나누려면 이 클래스를 상속한 테스트를 사이트의 테스트 소스에 두고 이름을 반환한다. 그러면 Gradle
     * 플러그인은 같은 테스트를 만들지 않는다.
     *
     * <pre>
     * class SiteRulesTest extends SiteArchitectureTest {
     *
     *     &#64;Override
     *     protected String sharedPackage() {
     *         return "shared";
     *     }
     * }
     * </pre>
     */
    protected @Nullable String sharedPackage() {
        return null;
    }

    private JavaClasses importSite() {
        JavaClasses classes = new ClassFileImporter().importPackages(sitePackage());
        if (classes.isEmpty()) {
            // 비었다면 검사가 아무것도 보지 않고 통과하는 것이다.
            throw new IllegalStateException("검사할 클래스를 찾지 못했습니다: " + sitePackage());
        }
        return classes;
    }

    @Test
    @DisplayName("사이트 코드는 코어의 internal 패키지를 쓰지 않는다")
    void siteCode_coreInternals_areNotUsed() {
        // Given
        JavaClasses classes = importSite();

        // When, Then
        KaslArchitectureRules.siteDoesNotUseCoreInternals(sitePackage())
                .check(classes);
    }

    @Test
    @DisplayName("사이트 코드는 코어의 자동 구성 패키지(KaslProperties 포함)를 쓰지 않는다")
    void siteCode_autoConfiguration_isNotUsed() {
        // Given
        JavaClasses classes = importSite();

        // When, Then
        KaslArchitectureRules.siteDoesNotUseAutoConfiguration(sitePackage())
                .check(classes);
    }

    @Test
    @DisplayName("사이트 코드는 KASL 모듈끼리만 쓰는 타입(@ModuleApi)을 쓰지 않는다")
    void siteCode_moduleApi_isNotUsed() {
        // Given
        JavaClasses classes = importSite();

        // When, Then
        KaslArchitectureRules.siteDoesNotUseModuleApi(sitePackage())
                .check(classes);
    }

    @Test
    @DisplayName("사이트 코드는 요청 경로를 RequestPaths로만 읽는다(인코딩한 경로가 검사를 건너뛰지 않게)")
    void siteCode_rawRequestPath_isNotRead() {
        // Given
        JavaClasses classes = importSite();

        // When, Then
        KaslArchitectureRules.requestPathIsReadThroughRequestPaths(sitePackage())
                .check(classes);
    }

    @Test
    @DisplayName("사이트 코드는 올린 파일의 내용을 직접 읽지 않는다: 멀티파트 파트를 FileUploads에 넘긴다(서버 백신이 막은 파일을 차단으로 가르게)")
    void siteCode_multipartContent_isNotRead() {
        // Given
        JavaClasses classes = importSite();

        // When, Then
        KaslArchitectureRules.multipartContentIsReadByFilesOnly(sitePackage())
                .check(classes);
    }

    @Test
    @DisplayName("사이트 코드는 악성프로그램 검사기를 직접 부르지 않는다: 업로드는 FileUploads가 검사한다")
    void siteCode_malwareScan_isNotCalled() {
        // Given
        JavaClasses classes = importSite();

        // When, Then
        KaslArchitectureRules.malwareScanIsCalledByFilesOnly(sitePackage())
                .check(classes);
    }

    @Test
    @DisplayName("사이트 코드는 AI SDK를 직접 쓰지 않는다(AI 호출은 게이트웨이 한 곳으로)")
    void siteCode_aiSdks_areNotUsed() {
        // Given
        JavaClasses classes = importSite();

        // When, Then
        KaslArchitectureRules.siteDoesNotUseAiSdks(sitePackage())
                .check(classes);
    }

    @Test
    @DisplayName("사이트 코드는 정화한 본문만 저장한다(편집기가 보낸 HTML을 직접 꺼내지 않는다)")
    void siteCode_rawBodyHtml_isNotRead() {
        // Given
        JavaClasses classes = importSite();

        // When, Then
        KaslArchitectureRules.siteStoresSanitizedBodiesOnly(sitePackage())
                .check(classes);
    }

    @Test
    @DisplayName("사이트 코드는 Spring Cache를 쓰지 않는다(회원 영역에서 캐시한 회원 전용 글이 공개 경로로 나가지 않게)")
    void siteCode_springCache_isNotUsed() {
        // Given
        JavaClasses classes = importSite();

        // When, Then
        KaslArchitectureRules.siteDoesNotUseSpringCache(sitePackage())
                .check(classes);
    }

    @Test
    @DisplayName("사이트 코드는 DataSource를 직접 만들지 않는다(코어가 감싼 데이터 소스만 회원 전용 글을 막는다)")
    void siteCode_ownDataSource_isNotCreated() {
        // Given
        JavaClasses classes = importSite();

        // When, Then
        KaslArchitectureRules.siteDoesNotCreateDataSources(sitePackage())
                .check(classes);
    }

    @Test
    @DisplayName("기능 패키지끼리 서로 참조하지 않는다")
    void featurePackages_eachOther_areNotReferenced() {
        // Given
        JavaClasses classes = importSite();

        // When, Then
        KaslArchitectureRules.featuresDoNotDependOnEachOther(sitePackage(), sharedPackage())
                .check(classes);
    }

    @Test
    @DisplayName("잠금을 붙인 예약 작업은 기본형을 반환하지 않는다(반환하면 작업이 한 번도 실행되지 않는다)")
    void siteScheduledJobs_locked_doNotReturnPrimitives() {
        // Given
        JavaClasses classes = importSite();

        // When, Then
        KaslArchitectureRules.lockedJobsDoNotReturnPrimitives(sitePackage())
                .check(classes);
    }

    @Test
    @DisplayName("사이트의 관리자 API는 @RequiresPermission만 쓴다")
    void siteAdminApis_permissionDeclarations_areMenuPermissionsOnly() {
        // Given
        JavaClasses classes = importSite();

        // When, Then
        KaslArchitectureRules.siteDeclaresMenuPermissionsOnly(sitePackage())
                .check(classes);
    }

    @Test
    @DisplayName("사이트의 컨트롤러 클래스에도 최고관리자 전용·로그인 전용 선언을 붙이지 않는다")
    void siteControllers_classLevelDeclarations_areMenuPermissionsOnly() {
        // Given
        JavaClasses classes = importSite();

        // When, Then
        KaslArchitectureRules.siteClassesDeclareMenuPermissionsOnly(sitePackage())
                .check(classes);
    }

    @Test
    @DisplayName("휴지통을 쓰는 엔티티에는 @SQLRestriction이 있다")
    void trashableEntities_deletedRows_areHidden() {
        // Given
        JavaClasses classes = importSite();

        // When, Then
        KaslArchitectureRules.trashableEntitiesHideDeletedRows(sitePackage())
                .check(classes);
    }

    @Test
    @DisplayName("공개 상태가 있는 기능은 계약 테스트를 상속한다")
    void publishableFeatures_contractTest_isInherited() {
        // Given
        JavaClasses classes = importSite();

        // When, Then
        KaslArchitectureRules.publishableFeaturesInheritContractTest(sitePackage(), classes)
                .check(classes);
    }
}
