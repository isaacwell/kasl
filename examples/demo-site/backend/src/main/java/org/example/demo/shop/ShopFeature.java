package org.example.demo.shop;

import dev.isaacwell.kasl.auth.AdminMenu;
import dev.isaacwell.kasl.auth.AdminMenuGroup;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.member.MemberOnlyPages;
import dev.isaacwell.kasl.policy.MemberNickname;
import dev.isaacwell.kasl.policy.PersonalDataProcessing;
import dev.isaacwell.kasl.policy.ProcessingBasis;
import dev.isaacwell.kasl.policy.ProcessingSubjects;
import dev.isaacwell.kasl.retention.RetentionTables;
import dev.isaacwell.kasl.web.PublicPageProvider;
import java.util.ArrayList;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 상점을 코어에 알리는 등록. 데모는 판매하지 않는 사이트가 기본이라 {@value #SELLING} 프로필({@code application-selling.yaml})로 실행할 때만 상점을 등록한다. 실제로
 * 판매하는 사이트는 프로필로 나누지 않고 {@link SellingConfiguration}의 빈만 둔다.
 */
@Configuration(proxyBeanMethods = false)
public class ShopFeature {

    /** 판매하는 사이트로 실행하는 프로필. */
    public static final String SELLING = "selling";

    /** 맞춤 견적의 메뉴 키. 프론트의 {@code menu}와 같은 글자다. */
    public static final String QUOTE_MENU = "shop-quote";

    /** 주문 처리 예약의 메뉴 키. */
    public static final String TRIAL_MENU = "shop-trial";

    /** 상품 화면의 주소. */
    public static final String PAGE = "/shop";

    /** 회원의 이용 권한 화면의 주소. */
    public static final String LIBRARY_PAGE = "/shop-library";

    /** 판매하는 사이트의 등록. */
    @Configuration(proxyBeanMethods = false)
    @Profile(SELLING)
    static class SellingConfiguration {

        @Bean
        AdminMenu shopQuoteMenu() {
            return AdminMenu.site(QUOTE_MENU, "site.shop.menu.quote", AdminMenuGroup.ENGAGEMENT, PermissionAction.VIEW,
                    PermissionAction.UPDATE)
                    .withPersonalData();
        }

        @Bean
        AdminMenu shopTrialMenu() {
            return AdminMenu.site(TRIAL_MENU, "site.shop.menu.trial", AdminMenuGroup.ENGAGEMENT, PermissionAction.VIEW,
                    PermissionAction.UPDATE);
        }

        @Bean
        RetentionTables shopRetentionTables() {
            return RetentionTables.notHeld("회원의 견적 요청(선택한 작업과 수량)과 이용 권한: 회원과 함께 삭제한다. 거래의 기록은 주문·결제 모듈이 보존한다",
                    ShopQuoteService.TABLE, ShopEntitlements.TABLE);
        }

        /** 처리방침에 작성할 처리 내용. 주문과 결제의 처리 내용은 주문·결제 모듈이 작성한다. */
        @Bean
        PersonalDataProcessing shopProcessing() {
            return PersonalDataProcessing
                    .of("shop", ProcessingBasis.CONTRACT, ProcessingSubjects.SITE_USERS, MemberNickname.NOT_SHOWN,
                            "site.shop.policy")
                    .withTables(ShopQuoteService.TABLE, ShopEntitlements.TABLE);
        }

        /** 주문서와 이용 권한은 회원만 사용한다. 상품의 목록과 상세는 {@link ShopPublicPages}가 맡는다. */
        @Bean
        PublicPageProvider shopMemberPages() {
            return MemberOnlyPages.of(PAGE + "/:id/order", LIBRARY_PAGE)
                    // 프론트를 판매하는 사이트로 빌드하지 않았으면 상점의 라우트가 없다
                    .optional();
        }
    }

    /**
     * 판매하지 않는 데모에서는 주문을 받지 않아 비어 있는 테이블들이다. 주문·결제 모듈과 모의 결제의 테이블은 모듈을 활성화하면 모듈이 선언하지만, 데모는 의존성을 유지한 채 모듈만 비활성화하므로 여기서
     * 선언한다. 모듈이 테이블을 추가해도 빠지지 않게 DB에서 이름을 조회한다.
     */
    @Bean
    @Profile("!" + SELLING)
    RetentionTables shopUnusedTables(JdbcClient jdbcClient) {
        List<String> tables = new ArrayList<>(jdbcClient.sql("""
                SELECT schemaname || '.' || tablename FROM pg_tables
                 WHERE schemaname = 'kasl' AND tablename LIKE 'commerce\\_%' ORDER BY tablename
                """)
                .query(String.class)
                .list());
        tables.add(ShopEntitlements.TABLE);
        return RetentionTables.notHeld("판매하지 않는 데모에서는 주문을 받지 않아 비어 있다", ShopQuoteService.TABLE, tables
                .toArray(String[]::new));
    }
}
