package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.autoconfigure.internal.OnSellingSiteCondition;
import dev.isaacwell.kasl.compliance.BusinessDays;
import dev.isaacwell.kasl.forms.PublicFormContacts;
import dev.isaacwell.kasl.legal.LegalProperties;
import dev.isaacwell.kasl.legal.SiteLegalProfiles;
import dev.isaacwell.kasl.policy.internal.PolicyContacts;
import dev.isaacwell.kasl.retention.RetentionHoldType;
import dev.isaacwell.kasl.retention.RetentionHoldOperations;
import dev.isaacwell.kasl.review.LaunchStep;
import dev.isaacwell.kasl.review.LaunchStepDuty;
import dev.isaacwell.kasl.review.LaunchStepProvider;
import dev.isaacwell.kasl.review.LaunchStepStatus;
import dev.isaacwell.kasl.review.ReviewAlertProvider;
import dev.isaacwell.kasl.sales.SalesBusinessDays;
import dev.isaacwell.kasl.sales.TradeRecordKind;
import dev.isaacwell.kasl.sales.TradeRecordSource;
import dev.isaacwell.kasl.sales.TradeRecords;
import dev.isaacwell.kasl.sales.internal.BusinessInfo;
import dev.isaacwell.kasl.sales.internal.BusinessInfoController;
import dev.isaacwell.kasl.sales.internal.BusinessInfoLayoutData;
import dev.isaacwell.kasl.sales.internal.BusinessInfoPublicController;
import dev.isaacwell.kasl.sales.internal.ConfiguredSalesBusinessDays;
import dev.isaacwell.kasl.sales.internal.SalesPolicyFacts;
import dev.isaacwell.kasl.sales.internal.SalesReviewAlertType;
import dev.isaacwell.kasl.sales.internal.SeparatedTradeRecordHolds;
import dev.isaacwell.kasl.sales.internal.TradeRecordController;
import dev.isaacwell.kasl.sales.internal.TradeRecordRepository;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.settings.SettingDefinitions;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.Settings;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 물건이나 유료 서비스를 파는 사이트의 자동 구성: 사업자 정보의 입력과 표시, 공개 준비 단계, 점검 알림, 거래 기록의 보관. 팔지 않는 사이트에는 아무 빈도 등록하지 않는다.
 */
@AutoConfiguration(after = {KaslLegalAutoConfiguration.class, KaslPolicyAutoConfiguration.class,
        KaslRetentionAutoConfiguration.class}, before = {
                KaslReviewAutoConfiguration.class, KaslSecurityAutoConfiguration.class,
                KaslSchedulingAutoConfiguration.class})
@ConditionalOnBean({Settings.class, SiteLegalProfiles.class, PolicyContacts.class})
@Conditional(OnSellingSiteCondition.class)
class KaslSalesAutoConfiguration {

    /** 공개 준비 단계의 이름. */
    private static final String BUSINESS_INFO_STEP = "business-info";

    /** 처리방침에 적는 연락처(400) 바로 뒤: 상호가 그 화면의 개인정보처리자 이름에서 온다. */
    private static final int BUSINESS_INFO_STEP_ORDER = 450;

    /** 사이트에 연결되지 않은 거래 기록의 단계. 저작권 담당(800)과 내부 관리계획(900) 사이다. */
    private static final String TRADE_RECORDS_STEP = "trade-records";

    private static final int TRADE_RECORDS_STEP_ORDER = 850;

    /**
     * 방문자에게 표시하는 사업자 정보. 운영 환경에서 설정 파일에 호스팅서비스 제공자가 없으면 앱이 시작하지 않는다.
     */
    @Bean
    BusinessInfo businessInfo(Settings settings, PolicyContacts contacts, LegalProperties legal,
            SiteLegalProfiles profiles, KaslProperties properties) {
        String hostingProvider = BusinessInfo.configuredHostingProvider(legal.sales()
                .hostingProvider(), properties.environment() == KaslEnvironment.PRODUCTION);
        return new BusinessInfo(settings, contacts::processorName, hostingProvider, profiles.current()
                .sales());
    }

    /** 공개 폼이 다른 연락 방법으로 안내할 사업자 정보의 연락처. 모든 공개 화면의 아래쪽에 표시하는 값이다. */
    @Bean
    @Order(PublicFormContacts.BUSINESS_INFO_ORDER)
    PublicFormContacts businessInfoFormContacts(BusinessInfo info) {
        return info::formContact;
    }

    /** 판매의 설정 키: 사이트 설정 API로는 볼 수만 있는 {@link BusinessInfo}의 값과, 사이트 설정 화면에서 선택하는 토요일의 처리. */
    @Bean
    SettingDefinitions kaslSalesSettingDefinitions() {
        List<SettingKey<?>> keys = new ArrayList<>(BusinessInfo.settingKeys());
        keys.add(ConfiguredSalesBusinessDays.SATURDAY);
        return () -> List.copyOf(keys);
    }

    /** 운영 주체가 선택한 토요일의 처리를 적용한 영업일 계산. */
    @Bean
    SalesBusinessDays salesBusinessDays(Settings settings, BusinessDays businessDays) {
        return new ConfiguredSalesBusinessDays(settings, businessDays);
    }

    /** 점검 알림: 비어 있는 사업자 정보와 통신판매업 신고. */
    @Bean
    ReviewAlertProvider businessInfoReviewAlerts(BusinessInfo info) {
        return ReviewAlertProvider.of(SalesReviewAlertType.class, info::reviewAlerts);
    }

    /** 사이트 공개 준비: 사업자 정보. 통신판매업 신고까지 마쳐야(또는 면제 대상을 선택해야) 끝난다. */
    @Bean
    LaunchStepProvider salesLaunchSteps(BusinessInfo info) {
        return () -> List.of(new LaunchStep(BUSINESS_INFO_STEP, BUSINESS_INFO_STEP_ORDER, LaunchStepDuty.REQUIRED,
                "kasl.launch.step." + BUSINESS_INFO_STEP, "kasl.launch.basis.ecomm-10-1", BUSINESS_INFO_STEP,
                List.of(SalesReviewAlertType.BUSINESS_INFO_MISSING),
                () -> info.complete() ? LaunchStepStatus.done() : LaunchStepStatus.open()));
    }

    /**
     * 사이트 공개 준비: 불만·분쟁 기록과 표시·광고 기록. 계약과 대금 기록이 없으면 앱이 시작하지 않지만, 이 둘은 시스템 밖(문서, 전자우편)에서 처리하는 사이트가 있어 시작을 막지 않고 보존할 것을
     * 알린다. 둘 다 연결한 사이트에는 단계가 없다.
     */
    @Bean
    LaunchStepProvider tradeRecordLaunchSteps(ObjectProvider<TradeRecordSource> sources) {
        Set<TradeRecordKind> connected = sources.orderedStream()
                .flatMap(source -> source.kinds()
                        .stream())
                .collect(Collectors.toUnmodifiableSet());
        if (connected.containsAll(Set.of(TradeRecordKind.COMPLAINT, TradeRecordKind.ADVERTISEMENT))) {
            return List::of;
        }
        LaunchStep step = new LaunchStep(TRADE_RECORDS_STEP, TRADE_RECORDS_STEP_ORDER,
                LaunchStepDuty.REQUIRED_UNLESS_EXEMPT, "kasl.launch.step." + TRADE_RECORDS_STEP,
                "kasl.launch.basis.ecomm-6-1", null, List.of(), LaunchStepStatus::open);
        LaunchStep unconnected = connected.contains(TradeRecordKind.COMPLAINT)
                ? step.withReason("advertisement")
                : connected.contains(TradeRecordKind.ADVERTISEMENT) ? step.withReason("complaint") : step;
        return () -> List.of(unconnected);
    }

    @Bean
    TradeRecordRepository tradeRecordRepository(JdbcClient jdbcClient) {
        return new TradeRecordRepository(jdbcClient);
    }

    /** 거래 기록의 보관. 회원 모듈이 회원을 지우기 전에 부르고, 매일 작업이 기간이 지난 기록을 지운다. */
    @Bean
    TradeRecords tradeRecords(ObjectProvider<TradeRecordSource> sources, TradeRecordRepository repository,
            RetentionHoldOperations holds, AuditLog auditLog, PlatformTransactionManager transactionManager,
            RateLimiter rateLimiter, Clock clock) {
        return new TradeRecords(sources.orderedStream()
                .toList(), repository, holds, auditLog, new TransactionTemplate(transactionManager), rateLimiter,
                clock);
    }

    /** 분리 보관한 거래 기록을 법적 보류의 대상으로 등록한다. */
    @Bean
    RetentionHoldType separatedTradeRecordRetentionHoldType(JdbcClient jdbcClient, TradeRecordRepository repository) {
        return SeparatedTradeRecordHolds.type(jdbcClient, repository);
    }

    /** 약관과 처리방침이 쓸 판매의 사실. */
    @Bean
    SalesPolicyFacts salesPolicyFacts(SiteLegalProfiles profiles, ObjectProvider<TradeRecordSource> sources,
            BusinessInfo info) {
        return new SalesPolicyFacts(profiles.current()
                .sales(),
                sources.orderedStream()
                        .toList(),
                info);
    }

    /**
     * 웹 서버가 뜨는 앱 모드의 API.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class WebConfiguration {

        @Bean
        BusinessInfoController businessInfoController(BusinessInfo info) {
            return new BusinessInfoController(info);
        }

        @Bean
        BusinessInfoPublicController businessInfoPublicController(BusinessInfo info) {
            return new BusinessInfoPublicController(info);
        }

        @Bean
        TradeRecordController tradeRecordController(TradeRecords records, MessageSource messages) {
            return new TradeRecordController(records, messages);
        }

        /** 사업자 정보를 모든 공개 페이지의 첫 HTML에 싣는다. */
        @Bean
        BusinessInfoLayoutData businessInfoLayoutData(BusinessInfoPublicController controller) {
            return new BusinessInfoLayoutData(controller);
        }
    }
}
