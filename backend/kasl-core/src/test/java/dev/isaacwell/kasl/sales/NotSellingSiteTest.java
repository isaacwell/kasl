package dev.isaacwell.kasl.sales;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.legal.SalesLookup;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;

/** 물건이나 유료 서비스를 팔지 않는 사이트에는 판매에 딸린 화면, 메뉴, 설정, 일이 하나도 없다. */
@KaslIntegrationTest(classes = TestApplication.class)
class NotSellingSiteTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private ApplicationContext context;

    @Autowired
    private SalesLookup sales;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
    }

    @Nested
    @DisplayName("팔지 않는 사이트 테스트")
    class NotSellingTest {

        @Test
        @DisplayName("사업자 정보와 분리 보관의 API가 없고, 메뉴·설정·공개 준비 단계의 응답에 판매의 이름이 없다")
        void notSelling_adminApis_haveNothingAboutSales() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            List<Integer> statuses = Stream.of("/api/admin/business-info", "/api/admin/trade-records",
                    "/api/public/business-info")
                    .map(path -> admin.get(path)
                            .getStatus())
                    .toList();
            String bodies = Stream.of("/api/admin/auth/me", "/api/admin/settings",
                    "/api/admin/dashboard/launch-checklist", "/api/admin/dashboard/review-alerts",
                    "/api/admin/legal-profile", "/api/admin/retention-holds/types")
                    .map(path -> admin.json(admin.get(path))
                            .toString())
                    .reduce("", String::concat);

            // Then
            assertThat(statuses).containsExactly(404, 404, 404);
            assertThat(bodies).doesNotContain("business-info", "trade-records", "kasl.sales", "사업자 정보", "거래 기록",
                    "전자상거래");
        }

        @Test
        @DisplayName("판매 선언의 조회는 팔지 않는다고 답한다")
        void notSelling_salesLookup_isEmpty() {
            // When
            String answer = sales.sells() + " " + sales.kinds() + " " + sales.buyers() + " " + sales.recurring();

            // Then
            assertThat(answer).isEqualTo("false [] Optional.empty NONE");
        }

        @Test
        @DisplayName("판매의 빈이 하나도 없다: 매일 작업, 처리방침 사실, 첫 HTML의 자료도 늘지 않는다")
        void notSelling_context_hasNoSalesBeans() {
            // When
            List<String> beans = Stream.of(context.getBeanDefinitionNames())
                    .filter(name -> {
                        Class<?> type = context.getType(name);
                        return type != null && type.getPackageName()
                                .startsWith("dev.isaacwell.kasl.sales");
                    })
                    .toList();

            // Then
            assertThat(beans).isEmpty();
        }
    }
}
