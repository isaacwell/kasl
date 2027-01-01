package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.db.KaslMigrator;
import dev.isaacwell.kasl.db.KaslSchema;
import dev.isaacwell.kasl.db.ModuleMigration;
import dev.isaacwell.kasl.files.HtmlBodies;
import dev.isaacwell.kasl.forms.EnforcedPrivacyPolicy;
import dev.isaacwell.kasl.forms.PublicFormContacts;
import dev.isaacwell.kasl.forms.internal.PublicForms;
import dev.isaacwell.kasl.html.HtmlSanitizer;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.legal.LegalProperties;
import dev.isaacwell.kasl.policy.PersonalDataProcessing;
import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.PolicyFactLabels;
import dev.isaacwell.kasl.policy.PolicyFactProvider;
import dev.isaacwell.kasl.policy.PolicyFacts;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.policy.internal.ChildPrivacyPublicPages;
import dev.isaacwell.kasl.policy.internal.CorePolicyFacts;
import dev.isaacwell.kasl.policy.internal.InternalPlanOmissionController;
import dev.isaacwell.kasl.policy.internal.InternalPlanOmissionRepository;
import dev.isaacwell.kasl.policy.internal.InternalPlanOmissions;
import dev.isaacwell.kasl.policy.internal.PersonalDataProcessingCheck;
import dev.isaacwell.kasl.policy.internal.PolicyAdminController;
import dev.isaacwell.kasl.policy.internal.PolicyContacts;
import dev.isaacwell.kasl.policy.internal.PolicyContactsController;
import dev.isaacwell.kasl.policy.internal.PolicyDocumentRepository;
import dev.isaacwell.kasl.policy.internal.PolicyOverseasFacts;
import dev.isaacwell.kasl.policy.internal.PolicyPublicController;
import dev.isaacwell.kasl.policy.internal.PolicyPublicPages;
import dev.isaacwell.kasl.policy.internal.PolicyQuestions;
import dev.isaacwell.kasl.policy.internal.PolicyQuestionsController;
import dev.isaacwell.kasl.policy.internal.PolicyRecipientSource;
import dev.isaacwell.kasl.policy.internal.PolicyTemplates;
import dev.isaacwell.kasl.policy.internal.SiteProcessingFacts;
import dev.isaacwell.kasl.policy.internal.TermsPublicPages;
import dev.isaacwell.kasl.privacy.DataSubjectKind;
import dev.isaacwell.kasl.retention.RetentionSchedule;
import dev.isaacwell.kasl.retention.RetentionTables;
import dev.isaacwell.kasl.settings.SettingDefinitions;
import dev.isaacwell.kasl.settings.Settings;
import java.time.Clock;
import java.time.Period;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 처리방침·내부 관리계획·아동용 개인정보 안내의 자동 구성: 문서 서비스, 설정 요약, 공개 폼에 주는 버전 번호, 관리·공개 API와 {@code /privacy}·
 * {@code /privacy/children}의 첫 HTML.
 *
 * <p>
 * 서비스는 웹 서버가 없는 실행 모드에도 만든다(공개 폼이 버전 번호를 묻고, 점검 알림이 상태를 묻는다). API와 첫 HTML 제공자는 앱 모드에서만 등록한다. 예약 작업은
 * {@link KaslSchedulingAutoConfiguration}이 등록한다.
 */
@AutoConfiguration(after = {KaslAuditAutoConfiguration.class, KaslContentAutoConfiguration.class,
        KaslFeaturesAutoConfiguration.class}, before = {KaslSecurityAutoConfiguration.class,
                KaslSchedulingAutoConfiguration.class})
@ConditionalOnBean({AuditLog.class, HtmlSanitizer.class, HtmlBodies.class, Settings.class, LegalProperties.class})
public class KaslPolicyAutoConfiguration {

    @Bean
    PolicyDocumentRepository policyDocumentRepository(JdbcClient jdbcClient) {
        return new PolicyDocumentRepository(jdbcClient);
    }

    /**
     * 코어가 아는 사실: 켠 선택 모듈, 공개 폼, 기록 보관 기간과 점검 주기, 내부 관리계획 초안에 적는 실제 설정값.
     */
    @Bean
    PolicyFactProvider corePolicyFacts(ObjectProvider<PublicForms> forms, KaslProperties properties) {
        CorePolicyFacts.Settings settings = new CorePolicyFacts.Settings(properties.auth()
                .sessionIdleTimeout(),
                Period.ofDays(properties.admin()
                        .dormantDays()),
                properties.accountReview()
                        .maxInterval(),
                properties.analytics()
                        .cloudflareWebAnalytics(),
                properties.replay()
                        .keepDays());
        return new CorePolicyFacts(KaslMigrator.discoverModules()
                .stream()
                // 사이트 쪽 기능의 묶음(site 스키마)은 선택 모듈이 아니다
                .filter(module -> module.schema()
                        .equals(KaslSchema.KASL))
                .map(ModuleMigration::name)
                .sorted()
                .toList(), forms.getIfAvailable(), settings);
    }

    /** 사이트 기능이 선언한 개인정보 처리({@link PersonalDataProcessing}): 처리방침의 표와 아동용 안내에 들어간다. */
    @Bean
    PolicyFactProvider siteProcessingFacts(ObjectProvider<PersonalDataProcessing> declarations,
            MessageSource messages, Settings settings) {
        return new SiteProcessingFacts(declarations.orderedStream()
                .toList(), messages, settings);
    }

    /**
     * 처리방침·내부 관리계획·아동용 안내가 함께 쓰는 값(처리자 이름, 보호책임자, 열람 청구 접수 부서). 운영 환경에서 설정 파일의 처리자 이름이 없으면 앱이 시작하지 않는다. 처리방침 사실도 낸다.
     */
    @Bean
    PolicyContacts policyContacts(Settings settings, LegalProperties legal, KaslProperties properties,
            AuditLog auditLog, PolicyDocumentRepository repository) {
        boolean production = properties.environment() == KaslEnvironment.PRODUCTION;
        return new PolicyContacts(settings,
                PolicyContacts.configuredProcessorName(legal.processorName(), production), legal.organizationType(),
                auditLog, repository::anyInEffectOrScheduled);
    }

    /** {@link PolicyContacts}의 설정 키. 사이트 설정 API로는 볼 수만 있다. */
    @Bean
    SettingDefinitions kaslPolicySettingDefinitions() {
        return PolicyContacts::settingKeys;
    }

    /** {@link PolicyQuestions}의 설정 키(입력 단계의 답). 사이트 설정 API로는 볼 수만 있다. */
    @Bean
    SettingDefinitions kaslPolicyAnswerSettingDefinitions() {
        return PolicyQuestions::settingKeys;
    }

    /** 처리방침 초안을 만들기 전의 입력 단계. */
    @Bean
    PolicyQuestions policyQuestions(Settings settings, PolicyFacts facts, PolicyTemplates templates,
            PolicyContacts contacts, MessageSource messages, KaslLocales locales, Clock clock,
            PolicyDocumentRepository documents) {
        return new PolicyQuestions(settings, facts, templates, contacts, messages, english(locales), clock,
                // 쓰는 중인 관리자 계정의 수: 내부 관리계획의 "혼자 운영하나요?"에 답할 때 보인다
                documents::activeAdminCount);
    }

    /** 국외 이전 질문의 답을 처리방침의 사실로 낸다. 답을 바꾸면 "갱신 필요"가 뜬다. */
    @Bean
    PolicyOverseasFacts policyOverseasFacts(Settings settings, MessageSource messages, KaslLocales locales) {
        return new PolicyOverseasFacts(settings, messages, english(locales));
    }

    /** 영어 화면을 켠 사이트인지. */
    private static boolean english(KaslLocales locales) {
        return locales.locales()
                .stream()
                .anyMatch(locale -> locale.getLanguage()
                        .equals(Locale.ENGLISH.getLanguage()));
    }

    @Bean
    PolicyFacts policyFacts(ObjectProvider<PolicyFactProvider> providers) {
        return new PolicyFacts(providers.orderedStream()
                .toList());
    }

    @Bean
    PolicyTemplates policyTemplates(MessageSource messages) {
        return new PolicyTemplates(messages);
    }

    /** 설정 요약을 관리자가 읽는 말로 바꾸는 이름표. 사이트의 계약 테스트도 쓴다. */
    @Bean
    PolicyFactLabels policyFactLabels(MessageSource messages, PolicyTemplates templates) {
        return new PolicyFactLabels(messages, templates);
    }

    @Bean
    PolicyDocuments policyDocuments(PolicyDocumentRepository repository, PolicyFacts facts, PolicyTemplates templates,
            PolicyFactLabels factLabels,
            HtmlSanitizer sanitizer, HtmlBodies bodies, AuditLog auditLog, Clock clock, PolicyContacts contacts,
            PolicyQuestions questions, ObjectProvider<PolicyRecipientSource> recipientSources) {
        return new PolicyDocuments(repository, facts, templates, factLabels, sanitizer, bodies, auditLog, clock,
                contacts,
                questions, List.of(() -> recipientSources.orderedStream()
                        .flatMap(source -> source.recipients()
                                .stream())
                        .toList()));
    }

    /**
     * 내부 관리계획의 생략 기록 (안전성 확보조치 기준 제4조 ① 단서). 사이트 공개 준비, 점검 알림, 초안 작성 도우미가 이 한 곳을 읽는다.
     */
    @Bean
    InternalPlanOmissions internalPlanOmissions(JdbcClient jdbcClient, AuditLog auditLog, Clock clock,
            LegalProperties legal, PolicyDocuments documents) {
        return new InternalPlanOmissions(new InternalPlanOmissionRepository(jdbcClient), auditLog, clock,
                legal.organizationType(), () -> !documents.neitherCurrentNorScheduled(PolicyKind.INTERNAL_PLAN));
    }

    /**
     * 공개 폼이 국외 이전을 안내하고 동의 기록에 남길 시행 중인 처리방침.
     */
    @Bean
    EnforcedPrivacyPolicy enforcedPrivacyPolicy(PolicyDocuments documents) {
        return documents::currentPrivacyPolicy;
    }

    /**
     * 공개 폼이 다른 연락 방법으로 안내할 개인정보 보호책임자의 연락처. 처리방침에 공개하는 값이다.
     */
    @Bean
    @Order(PublicFormContacts.PRIVACY_OFFICER_ORDER)
    PublicFormContacts privacyOfficerFormContacts(PolicyContacts contacts) {
        return contacts::formContact;
    }

    /**
     * 웹 서버가 뜨는 앱 모드의 API와 첫 HTML.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class WebConfiguration {

        /**
         * 사이트 기능이 개인정보를 저장하면서 처리 내용의 선언이나 그 문구를 빠뜨리면 시작하지 않는다. 끄는 설정은 없다: 빠진 처리는 처리방침에 조용히 빠지고 관리자는 알 길이 없다.
         */
        @Bean
        SmartInitializingSingleton personalDataProcessingCheck(ObjectProvider<PersonalDataProcessing> declarations,
                ObjectProvider<RetentionTables> tables, ObjectProvider<DataSubjectKind> kinds, MessageSource messages,
                ObjectProvider<RetentionSchedule> schedules, Environment environment) {
            return () -> {
                List<String> problems = new ArrayList<>(PersonalDataProcessingCheck.findProblems(
                        declarations.orderedStream()
                                .toList(),
                        tables.orderedStream()
                                .toList(),
                        kinds.orderedStream()
                                .toList(),
                        messages,
                        PersonalDataProcessingCheck.acceptsChildren(environment.getProperty("kasl.member.under-14"))));
                problems.addAll(PersonalDataProcessingCheck.findRetentionProblems(declarations.orderedStream()
                        .toList(),
                        schedules.orderedStream()
                                .toList(),
                        messages));
                if (!problems.isEmpty()) {
                    throw new IllegalStateException("사이트 기능의 개인정보 처리 내용이 다 선언되지 않았습니다:\n  "
                            + String.join("\n  ", problems));
                }
            };
        }

        @Bean
        PolicyAdminController policyAdminController(PolicyDocuments documents,
                InternalPlanOmissions omissions) {
            return new PolicyAdminController(documents, omissions);
        }

        @Bean
        InternalPlanOmissionController internalPlanOmissionController(InternalPlanOmissions omissions) {
            return new InternalPlanOmissionController(omissions);
        }

        @Bean
        PolicyContactsController policyContactsController(PolicyContacts contacts) {
            return new PolicyContactsController(contacts);
        }

        @Bean
        PolicyQuestionsController policyQuestionsController(PolicyQuestions questions, PolicyDocuments documents) {
            return new PolicyQuestionsController(questions, documents);
        }

        @Bean
        PolicyPublicController policyPublicController(PolicyDocuments documents) {
            return new PolicyPublicController(documents);
        }

        @Bean
        PolicyPublicPages policyPublicPages(PolicyDocuments documents, MessageSource messages) {
            return new PolicyPublicPages(documents, messages);
        }

        /**
         * {@code /privacy/children}의 첫 HTML. 처리방침의 제공자와 따로 두어, 프론트가 이 라우트를 아직 두지 않은 사이트도 시작한다.
         */
        @Bean
        ChildPrivacyPublicPages childPrivacyPublicPages(PolicyDocuments documents, MessageSource messages) {
            return new ChildPrivacyPublicPages(documents, messages);
        }

        /**
         * {@code /terms}의 첫 HTML. 라우트는 신고 모듈의 프론트가 더하므로 신고 모듈이 없는 사이트에는 이 주소가 없다.
         */
        @Bean
        TermsPublicPages termsPublicPages(PolicyDocuments documents, MessageSource messages) {
            return new TermsPublicPages(documents, messages);
        }
    }
}
