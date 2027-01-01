package dev.isaacwell.kasl.test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaConstructor;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import com.tngtech.archunit.library.dependencies.SliceRule;
import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.files.BodyRequest;
import dev.isaacwell.kasl.files.MalwareScanner;
import dev.isaacwell.kasl.files.SavedBody;
import dev.isaacwell.kasl.html.RenderedHtml;
import dev.isaacwell.kasl.publishing.Publishable;
import dev.isaacwell.kasl.security.AuthenticatedOnly;
import dev.isaacwell.kasl.security.RequestPaths;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import dev.isaacwell.kasl.trash.Trashable;
import jakarta.persistence.Entity;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.Part;
import java.sql.DriverManager;
import java.util.Set;
import java.util.stream.Stream;
import javax.lang.model.SourceVersion;
import javax.sql.DataSource;
import org.hibernate.annotations.SQLRestriction;
import org.jspecify.annotations.Nullable;
import org.springframework.context.annotation.Bean;
import org.springframework.web.multipart.MultipartFile;

/**
 * 사이트 코드의 경계 규칙(ArchUnit). 어기면 빌드가 실패한다 ({@code docs/recipes/README.md} "테스트").
 *
 * <p>
 * 사이트는 {@link SiteArchitectureTest}를 상속하면 아래 규칙이 모두 켜진다. 실행 중의 API 규칙(경로, 권한 선언)은 {@link KaslApiRules}와 앱의 시작 검사가 본다.
 */
public final class KaslArchitectureRules {

    /** 출력본({@code RenderedHtml})을 만드는 코어의 클래스. 모두 정화기를 거친 HTML이나 다른 출력본에서 만든다. */
    private static final Set<String> RENDERED_HTML_CREATORS = Set.of(
            "dev.isaacwell.kasl.files.internal.BodyHtmlRenderer",
            "dev.isaacwell.kasl.policy.internal.PolicyContents");

    /** 회원 모듈의 본문 요청. 회원 모듈은 선택이라 이름으로 가리킨다. */
    private static final String MEMBER_BODY_REQUEST = "dev.isaacwell.kasl.member.MemberBodyRequest";

    private static final String CORE_INTERNALS = "dev.isaacwell.kasl..internal..";

    /** 자동 구성과 설정 속성({@code KaslProperties}). KASL 모듈끼리만 쓴다. */
    private static final String AUTO_CONFIGURATION = "dev.isaacwell.kasl.autoconfigure..";

    /** AI 공급자의 공식 SDK와 범용 LLM 프레임워크의 패키지. */
    private static final String[] AI_SDKS = {"com.anthropic..", "com.openai..", "com.google.genai..",
            "com.azure.ai.openai..", "software.amazon.awssdk.services.bedrockruntime..", "org.springframework.ai..",
            "dev.langchain4j.."};

    /** AI 공급자 SDK를 쓸 수 있는 곳: 공급자 모듈(kasl-ai-anthropic, kasl-ai-openai)뿐이다. */
    private static final String[] AI_PROVIDER_MODULES = {"dev.isaacwell.kasl.ai.anthropic..",
            "dev.isaacwell.kasl.ai.openai.."};

    /** 캐시 API(Spring Cache, JSR-107). 캐시는 코어가 맡으므로 사이트 코드는 쓰지 않는다. */
    private static final String[] CACHE_APIS = {"org.springframework.cache..", "javax.cache..", "jakarta.cache.."};

    /** Spring Boot의 데이터 소스 만들기 도우미. */
    private static final String DATA_SOURCE_BUILDER = "org.springframework.boot.jdbc.DataSourceBuilder";

    /** 요청 경로를 풀기 전의 글자로 돌려주는 서블릿 메소드. 영역을 가르는 데 쓰면 인코딩한 경로가 검사를 건너뛴다. */
    private static final Set<String> RAW_PATH_METHODS = Set.of("getRequestURI", "getRequestURL", "getServletPath",
            "getPathInfo", "getPathTranslated");

    /** 올린 파일의 내용을 읽는 멀티파트 메소드 ({@code MultipartFile}, 서블릿 {@code Part}). */
    private static final Set<String> MULTIPART_CONTENT_METHODS = Set.of("getInputStream", "getBytes", "transferTo",
            "getResource", "write");

    /** 예약 작업의 잠금(ShedLock). 테스트 지원 모듈은 ShedLock에 의존하지 않으므로 이름으로 지정한다. */
    private static final String SCHEDULER_LOCK = "net.javacrumbs.shedlock.spring.annotation.SchedulerLock";

    /** 받은 업로드를 다루는 영역: 코어의 파일 영역(내부 포함). */
    private static final String FILES_AREA = "dev.isaacwell.kasl.files..";

    private KaslArchitectureRules() {
    }

    /**
     * 요청 경로는 {@link RequestPaths}로만 읽는다. 필터, 인터셉터, 처리기가 {@code request.getRequestURI()} 같은 서블릿 메소드를 직접 부르지 않는다: 그 값은
     * 퍼센트 인코딩을 풀기 전의 글자라서 {@code startsWith("/api/admin")}으로 영역을 가르면 {@code /%61pi/admin/…}이 검사를 건너뛴다. MVC와 Spring
     * Security는 푼 값으로 맞춘다. 코어, 선택 모듈, 사이트 코드에 모두 건다.
     */
    public static ArchRule requestPathIsReadThroughRequestPaths(String rootPackage) {
        return noClasses().that()
                .resideInAPackage(rootPackage + "..")
                .and()
                .doNotHaveFullyQualifiedName(RequestPaths.class.getName())
                .should()
                .callMethodWhere(DescribedPredicate.describe("요청 경로를 풀기 전의 글자로 돌려주는 HttpServletRequest의 메소드입니다",
                        (JavaMethodCall call) -> RAW_PATH_METHODS.contains(call.getName()) && call.getTargetOwner()
                                .isAssignableTo(HttpServletRequest.class)))
                .as("요청 경로는 RequestPaths로만 읽어야 합니다. getRequestURI 등을 직접 호출하지 마세요")
                .allowEmptyShould(true);
    }

    /**
     * 올린 파일(멀티파트 파트)의 내용은 코어의 파일 영역({@code dev.isaacwell.kasl.files})만 읽는다: {@code MultipartFile}의
     * {@code getInputStream}· {@code getBytes}·{@code transferTo}·{@code getResource}와 서블릿 {@code Part}의
     * {@code getInputStream}·{@code write}를 그 밖에서 부르지 않는다. 서버의 실시간 백신이 받아 둔 파트 파일을 막은 것을 가려 차단으로 답하는 판별이
     * {@code FileUploads}에 있다. 업로드는 {@code FileUploads.Upload.of(part,
     * …)}로 파트째 넘긴다. 코어, 선택 모듈, 사이트 코드에 모두 건다.
     */
    public static ArchRule multipartContentIsReadByFilesOnly(String rootPackage) {
        return noClasses().that()
                .resideInAPackage(rootPackage + "..")
                .and()
                .resideOutsideOfPackage(FILES_AREA)
                .should()
                .callMethodWhere(DescribedPredicate.describe("올린 파일의 내용을 읽는 MultipartFile·Part의 메소드입니다",
                        (JavaMethodCall call) -> MULTIPART_CONTENT_METHODS.contains(call.getName()) && (call
                                .getTargetOwner()
                                .isAssignableTo(MultipartFile.class)
                                || call.getTargetOwner()
                                        .isAssignableTo(Part.class))))
                .as("올린 파일의 내용은 FileUploads가 읽습니다. MultipartFile의 getInputStream·getBytes·transferTo·getResource를 직접 호출하지 말고 "
                        + "FileUploads.Upload.of(part, …)로 넘기세요. 서버 백신이 막은 파일을 차단으로 판별하는 처리가 FileUploads에 있습니다")
                .allowEmptyShould(true);
    }

    /**
     * 악성프로그램 검사({@link MalwareScanner#scan})는 코어의 파일 영역만 부른다(검사기 구현이 다른 검사기에 넘기는 것은 된다). 검사기에 넘긴 내용이 받은 내용과 같은지 맞추고, 서버
     * 백신이 막은 파일을 차단으로 가르고, 탐지를 감사 로그·운영 알림에 남기는 일이 {@code FileUploads}와 {@code ImageCopies}에 있다. 코어, 선택 모듈, 사이트 코드에 모두
     * 건다.
     */
    public static ArchRule malwareScanIsCalledByFilesOnly(String rootPackage) {
        return noClasses().that()
                .resideInAPackage(rootPackage + "..")
                .and()
                .resideOutsideOfPackage(FILES_AREA)
                .and()
                .areNotAssignableTo(MalwareScanner.class)
                .should()
                .callMethodWhere(DescribedPredicate.describe("MalwareScanner의 scan입니다",
                        (JavaMethodCall call) -> call.getName()
                                .equals("scan")
                                && call.getTargetOwner()
                                        .isAssignableTo(MalwareScanner.class)))
                .as("악성프로그램 검사는 코어의 파일 영역(FileUploads, ImageCopies)만 호출합니다. MalwareScanner.scan을 직접 호출하지 말고 파일은 FileUploads에 올리고 "
                        + "이미지 복사는 ImageCopies에 맡기세요. 검사 결과의 기록과 서버 백신의 판별을 그곳에서 합니다")
                .allowEmptyShould(true);
    }

    /**
     * 사이트 코드는 코어의 내부 패키지({@code dev.isaacwell.kasl.<영역>.internal})를 쓰지 않는다. 공개 API만 쓴다. 내부는 버전 사이에 예고 없이 바뀐다.
     */
    public static ArchRule siteDoesNotUseCoreInternals(String sitePackage) {
        return noClasses().that()
                .resideInAPackage(sitePackage + "..")
                .should()
                .dependOnClassesThat()
                .resideInAPackage(CORE_INTERNALS)
                .as("사이트 코드는 코어의 internal 패키지를 쓸 수 없습니다. 공개 패키지의 API를 쓰세요")
                .allowEmptyShould(true);
    }

    /**
     * 사이트 코드는 코어의 자동 구성 패키지({@code dev.isaacwell.kasl.autoconfigure})에 기대지 않는다. 설정 속성 {@code KaslProperties}의 record는
     * 설정 이름과 1:1이라, 사이트가 주입받아 쓰면 설정 이름이 바뀔 때마다 사이트가 컴파일되지 않는다. 자동 구성 클래스는 KASL 모듈끼리 순서를 정하느라 public이다.
     */
    public static ArchRule siteDoesNotUseAutoConfiguration(String sitePackage) {
        return noClasses().that()
                .resideInAPackage(sitePackage + "..")
                .should()
                .dependOnClassesThat()
                .resideInAPackage(AUTO_CONFIGURATION)
                .as("사이트 코드는 코어의 자동 구성 패키지(dev.isaacwell.kasl.autoconfigure)를 쓸 수 없습니다. 설정 이름과 함께 예고 없이 바뀌기 때문입니다. 사이트의 설정은 사이트의 "
                        + "@ConfigurationProperties record로 읽고, KASL 빈을 바꾸려면 그 타입의 빈을 두세요(docs/recipes/overrides.md)")
                .allowEmptyShould(true);
    }

    /**
     * 사이트 코드는 {@link ModuleApi}가 붙은 타입과 그 안의 중첩 타입에 기대지 않고, 그 표시가 붙은 메서드를 부르지 않는다. 그 타입과 메서드는 KASL 모듈끼리 쓰느라 public일 뿐이고
     * 버전 사이에 예고 없이 바뀐다.
     */
    public static ArchRule siteDoesNotUseModuleApi(String sitePackage) {
        return noClasses().that()
                .resideInAPackage(sitePackage + "..")
                .should()
                .dependOnClassesThat(DescribedPredicate.describe("KASL 모듈끼리만 쓰는 타입입니다(@ModuleApi)",
                        KaslArchitectureRules::isModuleApi))
                .orShould()
                .accessTargetWhere(DescribedPredicate.describe("KASL 모듈끼리만 쓰는 메서드입니다(@ModuleApi)",
                        access -> access.getTarget()
                                .isAnnotatedWith(ModuleApi.class)))
                .as("사이트 코드는 KASL 모듈끼리만 쓰는 타입과 메서드(@ModuleApi)를 쓸 수 없습니다. 버전 사이에 예고 없이 바뀌거나 없어지기 때문입니다. 레시피(docs/recipes)와 사이트 안내서"
                        + "(docs/site-guide)가 쓰라고 적은 것을 쓰고, 필요한 것이 없으면 KASL에 요청하세요")
                .allowEmptyShould(true);
    }

    /** 표시가 그 타입이나 감싼 타입에 붙어 있는지. */
    private static boolean isModuleApi(JavaClass type) {
        JavaClass component = type.getBaseComponentType();
        return component.isAnnotatedWith(ModuleApi.class) || component.getEnclosingClass()
                .map(KaslArchitectureRules::isModuleApi)
                .orElse(false);
    }

    /**
     * 공개 패키지의 public 타입은 public·protected 메서드의 반환·매개변수와 public 필드에(record 구성 요소와 제네릭 인자까지) KASL의 {@code internal} 타입을
     * 쓰지 않는다: 사이트가 쓸 수 없는 타입이 공개 API로 새어 나간다. 생성자(자동 구성이 부른다)와 자동 구성의 {@code @Bean} 메서드는 보지 않는다. 코어와 선택 모듈에 건다.
     */
    public static ArchRule publicTypesDoNotExposeInternals(String rootPackage) {
        return classes().that()
                .resideInAPackage(rootPackage + "..")
                .and()
                .resideOutsideOfPackage("..internal..")
                .should(notExposeInternals())
                .as("공개 타입의 메서드와 필드에 internal 패키지의 타입을 쓸 수 없습니다. 그 타입을 공개 패키지로 옮기거나 메서드를 패키지 공개로 좁히세요")
                .allowEmptyShould(true);
    }

    private static ArchCondition<JavaClass> notExposeInternals() {
        return new ArchCondition<>("internal 패키지의 타입을 드러내지 않습니다") {

            @Override
            public void check(JavaClass type, ConditionEvents events) {
                if (!isVisible(type)) {
                    return;
                }
                Stream.concat(type.getMethods()
                        .stream()
                        .filter(KaslArchitectureRules::isExposed),
                        type.getFields()
                                .stream()
                                .filter(field -> field.getModifiers()
                                        .contains(JavaModifier.PUBLIC)))
                        .forEach(member -> member.getAllInvolvedRawTypes()
                                .stream()
                                .map(JavaClass::getBaseComponentType)
                                .filter(JavaClass.Predicates.resideInAPackage(CORE_INTERNALS))
                                .map(JavaClass::getName)
                                .distinct()
                                .forEach(name -> events.add(SimpleConditionEvent.violated(member, member.getFullName()
                                        + "에 internal 타입이 드러납니다: " + name))));
            }
        };
    }

    /** 감싼 타입까지 모두 public인지. */
    private static boolean isVisible(JavaClass type) {
        return type.getModifiers()
                .contains(JavaModifier.PUBLIC)
                && type.getEnclosingClass()
                        .map(KaslArchitectureRules::isVisible)
                        .orElse(true);
    }

    /** 다른 패키지에서 부를 수 있는 메서드인지. 자동 구성의 빈 메서드와 컴파일러가 만든 메서드는 뺀다. */
    private static boolean isExposed(JavaMethod method) {
        Set<JavaModifier> modifiers = method.getModifiers();
        return (modifiers.contains(JavaModifier.PUBLIC) || modifiers.contains(JavaModifier.PROTECTED))
                && !modifiers.contains(JavaModifier.SYNTHETIC) && !method.isAnnotatedWith(Bean.class);
    }

    /**
     * 사이트 코드는 AI 공급자의 SDK와 범용 LLM 프레임워크를 직접 쓰지 않는다. AI 호출은 {@code kasl-ai}의 게이트웨이 한 곳으로만 나간다: 권한, 개인정보 처리, 한도, 기록을 한곳에서
     * 강제한다. AI 모듈을 쓰지 않는 사이트에서도 켜 둔다(몰래 붙인 SDK를 막는다).
     */
    public static ArchRule siteDoesNotUseAiSdks(String sitePackage) {
        return noClasses().that()
                .resideInAPackage(sitePackage + "..")
                .and()
                .resideOutsideOfPackages(AI_PROVIDER_MODULES)
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(AI_SDKS)
                .as("사이트 코드는 AI SDK를 직접 쓸 수 없습니다. AiGateway를 쓰세요")
                .allowEmptyShould(true);
    }

    /**
     * AI 공급자의 SDK는 공급자 모듈({@code kasl-ai-anthropic}, {@code kasl-ai-openai})만 쓴다. {@code kasl-ai}와 그 밖의 KASL 모듈은 공급자
     * 인터페이스까지만 안다.
     *
     * @param rootPackage
     *            검사할 패키지(예: {@code dev.isaacwell.kasl})
     */
    public static ArchRule onlyAiProviderModulesUseAiSdks(String rootPackage) {
        return noClasses().that()
                .resideInAPackage(rootPackage + "..")
                .and()
                .resideOutsideOfPackages(AI_PROVIDER_MODULES)
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(AI_SDKS)
                .as("AI 공급자 SDK는 공급자 모듈에서만 쓸 수 있습니다")
                .allowEmptyShould(true);
    }

    /**
     * 사이트 코드는 정화하지 않은 본문을 다루지 않는다: 편집기가 보낸 원래의 HTML({@code BodyRequest.html()}, {@code MemberBodyRequest.html()})을 꺼내지
     * 않고, 저장본({@code SavedBody})과 출력본({@code RenderedHtml})을 직접 만들지 않는다. 저장본은 관리자의 글이면 {@code HtmlBodies.save}, 회원의 글이면
     * 회원 모듈의 {@code MemberBodies.save}가 돌려준 것뿐이고, 출력본은 {@code HtmlBodies.render}·{@code renderPreview}와
     * {@code MemberBodies.render}가 돌려준 것뿐이다. 메서드 참조({@code RenderedHtml::ofSanitized})로 넘기는 것도 막는다.
     */
    public static ArchRule siteStoresSanitizedBodiesOnly(String sitePackage) {
        return noClasses().that()
                .resideInAPackage(sitePackage + "..")
                .should()
                .accessTargetWhere(DescribedPredicate.describe("정화하지 않은 HTML을 꺼내거나 저장본·출력본을 직접 만듭니다",
                        KaslArchitectureRules::handlesRawHtml))
                .as("사이트 코드는 편집기가 보낸 HTML을 직접 꺼내거나(BodyRequest.html(), MemberBodyRequest.html()) 저장본(SavedBody)과 출력본(RenderedHtml)을 직접 만들지 않습니다. "
                        + "정화하지 않은 HTML이 저장되거나 화면에 나가면 다른 사람의 브라우저에서 스크립트가 돌 수 있습니다. 관리자의 글은 HtmlBodies.save, 회원의 글은 "
                        + "MemberBodies.save에 요청의 본문을 그대로 넘기고 돌려받은 저장본을 적으세요. 화면에 낼 HTML은 사이트가 만든 것도 HtmlBodies.render(회원의 글은 "
                        + "MemberBodies.render)에 넘기고 돌려받은 출력본을 쓰세요")
                .allowEmptyShould(true);
    }

    private static boolean handlesRawHtml(JavaAccess<?> access) {
        JavaClass owner = access.getTargetOwner();
        String name = access.getName();
        if (name.equals("html")) {
            return owner.isEquivalentTo(BodyRequest.class) || owner.getName()
                    .equals(MEMBER_BODY_REQUEST);
        }
        if (name.equals(JavaConstructor.CONSTRUCTOR_NAME)) {
            return owner.isEquivalentTo(SavedBody.class);
        }
        return createsRenderedHtml(access);
    }

    /**
     * 출력본({@code RenderedHtml})은 정화한 노드로 HTML을 다시 짓는 코어의 출력 코드만 만든다. 표시만 하는 {@code RenderedHtml.ofSanitized}를 다른 곳에서
     * 부르면 정화하지 않은 글자가 출력본으로 둔갑한다. 새로 허용할 클래스는 이 목록({@code RENDERED_HTML_CREATORS})에 더하고, 그 클래스가 받은 글자를 정화하거나 이스케이프하는지
     * 검토한다. 코어와 선택 모듈에 건다(사이트는 {@link #siteStoresSanitizedBodiesOnly}).
     */
    public static ArchRule renderedHtmlIsCreatedByRenderersOnly(String rootPackage) {
        return noClasses().that()
                .resideInAPackage(rootPackage + "..")
                .and(DescribedPredicate.describe("출력본을 만드는 클래스가 아니고",
                        (JavaClass type) -> !RENDERED_HTML_CREATORS.contains(
                                type.getName())))
                .should()
                .accessTargetWhere(DescribedPredicate.describe("출력본(RenderedHtml)을 직접 만듭니다",
                        KaslArchitectureRules::createsRenderedHtml))
                .as("출력본(RenderedHtml)은 코어의 출력 코드만 만듭니다. RenderedHtml.ofSanitized는 정화하지 않고 표시만 하므로, HtmlBodies.render나 "
                        + "MemberBodies.render가 돌려준 값을 쓰세요")
                .allowEmptyShould(true);
    }

    private static boolean createsRenderedHtml(JavaAccess<?> access) {
        return access.getName()
                .equals("ofSanitized")
                && access.getTargetOwner()
                        .isEquivalentTo(RenderedHtml.class);
    }

    /**
     * 사이트 코드는 Spring Cache({@code @EnableCaching}, {@code @Cacheable}, {@code CacheManager} 등)를 쓰지 않는다. 공개 노출 범위 밖(회원
     * 영역, 관리자 API)에서 읽어 캐시한 회원 전용 글을 공개 경로가 그대로 내면 코어의 JDBC 층 검사는 그 읽기를 보지 못한다. 캐시는 코어가 맡는다(공개 응답의 HTTP 캐시, 첫
     * HTML·sitemap의 캐시).
     */
    public static ArchRule siteDoesNotUseSpringCache(String sitePackage) {
        return noClasses().that()
                .resideInAPackage(sitePackage + "..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(CACHE_APIS)
                .as("사이트 코드는 Spring Cache(@EnableCaching, @Cacheable 등)를 쓰지 않습니다. 회원 영역에서 캐시한 회원 전용 글이 공개 경로로 나가도 코어가 "
                        + "막지 못하기 때문입니다. 캐시 애너테이션을 지우고 DB에서 읽으세요. 느리면 조회 SQL·색인을 고치세요")
                .allowEmptyShould(true);
    }

    /**
     * 사이트 코드는 데이터 소스를 직접 만들지 않는다: {@code DataSource} 구현을 만들거나 상속하지 않고, {@code DataSourceBuilder}·{@code DriverManager}를
     * 쓰지 않는다. 코어가 앱의 데이터 소스 빈을 감싸 공개 노출 경로에서 회원 전용 글의 테이블을 읽는 SQL을 막으므로, 따로 만든 연결은 그 검사를 지나지 않는다. 주입받은
     * {@code DataSource}·{@code JdbcClient}를 쓴다.
     */
    public static ArchRule siteDoesNotCreateDataSources(String sitePackage) {
        return noClasses().that()
                .resideInAPackage(sitePackage + "..")
                .should()
                .dependOnClassesThat(DescribedPredicate.describe(
                        "데이터 소스를 직접 만드는 타입입니다(DataSource 구현, DataSourceBuilder, DriverManager)",
                        KaslArchitectureRules::createsDataSource))
                .orShould()
                .beAssignableTo(DataSource.class)
                .as("사이트 코드는 DataSource를 직접 만들지 않습니다(DataSource 구현·DataSourceBuilder·DriverManager). 코어가 감싼 앱의 데이터 소스만 "
                        + "공개 경로에서 회원 전용 글을 막기 때문입니다. 주입받은 DataSource·JdbcClient·리포지토리를 쓰세요")
                .allowEmptyShould(true);
    }

    private static boolean createsDataSource(JavaClass type) {
        if (type.isEquivalentTo(DriverManager.class) || type.getName()
                .equals(DATA_SOURCE_BUILDER)) {
            return true;
        }
        return type.isAssignableTo(DataSource.class) && !type.isEquivalentTo(DataSource.class);
    }

    /**
     * 기능 패키지끼리 서로 참조하지 않는다. {@link #featuresDoNotDependOnEachOther(String, String)}에서 공용 패키지를 정하지 않은 것과 같다.
     */
    public static ArchRule featuresDoNotDependOnEachOther(String sitePackage) {
        return featuresDoNotDependOnEachOther(sitePackage, null);
    }

    /**
     * 기능 패키지(사이트 최상위 패키지의 바로 아래 패키지)끼리 서로 참조하지 않는다. 기능을 제거할 때 패키지 하나만 삭제하면 되게 한다.
     *
     * <p>
     * 여러 기능이 함께 사용하는 코드를 둘 곳은 둘이다. 사이트 최상위 패키지에 직접 둔 클래스는 이 규칙의 대상이 아니고, 클래스가 많으면 하위 패키지 하나를 공용 패키지로 정한다. 공용 패키지도 기능을
     * 참조할 수는 없다. 허용하면 공용 패키지를 거쳐 기능끼리 다시 연결되기 때문이다.
     *
     * @param sitePackage
     *            사이트의 최상위 패키지
     * @param sharedPackage
     *            모든 기능이 참조할 수 있는 공용 패키지. 최상위 패키지 바로 아래의 이름 하나({@code "shared"}). 없으면 {@code null}
     * @throws IllegalArgumentException
     *             공용 패키지의 이름이 비었거나 패키지 이름 하나가 아닐 때
     */
    public static ArchRule featuresDoNotDependOnEachOther(String sitePackage, @Nullable String sharedPackage) {
        SliceRule rule = slices().matching(sitePackage + ".(*)..")
                .should()
                .notDependOnEachOther();
        String shared = "최상위 패키지(" + sitePackage + ")에 직접 두거나, SiteArchitectureTest의 sharedPackage()로 정한 공용 패키지";
        if (sharedPackage != null) {
            if (!SourceVersion.isIdentifier(sharedPackage)) {
                throw new IllegalArgumentException(
                        "공용 패키지는 사이트 최상위 패키지 바로 아래의 패키지 이름 하나로 지정합니다(예: shared): " + sharedPackage);
            }
            String sharedRoot = sitePackage + "." + sharedPackage;
            rule = rule.ignoreDependency(JavaClass.Predicates.resideInAPackage(sitePackage + ".."),
                    JavaClass.Predicates.resideInAPackage(sharedRoot + ".."));
            shared = "최상위 패키지(" + sitePackage + ")나 공용 패키지(" + sharedRoot + ")";
        }
        return rule.as("기능 패키지끼리 서로 참조할 수 없습니다. 함께 사용하는 코드는 사이트의 " + shared
                + "에 두세요. 공용 패키지도 기능 패키지를 참조할 수 없습니다")
                .allowEmptyShould(true);
    }

    /**
     * {@code @SchedulerLock}을 붙인 메소드는 기본형({@code int}, {@code boolean} 등)을 반환하지 않는다. ShedLock은 잠금을 얻지 못했을 때 반환할 값이 없어
     * 기본형을 반환하는 메소드를 호출하면 예외를 던지고, 작업은 한 번도 실행되지 않는다. 통합 테스트는 스케줄러와 잠금을 비활성화하므로 메소드를 직접 호출하는 테스트로는 드러나지 않는다. 객체를 반환하는
     * 메소드는 실행된다(잠금을 얻지 못하면 {@code null}이나 빈 {@code Optional}).
     */
    public static ArchRule lockedJobsDoNotReturnPrimitives(String rootPackage) {
        return methods().that()
                .areDeclaredInClassesThat()
                .resideInAPackage(rootPackage + "..")
                .and()
                .areAnnotatedWith(SCHEDULER_LOCK)
                .should(new ArchCondition<>("기본형을 반환하지 않아야 합니다") {

                    @Override
                    public void check(JavaMethod method, ConditionEvents events) {
                        JavaClass returned = method.getRawReturnType();
                        if (returned.isPrimitive() && !returned.isEquivalentTo(void.class)) {
                            events.add(SimpleConditionEvent.violated(method, method.getFullName() + "이(가) "
                                    + returned.getName() + "을(를) 반환합니다"));
                        }
                    }
                })
                .as("@SchedulerLock을 붙인 예약 작업은 void로 선언하세요. int, boolean 같은 기본형을 반환하면 ShedLock이 예외를 던져 작업이 한 번도 실행되지 않습니다")
                .allowEmptyShould(true);
    }

    /**
     * 사이트의 관리자 API는 {@code @RequiresPermission}만 쓴다. {@code @SuperAdminOnly}와 {@code @AuthenticatedOnly}는 코어와 선택 모듈의
     * 것이다.
     */
    public static ArchRule siteDeclaresMenuPermissionsOnly(String sitePackage) {
        return noMethods().that()
                .areDeclaredInClassesThat()
                .resideInAPackage(sitePackage + "..")
                .should()
                .beAnnotatedWith(SuperAdminOnly.class)
                .orShould()
                .beAnnotatedWith(AuthenticatedOnly.class)
                .as("사이트의 관리자 API에는 @RequiresPermission만 쓸 수 있습니다")
                .allowEmptyShould(true);
    }

    /**
     * 클래스에 붙인 선언도 같은 규칙으로 본다.
     */
    public static ArchRule siteClassesDeclareMenuPermissionsOnly(String sitePackage) {
        return noClasses().that()
                .resideInAPackage(sitePackage + "..")
                .should()
                .beAnnotatedWith(SuperAdminOnly.class)
                .orShould()
                .beAnnotatedWith(AuthenticatedOnly.class)
                .as("사이트의 관리자 API에는 @RequiresPermission만 쓸 수 있습니다")
                .allowEmptyShould(true);
    }

    /**
     * 휴지통을 쓰는 엔티티에는 {@code @SQLRestriction("deleted_at is null")}이 있어야 한다. 없으면 휴지통 글이 조회에 섞인다.
     */
    public static ArchRule trashableEntitiesHideDeletedRows(String sitePackage) {
        return classes().that()
                .resideInAPackage(sitePackage + "..")
                .and()
                .implement(Trashable.class)
                .and()
                .areAnnotatedWith(Entity.class)
                .should()
                .beAnnotatedWith(SQLRestriction.class)
                .as("휴지통을 쓰는 엔티티에는 @SQLRestriction(\"deleted_at is null\")이 있어야 합니다")
                .allowEmptyShould(true);
    }

    /**
     * 공개 상태가 있는 기능은 같은 패키지에 {@link PublishableContractTest}를 상속한 테스트가 있어야 한다({@code docs/recipes/README.md} "테스트"). 테스트
     * 클래스까지 읽은 클래스 묶음에 적용한다.
     */
    public static ArchRule publishableFeaturesInheritContractTest(String sitePackage, JavaClasses allClasses) {
        return classes().that()
                .resideInAPackage(sitePackage + "..")
                .and()
                .areAssignableTo(Publishable.class)
                .and()
                .areAnnotatedWith(Entity.class)
                .should(haveContractTestIn(allClasses))
                .as("공개 상태가 있는 기능은 PublishableContractTest를 상속한 테스트를 두세요")
                .allowEmptyShould(true);
    }

    private static ArchCondition<JavaClass> haveContractTestIn(JavaClasses allClasses) {
        return new ArchCondition<>("같은 패키지에 PublishableContractTest를 상속한 테스트가 있습니다") {

            @Override
            public void check(JavaClass entity, ConditionEvents events) {
                boolean found = allClasses.stream()
                        .anyMatch(candidate -> candidate.getPackageName()
                                .equals(entity.getPackageName())
                                && candidate.isAssignableTo(PublishableContractTest.class));
                if (!found) {
                    events.add(SimpleConditionEvent.violated(entity, entity.getName()
                            + "의 패키지에 PublishableContractTest를 상속한 테스트가 없습니다"));
                }
            }
        };
    }
}
