package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.internal.AuditContextProvider;
import dev.isaacwell.kasl.auth.AdminMenu;
import dev.isaacwell.kasl.auth.AdminMenuGroup;
import dev.isaacwell.kasl.exposure.ExposureDetector;
import dev.isaacwell.kasl.exposure.internal.ExposureService;
import dev.isaacwell.kasl.forms.internal.FormSubmissionService;
import dev.isaacwell.kasl.forms.internal.PublicForms;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.i18n.TypeNames;
import dev.isaacwell.kasl.intrusion.internal.IntrusionIncidentController;
import dev.isaacwell.kasl.intrusion.internal.IntrusionIncidentRepository;
import dev.isaacwell.kasl.intrusion.internal.IntrusionIncidents;
import dev.isaacwell.kasl.legal.RetentionChoices;
import dev.isaacwell.kasl.legal.SiteLegalProfiles;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.mail.MailTestSends;
import dev.isaacwell.kasl.policy.internal.PolicyContacts;
import dev.isaacwell.kasl.policy.internal.PolicyContactsView;
import dev.isaacwell.kasl.privacy.DataSubjectKind;
import dev.isaacwell.kasl.privacy.DataSubjects;
import dev.isaacwell.kasl.privacy.IncidentNoticeChannel;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraftGenerator.OfficerContact;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraftGenerator;
import dev.isaacwell.kasl.privacy.IncidentNoticeDrafts;
import dev.isaacwell.kasl.privacy.IncidentNoticeMail;
import dev.isaacwell.kasl.privacy.OnlinePrivacyRequests;
import dev.isaacwell.kasl.privacy.PrivacyFeature;
import dev.isaacwell.kasl.privacy.PrivacyHoldLinks;
import dev.isaacwell.kasl.privacy.PrivacyIncidents;
import dev.isaacwell.kasl.privacy.PrivacyRequests;
import dev.isaacwell.kasl.privacy.ProvisionLedger;
import dev.isaacwell.kasl.privacy.ProvisionRecipients;
import dev.isaacwell.kasl.privacy.WithdrawnContent;
import dev.isaacwell.kasl.privacy.internal.DataSubjectController;
import dev.isaacwell.kasl.privacy.internal.FormIncidentChannel;
import dev.isaacwell.kasl.privacy.internal.FormIncidentNoticeController;
import dev.isaacwell.kasl.privacy.internal.FormSubmissionSubjects;
import dev.isaacwell.kasl.privacy.internal.IncidentMailFailureController;
import dev.isaacwell.kasl.privacy.internal.IncidentMailFailures;
import dev.isaacwell.kasl.privacy.internal.IncidentNoticeDraftController;
import dev.isaacwell.kasl.privacy.internal.IncidentNoticeDraftRepository;
import dev.isaacwell.kasl.privacy.internal.PrivacyIncidentController;
import dev.isaacwell.kasl.privacy.internal.PrivacyIncidentIntrusionLinks;
import dev.isaacwell.kasl.privacy.internal.PrivacyIncidentRepository;
import dev.isaacwell.kasl.privacy.internal.PrivacyRequestController;
import dev.isaacwell.kasl.privacy.internal.PrivacyRequestPublicController;
import dev.isaacwell.kasl.security.PublicEndpoint;
import dev.isaacwell.kasl.security.PublicEndpointProvider;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import org.springframework.http.HttpMethod;
import dev.isaacwell.kasl.policy.PolicyFactProvider;
import dev.isaacwell.kasl.policy.internal.PolicyRecipientSource;
import dev.isaacwell.kasl.privacy.internal.PrivacyRequestAlerts;
import dev.isaacwell.kasl.privacy.internal.PrivacyRequestRepository;
import dev.isaacwell.kasl.privacy.internal.ProvisionLedgerController;
import dev.isaacwell.kasl.privacy.internal.ProvisionLedgerRepository;
import dev.isaacwell.kasl.privacy.internal.ProvisionRecipientRepository;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.review.ReviewAlertProvider;
import dev.isaacwell.kasl.review.WeeklyCount;
import dev.isaacwell.kasl.review.WeeklyCountProvider;
import dev.isaacwell.kasl.review.internal.CoreReviewAlertType;
import dev.isaacwell.kasl.security.AdminPermissionEvaluator;
import dev.isaacwell.kasl.security.KeyedHasher;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.ServerKeys;
import dev.isaacwell.kasl.status.RepeatedOpsAlerts;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 개인정보 처리자의 기록의 자동 구성.
 *
 * <p>
 * 정보주체 요구, 유출 사고, 침해사고 기록, 제공 대장의 서비스는 DB가 있는 모든 모드에서 켜진다. 관리 API와 공개 게재 목록은 웹 서버가 뜨는 앱 모드에서만 켜진다. 자동 삭제 보류는
 * {@link PrivacyHoldLinks} 빈으로 이어진다(없으면 보류가 없는 구성). 메일 통지 경로는 {@link IncidentNoticeChannel} 빈이다: 코어가 폼 제출자 메일을, 회원·댓글
 * 모듈이 제 경로를 등록한다. 예약 작업은 {@link KaslSchedulingAutoConfiguration}이 등록한다.
 */
@AutoConfiguration(after = {KaslAuditAutoConfiguration.class, KaslI18nAutoConfiguration.class,
        KaslMailAutoConfiguration.class, KaslAuthAutoConfiguration.class, KaslLegalAutoConfiguration.class,
        KaslFeaturesAutoConfiguration.class, KaslStatusAutoConfiguration.class}, before = {
                KaslRetentionAutoConfiguration.class, KaslSecurityAutoConfiguration.class,
                KaslSchedulingAutoConfiguration.class})
@ConditionalOnBean({AuditLog.class, JdbcClient.class, ServerKeys.class})
public class KaslPrivacyAutoConfiguration {

    /** 요구한 사람의 이름·연락처를 잇는 키 있는 해시의 용도. */
    static final String REQUESTER_KEY_PURPOSE = "kasl.privacy.requester";

    /** 정보주체 요구 메뉴의 순서: 개인정보 묶음에서 개인정보 노출 점검(35)보다 앞이다. */
    static final int REQUESTS_MENU_ORDER = 30;

    /** 정보주체 요구의 메뉴(개인정보 처리 메뉴). */
    @Bean
    AdminMenu privacyRequestsMenu() {
        return AdminMenu.core(PrivacyFeature.REQUESTS_MENU, "kasl.privacy.menu.requests", AdminMenuGroup.PRIVACY,
                PermissionAction.VIEW, PermissionAction.CREATE, PermissionAction.UPDATE)
                .withPersonalData()
                .withOrder(REQUESTS_MENU_ORDER);
    }

    @Bean
    PrivacyRequests privacyRequests(JdbcClient jdbcClient, AuditLog auditLog, AuditContextProvider contextProvider,
            PlatformTransactionManager transactionManager, ObjectProvider<PrivacyHoldLinks> holds,
            ServerKeys serverKeys, ObjectProvider<RetentionChoices> retention, Clock clock,
            ObjectProvider<WithdrawnContent> withdrawnContents, DataSubjects dataSubjects, ProvisionLedger ledger) {
        return new PrivacyRequests(new PrivacyRequestRepository(jdbcClient), auditLog, contextProvider,
                new TransactionTemplate(transactionManager), holdLinks(holds),
                new KeyedHasher(serverKeys, REQUESTER_KEY_PURPOSE), recordRetention(retention), clock,
                () -> withdrawnContents.orderedStream()
                        .toList(),
                dataSubjects, ledger);
    }

    /** 정보주체 요구의 운영 알림 메일. 메일을 쓸 수 없는 구성에서는 점검 알림만 뜬다. */
    @Bean
    PrivacyRequestAlerts privacyRequestAlerts(PrivacyRequests requests, JdbcClient jdbcClient,
            ObjectProvider<RepeatedOpsAlerts> opsAlerts, Clock clock) {
        return new PrivacyRequestAlerts(requests, new PrivacyRequestRepository(jdbcClient), opsAlerts.getIfAvailable(),
                clock);
    }

    @Bean
    PrivacyIncidents privacyIncidents(JdbcClient jdbcClient, AuditLog auditLog, AuditContextProvider contextProvider,
            PlatformTransactionManager transactionManager, ObjectProvider<PrivacyHoldLinks> holds,
            ObjectProvider<SiteLegalProfiles> legal, ObjectProvider<RepeatedOpsAlerts> opsAlerts,
            ObjectProvider<IncidentNoticeChannel> channels, ObjectProvider<RetentionChoices> retention, Clock clock) {
        BooleanSupplier sensitive = () -> {
            SiteLegalProfiles profiles = legal.getIfAvailable();
            return profiles == null || profiles.current()
                    .sensitive();
        };
        return new PrivacyIncidents(new PrivacyIncidentRepository(jdbcClient), auditLog, contextProvider,
                new TransactionTemplate(transactionManager), holdLinks(holds), sensitive, opsAlerts.getIfAvailable(),
                () -> channels.orderedStream()
                        .toList(),
                recordRetention(retention), clock);
    }

    /** 침해사고 기록. 유출 사고와 연결하고 같은 보관 기간을 쓰므로 여기에서 함께 등록한다. */
    @Bean
    IntrusionIncidents intrusionIncidents(JdbcClient jdbcClient, AuditLog auditLog,
            AuditContextProvider contextProvider, PlatformTransactionManager transactionManager,
            ObjectProvider<PrivacyHoldLinks> holds, ObjectProvider<RepeatedOpsAlerts> opsAlerts,
            ObjectProvider<RetentionChoices> retention, Clock clock) {
        return new IntrusionIncidents(new IntrusionIncidentRepository(jdbcClient), new PrivacyIncidentIntrusionLinks(
                jdbcClient, auditLog), auditLog, contextProvider, new TransactionTemplate(transactionManager),
                holdLinks(
                        holds),
                opsAlerts.getIfAvailable(), recordRetention(retention), clock);
    }

    /** 등록된 정보주체 종류({@link DataSubjectKind} 빈). */
    @Bean
    DataSubjects dataSubjects(ObjectProvider<DataSubjectKind> kinds, MessageSource messages) {
        return new DataSubjects(() -> kinds.orderedStream()
                .toList(), messages);
    }

    /** 폼 제출 종류: 공개 폼이 있는 구성에서. 찾기·묶음(폼, 제출 기간)·파기 확인. */
    @Bean
    @ConditionalOnBean(PublicForms.class)
    DataSubjectKind formSubmissionDataSubjectKind(JdbcClient jdbcClient, PublicForms forms,
            MessageSource messages) {
        return FormSubmissionSubjects.kind(jdbcClient, forms, messages);
    }

    @Bean
    ProvisionLedger provisionLedger(JdbcClient jdbcClient, AuditLog auditLog, AuditContextProvider contextProvider,
            PlatformTransactionManager transactionManager, ObjectProvider<PrivacyHoldLinks> holds,
            DataSubjects dataSubjects, ProvisionRecipients recipients, ObjectProvider<RetentionChoices> retention,
            Clock clock) {
        return new ProvisionLedger(new ProvisionLedgerRepository(jdbcClient), auditLog, contextProvider,
                new TransactionTemplate(transactionManager), holdLinks(holds), dataSubjects, recipients,
                recordRetention(retention), clock);
    }

    /** 제공받는 자 목록. 끝난 항목은 끝난 날 + 기록 보관 해 수 뒤에 지운다. */
    @Bean
    ProvisionRecipients provisionRecipients(JdbcClient jdbcClient, AuditLog auditLog,
            AuditContextProvider contextProvider, PlatformTransactionManager transactionManager,
            DataSubjects dataSubjects, ObjectProvider<RetentionChoices> retention, Clock clock) {
        return new ProvisionRecipients(new ProvisionRecipientRepository(jdbcClient), auditLog, contextProvider,
                new TransactionTemplate(transactionManager), dataSubjects, recordRetention(retention), clock);
    }

    /**
     * 처리방침의 사실: 쓰는 중인 제공받는 자 목록 항목의 버전. 항목을 더하거나 고치거나 끝내면 시행 중인 처리방침에 "갱신 필요"가 뜬다.
     */
    @Bean
    PolicyFactProvider provisionRecipientPolicyFacts(ProvisionRecipients recipients) {
        return recipients::facts;
    }

    /** 처리방침 초안의 "제3자 제공" 절 등에 적을 제공받는 자. */
    @Bean
    PolicyRecipientSource provisionRecipientPolicySource(ProvisionRecipients recipients) {
        return recipients::policyRecipients;
    }

    /**
     * 정보주체 요구, 유출 사고, 제공 대장을 처리가 끝난 뒤 보관하는 기간: 사이트가 고른 값. 운영 주체의 법적 성격의 구성이 없는 좁은 테스트 구성에서는 권장값이다(운영 앱에는 늘 있다).
     */
    private static Period recordRetention(ObjectProvider<RetentionChoices> retention) {
        RetentionChoices choices = retention.getIfAvailable();
        return choices == null
                ? Period.ofYears(RetentionChoices.RECOMMENDED_RECORD_YEARS)
                : choices.processingRecords();
    }

    /** 유출 통지문. 메일 발송이 있는 구성에서만: 통지문은 메일과 홈페이지 게시문을 함께 만든다. */
    @Bean
    @ConditionalOnBean({MailComposer.class, MailOutbox.class, MailTestSends.class})
    IncidentNoticeDrafts incidentNoticeDrafts(JdbcClient jdbcClient, PrivacyIncidents incidents,
            MailComposer composer, MailOutbox outbox, MailTestSends testSends, KaslLocales locales,
            ObjectProvider<PolicyContacts> contacts, ObjectProvider<ExposureService> exposures, AuditLog auditLog,
            AuditContextProvider contextProvider, PlatformTransactionManager transactionManager,
            MessageSource messages, Clock clock) {
        ExposureDetector detector = new ExposureDetector(clock);
        return new IncidentNoticeDrafts(new IncidentNoticeDraftRepository(jdbcClient), incidents,
                new IncidentNoticeDraftGenerator(messages), new IncidentNoticeMail(composer, outbox, messages),
                testSends, locales, () -> organization(contacts.getIfAvailable()), fields -> {
                    ExposureService found = exposures.getIfAvailable();
                    return found == null ? detector.certainNumbers(fields, Set.of()) : found.certainNumbers(fields);
                }, auditLog, contextProvider, new TransactionTemplate(transactionManager), clock);
    }

    /** 유출 통지의 이메일을 전송하지 못한 사람 찾기. 메일 발송이 있는 구성에서만. */
    @Bean
    @ConditionalOnBean(MailOutbox.class)
    IncidentMailFailures incidentMailFailures(JdbcClient jdbcClient, PrivacyIncidents incidents,
            ObjectProvider<IncidentNoticeChannel> channels, MailOutbox outbox, DataSubjects dataSubjects) {
        return new IncidentMailFailures(incidents, new IncidentNoticeDraftRepository(jdbcClient), () -> channels
                .orderedStream()
                .toList(), outbox, dataSubjects);
    }

    /** 통지문에 적을 개인정보처리자. 처리방침의 연락처가 없는 좁은 구성이면 비워 두고 화면이 묻는다. */
    private static IncidentNoticeDrafts.Organization organization(@Nullable PolicyContacts contacts) {
        if (contacts == null) {
            return new IncidentNoticeDrafts.Organization(null, new OfficerContact(null, null, false, null, null));
        }
        PolicyContactsView view = contacts.view();
        return new IncidentNoticeDrafts.Organization(present(view.processorName()), new OfficerContact(present(view
                .officerDepartment()), present(view.officerName()), view.noDepartment(), present(view.officerPhone()),
                present(view.officerEmail())));
    }

    private static @Nullable String present(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    /** 폼 제출자 메일 경로. 공개 폼이 있는 구성에서만. */
    @Bean
    @ConditionalOnBean({IncidentNoticeDrafts.class, PublicForms.class, FormSubmissionService.class})
    FormIncidentChannel formIncidentChannel(PublicForms forms, FormSubmissionService submissions,
            PrivacyIncidents incidents, IncidentNoticeDrafts drafts, JdbcClient jdbcClient, AuditLog auditLog,
            PlatformTransactionManager transactionManager, MessageSource messages) {
        return new FormIncidentChannel(forms, submissions, incidents, drafts, jdbcClient, auditLog,
                new TransactionTemplate(transactionManager), messages);
    }

    @Bean
    WeeklyCountProvider privacyRequestWeeklyCounts(PrivacyRequests requests) {
        // 대시보드의 "이번 주": 정보주체 요구 메뉴를 볼 수 있는 관리자에게 이번 주에 받아 적은 요구의 수
        return (admin, since) -> admin.has(PrivacyFeature.REQUESTS_MENU, PermissionAction.VIEW)
                ? List.of(new WeeklyCount("privacy-requests", "kasl.review.weekly.privacy-requests",
                        requests.receivedSince(since), "privacy-requests"))
                : List.of();
    }

    /**
     * 점검 알림: 정보주체 요구의 답할 기한이 다가왔거나 지났다, 1년 넘게 열린 요구가 있다. 지난 것이 있으면 그것을, 없으면 다가온 것을 알린다. 지금 보류가 묶는 요구만 남았으면 사유가
     * {@code hold-*}다(최고관리자가 처리한다. 글은 담당자도 보므로 보류를 드러내지 않는다).
     */
    @Bean
    ReviewAlertProvider privacyRequestAlertProvider(PrivacyRequests requests) {
        return ReviewAlertProvider.of(CoreReviewAlertType.class, () -> {
            PrivacyRequests.Due due = requests.due();
            List<ReviewAlert> alerts = new ArrayList<>();
            LocalDate earliest = due.earliest();
            String prefix = due.holdOnly() ? "hold-" : "";
            if (earliest != null && due.overdue() > 0) {
                // 글의 값: 건수, 가장 이른 기한
                alerts.add(new ReviewAlert(CoreReviewAlertType.PRIVACY_REQUEST_DUE, prefix + "overdue", due.overdue(),
                        earliest, List.of(due.overdue(), earliest)));
            } else if (earliest != null && due.soon() > 0) {
                alerts.add(new ReviewAlert(CoreReviewAlertType.PRIVACY_REQUEST_DUE, prefix + "soon", due.soon(),
                        earliest, List.of(due.soon(), earliest)));
            }
            OnlinePrivacyRequests online = requests.onlineNew();
            LocalDate onlineDue = online.earliestDue();
            if (online.count() > 0 && onlineDue != null) {
                // 글의 값: 건수, 가장 이른 기한. 날짜는 화면이 그 언어의 표기로 바꾼다
                alerts.add(new ReviewAlert(CoreReviewAlertType.PRIVACY_REQUEST_ONLINE_NEW, "new", online.count(),
                        onlineDue, List.of(online.count(), onlineDue)));
            }
            if (due.longOpen() > 0) {
                alerts.add(ReviewAlert.counted(CoreReviewAlertType.PRIVACY_REQUEST_LONG_OPEN, "open", due
                        .longOpen()));
            }
            return alerts;
        });
    }

    /**
     * 점검 알림: 유출 사고의 통지 기한(72시간), 기한이 다가오는데 늦어지는 통지 이메일의 전송, 신고, 침해사고 신고. 지난 것이 있으면 그것을, 없으면 남은 것을 알린다.
     */
    @Bean
    ReviewAlertProvider privacyIncidentAlertProvider(PrivacyIncidents incidents) {
        return ReviewAlertProvider.of(CoreReviewAlertType.class, () -> {
            PrivacyIncidents.Due due = incidents.due();
            List<ReviewAlert> alerts = new ArrayList<>();
            addDue(alerts, CoreReviewAlertType.PRIVACY_INCIDENT_NOTICE_DUE, "soon", due.noticeSoon(), due
                    .noticeOverdue(), due.noticeEarliest());
            addDue(alerts, CoreReviewAlertType.PRIVACY_INCIDENT_NOTICE_DUE, "mail-delayed", due.mailDelayed(), 0, due
                    .mailDelayedEarliest());
            if (due.mailFailed() > 0) {
                alerts.add(ReviewAlert.counted(CoreReviewAlertType.PRIVACY_INCIDENT_NOTICE_DUE, "mail-failed", due
                        .mailFailed()));
            }
            addDue(alerts, CoreReviewAlertType.PRIVACY_INCIDENT_REPORT_PENDING, "pending", due.reportPending(), due
                    .reportOverdue(), due.reportEarliest());
            addDue(alerts, CoreReviewAlertType.PRIVACY_INCIDENT_INTRUSION_REPORT_PENDING, "pending", due
                    .intrusionPending(), due.intrusionOverdue(), due.intrusionEarliest());
            return alerts;
        });
    }

    /**
     * 점검 알림: 침해사고의 신고(24시간)와 후속 조치(이용자 통지, 피해구제 사항 제출). 이용자 통지는 "지체 없이"라 기한을 기록하지 않는다.
     */
    @Bean
    ReviewAlertProvider intrusionIncidentAlertProvider(IntrusionIncidents incidents) {
        return ReviewAlertProvider.of(CoreReviewAlertType.class, () -> {
            IntrusionIncidents.Due due = incidents.due();
            List<ReviewAlert> alerts = new ArrayList<>();
            addDue(alerts, CoreReviewAlertType.INTRUSION_INCIDENT_REPORT_PENDING, "pending", due.reportPending(), due
                    .reportOverdue(), due.reportEarliest());
            CoreReviewAlertType followUp = CoreReviewAlertType.INTRUSION_INCIDENT_FOLLOW_UP;
            if (due.noticePending() > 0) {
                alerts.add(ReviewAlert.counted(followUp, "notice", due.noticePending()));
            }
            LocalDate relief = due.reliefEarliest();
            if (relief != null) {
                int count = due.reliefOverdue() > 0 ? due.reliefOverdue() : due.reliefPending();
                // 글의 값: 건수, 가장 이른 기한. 날짜는 화면이 그 언어의 표기로 변경한다
                alerts.add(new ReviewAlert(followUp, due.reliefOverdue() > 0 ? "relief-overdue" : "relief", count,
                        relief, List.of(count, relief)));
            }
            if (due.reliefUndated() > 0) {
                alerts.add(ReviewAlert.counted(followUp, "relief-undated", due.reliefUndated()));
            }
            return alerts;
        });
    }

    private static void addDue(List<ReviewAlert> alerts, CoreReviewAlertType type, String pendingReason, int pending,
            int overdue, @Nullable Instant earliest) {
        if (earliest == null || pending + overdue == 0) {
            return;
        }
        LocalDate dueOn = LocalDate.ofInstant(earliest, KstTime.ZONE);
        String text = KstTime.format(earliest, KaslLocales.ADMIN_LOCALE);
        // 글의 값: 건수, 가장 이른 기한(시각)
        if (overdue > 0) {
            alerts.add(new ReviewAlert(type, "overdue", overdue, dueOn, List.of(overdue, text)));
        } else {
            alerts.add(new ReviewAlert(type, pendingReason, pending, dueOn, List.of(pending, text)));
        }
    }

    private static Supplier<PrivacyHoldLinks> holdLinks(ObjectProvider<PrivacyHoldLinks> holds) {
        return () -> holds.getIfAvailable(() -> PrivacyHoldLinks.NONE);
    }

    /**
     * 웹 서버가 뜨는 앱 모드의 관리 API.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class WebConfiguration {

        @Bean
        PrivacyRequestController privacyRequestController(PrivacyRequests requests, MessageSource messages,
                TypeNames typeNames) {
            return new PrivacyRequestController(requests, messages, typeNames);
        }

        /** 방문자의 홈페이지 요구 API. */
        @Bean
        PrivacyRequestPublicController privacyRequestPublicController(PrivacyRequests requests,
                MessageSource messages) {
            return new PrivacyRequestPublicController(requests, messages);
        }

        /**
         * 홈페이지 요구 제출을 "{@code /api/public}은 GET만" 규칙의 예외로 연다. 공개 폼 제출과 같게 CSRF를 검사하고 IP별 횟수를 제한한다.
         */
        @Bean
        PublicEndpointProvider privacyRequestPublicEndpoints() {
            return () -> List.of(PublicEndpoint.of(HttpMethod.POST, PrivacyRequestPublicController.SUBMIT,
                    RateLimitPolicy.of(PrivacyFeature.ONLINE_REQUEST_LIMIT_KIND, PrivacyFeature.ONLINE_REQUEST_LIMIT,
                            PrivacyFeature.ONLINE_REQUEST_WINDOW)));
        }

        @Bean
        PrivacyIncidentController privacyIncidentController(PrivacyIncidents incidents,
                ObjectProvider<IncidentNoticeDrafts> drafts, ObjectProvider<IncidentNoticeChannel> channels,
                MessageSource messages) {
            return new PrivacyIncidentController(incidents, drafts::getIfAvailable, () -> channels.orderedStream()
                    .toList(), messages);
        }

        @Bean
        IntrusionIncidentController intrusionIncidentController(IntrusionIncidents incidents, Clock clock) {
            return new IntrusionIncidentController(incidents, clock);
        }

        /** 유출 통지문 API. 메일 발송이 없는 구성이면 404다. */
        @Bean
        IncidentNoticeDraftController incidentNoticeDraftController(ObjectProvider<IncidentNoticeDrafts> drafts) {
            return new IncidentNoticeDraftController(drafts::getIfAvailable);
        }

        /** 유출 통지의 이메일을 전송하지 못한 사람 API. 메일 발송이 없는 구성이면 404다. */
        @Bean
        IncidentMailFailureController incidentMailFailureController(ObjectProvider<IncidentMailFailures> failures,
                AuditLog auditLog) {
            return new IncidentMailFailureController(failures::getIfAvailable, auditLog);
        }

        /** 폼 메일 경로 API. 경로 빈은 바깥 설정에 있어 늦게 찾는다(없는 구성이면 404). */
        @Bean
        FormIncidentNoticeController formIncidentNoticeController(ObjectProvider<FormIncidentChannel> channel) {
            return new FormIncidentNoticeController(channel::getIfAvailable);
        }

        /**
         * 시작 검사: 동의를 이 사이트에서 받는 목록 항목의 정보주체 종류에 동의 확인이 붙어 있는지. DB의 상태라 컴파일로 알 수 없다.
         */
        @Bean
        SmartInitializingSingleton provisionConsentKindCheck(ProvisionRecipients recipients) {
            return recipients::requireConsentKinds;
        }

        @Bean
        ProvisionLedgerController provisionLedgerController(ProvisionLedger ledger, MessageSource messages) {
            return new ProvisionLedgerController(ledger, messages);
        }

        @Bean
        DataSubjectController dataSubjectController(DataSubjects dataSubjects, ProvisionLedger ledger,
                PrivacyRequests requests, AdminPermissionEvaluator evaluator, AuditLog auditLog,
                TypeNames typeNames) {
            return new DataSubjectController(dataSubjects, ledger, requests, evaluator, auditLog, typeNames);
        }

        /** 정보주체 종류의 이름이 겹치지 않는지, 찾기·파기 확인·세기가 실제 DB에서 도는지 시작할 때 본다. 틀린 파기 확인은 밤 작업이 연결을 지우게 한다. */
        @Bean
        SmartInitializingSingleton dataSubjectKindCheck(DataSubjects dataSubjects) {
            return dataSubjects::verify;
        }
    }
}
