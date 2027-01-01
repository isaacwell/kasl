package dev.isaacwell.kasl.commerce.mock;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.core.domain.properties.HasName.Predicates.nameMatching;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.properties.HasName;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import dev.isaacwell.kasl.commerce.internal.refund.RefundService;
import dev.isaacwell.kasl.commerce.mock.internal.MockNotices;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 주문·결제 모듈과 모의 결제 모듈의 운영 코드가 외부 서버를 호출하지 않는다. 외부 호출은 사이트가 추가하는 결제대행 업체의 구현만 한다. */
class MockStructureTest {

    private static final String ROOT = "dev.isaacwell.kasl.commerce";

    /** HTTP 클라이언트와 소켓. {@code URL}은 주소를 표시하는 데도 사용하지만 이 모듈은 {@code URI}만 사용한다. */
    private static final DescribedPredicate<JavaClass> HTTP_CLIENTS = resideInAnyPackage("java.net.http..",
            "org.springframework.web.client..", "org.springframework.web.reactive..",
            "org.springframework.web.service..", "org.springframework.http.client..", "org.apache.hc..",
            "org.apache.http..", "okhttp3..", "org.eclipse.jetty.client..", "reactor.netty..").or(
                    nameMatching(
                            "(java\\.net\\.(URL|URLConnection|HttpURLConnection|Socket|DatagramSocket)|javax\\.net\\..*"
                                    + "|java\\.nio\\.channels\\.(Asynchronous)?SocketChannel)"));

    @Test
    @DisplayName("이 PC의 이 앱에만 통지를 보내는 MockNotices 외에는 HTTP 클라이언트를 사용하지 않는다: 테스트나 개발 실행의 요청이 외부로 나가지 않는다")
    void production_httpClients_areUsedByNoticesOnly() {
        // Given: 주문·결제 모듈은 jar로 있으므로 jar도 읽는다
        JavaClasses classes = new ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages(ROOT);
        DescribedPredicate<HasName> notices = nameMatching(MockNotices.class.getName()
                .replace(".", "\\.") + "(\\$.*)?");

        // When
        ArchRule rule = noClasses().that(not(notices))
                .should()
                .dependOnClassesThat(HTTP_CLIENTS);
        ArchRule withoutException = noClasses().should()
                .dependOnClassesThat(HTTP_CLIENTS);

        // Then
        assertThat(classes.contain(RefundService.class)).isTrue();
        assertThat(withoutException.evaluate(classes)
                .getFailureReport()
                .getDetails()).isNotEmpty()
                .allSatisfy(detail -> assertThat(detail).contains("MockNotices"));
        rule.check(classes);
    }
}
