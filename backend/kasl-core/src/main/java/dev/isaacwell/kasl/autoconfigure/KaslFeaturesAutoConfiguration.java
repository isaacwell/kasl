package dev.isaacwell.kasl.autoconfigure;

import org.jspecify.annotations.Nullable;
import dev.isaacwell.kasl.accessibility.internal.AccessibilityMarkController;
import dev.isaacwell.kasl.accessibility.internal.AccessibilityMarkLayoutData;
import dev.isaacwell.kasl.accessibility.internal.AccessibilityMarkPublicController;
import dev.isaacwell.kasl.accessibility.internal.AccessibilityMarkRepository;
import dev.isaacwell.kasl.accessibility.internal.AccessibilityMarks;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminMenu;
import dev.isaacwell.kasl.auth.AdminMenuGroup;
import dev.isaacwell.kasl.auth.AdminMenuProvider;
import dev.isaacwell.kasl.auth.internal.AuthSettings;
import dev.isaacwell.kasl.compliance.ComplianceCheckProvider;
import dev.isaacwell.kasl.files.FileOwnerType;
import dev.isaacwell.kasl.files.LinkedImages;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.forms.EnforcedPrivacyPolicy;
import dev.isaacwell.kasl.forms.FormMembers;
import dev.isaacwell.kasl.forms.FormReplies;
import dev.isaacwell.kasl.forms.internal.FormSubmissionService;
import dev.isaacwell.kasl.forms.PublicForm;
import dev.isaacwell.kasl.forms.PublicFormContacts;
import dev.isaacwell.kasl.forms.PublicFormHandler;
import dev.isaacwell.kasl.forms.internal.FormAdminController;
import dev.isaacwell.kasl.forms.internal.FormMails;
import dev.isaacwell.kasl.forms.internal.FormPublicController;
import dev.isaacwell.kasl.forms.internal.FormReplayHandler;
import dev.isaacwell.kasl.forms.internal.FormSubmissionRepository;
import dev.isaacwell.kasl.forms.internal.PublicFormHandlers;
import dev.isaacwell.kasl.forms.internal.PublicForms;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.popupzone.PopupZone;
import dev.isaacwell.kasl.popupzone.internal.PopupZoneAdminController;
import dev.isaacwell.kasl.popupzone.internal.PopupZoneItemEntity;
import dev.isaacwell.kasl.popupzone.internal.PopupZoneItemRepository;
import dev.isaacwell.kasl.popupzone.internal.PopupZonePublicController;
import dev.isaacwell.kasl.publishing.AdminPurgeCheck;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.review.WeeklyCount;
import dev.isaacwell.kasl.review.WeeklyCountProvider;
import dev.isaacwell.kasl.security.ClientIpResolver;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.PublicEndpoint;
import dev.isaacwell.kasl.security.PublicEndpointProvider;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.trash.Trash;
import dev.isaacwell.kasl.viewcount.ViewCounts;
import dev.isaacwell.kasl.web.internal.AdminThemeController;
import dev.isaacwell.kasl.web.internal.AdminThemes;
import java.time.Clock;
import dev.isaacwell.kasl.forms.internal.FormPurgeAlerts;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.review.ReviewAlertProvider;
import dev.isaacwell.kasl.review.internal.CoreReviewAlertType;
import dev.isaacwell.kasl.status.RepeatedOpsAlerts;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import dev.isaacwell.kasl.retention.RetentionHolds;
import java.util.Set;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 공개 화면에 쓰는 코어 기능의 자동 구성: 팝업존, 웹 접근성 인증마크, 공개 폼, 조회수 ({@code docs/recipes/README.md} "코어가 제공하는 기능").
 *
 * <p>
 * 서비스 빈은 웹 서버가 없는 실행 모드(서버 명령)에도 만든다: 사이트의 서비스가 이들을 주입받고, 복원 뒤 다시 적용이 폼 제출의 파기를 다시 실행한다. API는 앱 모드에서만 등록한다. 예약 작업은
 * {@link KaslSchedulingAutoConfiguration}이 등록한다.
 */
@AutoConfiguration(after = {KaslSettingsAutoConfiguration.class, KaslContentAutoConfiguration.class,
        KaslAuthAutoConfiguration.class,
        KaslMailAutoConfiguration.class, KaslReplayAutoConfiguration.class,
        KaslRateLimitAutoConfiguration.class}, before = {
                KaslSecurityAutoConfiguration.class, KaslSchedulingAutoConfiguration.class})
@ConditionalOnBean({Trash.class, MailOutbox.class})
public class KaslFeaturesAutoConfiguration {

    /** 공개 폼 제출의 횟수 제한 종류. */
    static final String FORM_SUBMIT_LIMIT_KIND = "form-submit";

    /** 답변 링크 열기의 횟수 제한 종류. */
    static final String FORM_REPLY_VIEW_LIMIT_KIND = "form-reply-view";

    /** 답변 링크 다시 받기의 횟수 제한 종류. */
    static final String FORM_REPLY_LINKS_LIMIT_KIND = "form-reply-links";

    // ---- 팝업존 ----

    @Bean
    AdminMenu popupZoneMenu() {
        return AdminMenu.core(PopupZone.TYPE, "kasl.popupzone.menu", AdminMenuGroup.CONTENT, PermissionAction.VIEW,
                PermissionAction.CREATE, PermissionAction.UPDATE, PermissionAction.DELETE)
                .withOrder(100);
    }

    /**
     * 팝업존 공지의 콘텐츠 종류. 휴지통(목록·복구·영구 삭제)과 복원 뒤 다시 적용이 이 등록으로 테이블을 다룬다.
     */
    @Bean
    ContentType<PopupZoneItemEntity> popupZoneContent() {
        return ContentType.of(PopupZone.TYPE, PopupZoneItemEntity.class, PopupZone.TYPE, "kasl.popupzone.label",
                PopupZoneItemEntity::getTitle)
                // 팝업존은 첫 화면에 누구나 보는 공지다. 공개 검색에는 넣지 않는다
                .publicContent();
    }

    @Bean
    FileOwnerType popupZoneFiles() {
        return FileOwnerType.of(PopupZone.TYPE, PopupZone.TYPE);
    }

    @Bean
    PopupZone popupZone(PopupZoneItemRepository repository, Trash trash, StoredFiles files, LinkedImages images,
            AuditLog auditLog, KaslLocales locales, KaslProperties properties, Clock clock) {
        return new PopupZone(repository, trash, files, images, auditLog, locales, properties.popupZone()
                .placements(), clock);
    }

    // ---- 관리자 화면의 로고와 대표 색 ----

    /** 관리자 로고의 소유자 종류. 메뉴가 없는 최고관리자 전용 설정이라 최고관리자만 붙이고 미리 본다. */
    @Bean
    FileOwnerType adminLogoFiles() {
        return FileOwnerType.superAdminOnly(AdminThemes.TYPE);
    }

    @Bean
    @ConditionalOnBean(Settings.class)
    AdminThemes adminThemes(Settings settings, StoredFiles files, LinkedImages images, AuditLog auditLog) {
        return new AdminThemes(settings, files, images, auditLog);
    }

    // ---- 웹 접근성 인증마크 ----

    /** 마크 그림의 소유자 종류. 메뉴가 없는 최고관리자 전용 기능이라 최고관리자만 미리 본다. */
    @Bean
    FileOwnerType accessibilityMarkFiles() {
        return FileOwnerType.superAdminOnly(AccessibilityMarks.TYPE);
    }

    @Bean
    AccessibilityMarks accessibilityMarks(JdbcClient jdbcClient, StoredFiles files, LinkedImages images,
            AuditLog auditLog,
            MessageSource messages, ObjectProvider<RepeatedOpsAlerts> opsAlerts, Clock clock) {
        return new AccessibilityMarks(new AccessibilityMarkRepository(jdbcClient), files, images, auditLog, messages,
                opsAlerts.getIfAvailable(), clock);
    }

    /** 점검 알림: 만료가 다가왔거나 지난 인증마크. 최고관리자만 본다. */
    @Bean
    ReviewAlertProvider accessibilityMarkAlertProvider(AccessibilityMarks marks) {
        return ReviewAlertProvider.of(CoreReviewAlertType.class, marks::reviewAlerts);
    }

    // ---- 조회수 ----

    @Bean
    ViewCounts viewCounts(JdbcClient jdbcClient, PlatformTransactionManager transactionManager,
            ObjectProvider<ClientIpResolver> clientIpResolver, Clock clock) {
        return new ViewCounts(jdbcClient, transactionManager, clientIpResolver.getIfAvailable(), clock);
    }

    // ---- 공개 폼 ----

    /**
     * 등록된 공개 폼. 정의가 규칙에 어긋나거나(계약 근거에 분류·사유 없음 등) 이름이 겹치거나 폼 정의의 메시지 키(이름·목적·항목 레이블·도움말·선택지 등)가 사전에 없으면 여기서 시작을 막는다.
     */
    @Bean
    PublicForms publicForms(ObjectProvider<PublicForm> forms, MessageSource messages, KaslLocales locales) {
        PublicForms registered = new PublicForms(forms.orderedStream()
                .toList());
        registered.requireMessages(messages, locales.defaultLocale());
        return registered;
    }

    /**
     * 공개 폼의 권장 값 검사: "계약 체결 과정" 폼의 보유 기간이 30일보다 길면 경고한다.
     */
    @Bean
    ComplianceCheckProvider publicFormComplianceChecks(PublicForms forms) {
        return forms::complianceChecks;
    }

    /**
     * 폼마다의 관리자 메뉴("개인정보 처리" 메뉴).
     */
    @Bean
    AdminMenuProvider publicFormAdminMenus(PublicForms forms) {
        return forms::adminMenus;
    }

    @Bean
    FormSubmissionRepository formSubmissionRepository(JdbcClient jdbcClient) {
        return new FormSubmissionRepository(jdbcClient);
    }

    @Bean
    FormMails formMails(MailOutbox outbox, MailComposer composer, MessageSource messages, KaslLocales locales,
            AuthSettings authSettings) {
        return new FormMails(outbox, composer, messages, locales, authSettings.baseUrl());
    }

    /**
     * 답변하는 폼의 문의한 사람 쪽. 회원 모듈의 연결 지점({@link FormMembers})은 부를 때 찾는다(회원 모듈이 없으면 모든 문의가 비회원의 것이다).
     */
    @Bean
    FormReplies formReplies(PublicForms forms, FormSubmissionRepository repository, FormMails mails,
            MessageSource messages, KaslLocales locales, RateLimiter rateLimiter,
            KaslProperties properties, ObjectProvider<FormMembers> members,
            PlatformTransactionManager transactionManager, Clock clock) {
        return new FormReplies(forms, repository, mails, messages, locales, rateLimiter, properties.forms()
                .replyLinkPerAddressDay(), members::getIfAvailable, new TransactionTemplate(transactionManager), clock);
    }

    /**
     * 사이트가 등록한 접수 처리기. 등록하지 않은 폼을 가리키거나 한 폼에 둘이면 시작을 막는다.
     */
    @Bean
    PublicFormHandlers publicFormHandlers(PublicForms forms, ObjectProvider<PublicFormHandler> handlers) {
        return new PublicFormHandlers(forms, () -> handlers.orderedStream()
                .toList());
    }

    /**
     * 처리방침 기능은 이 구성보다 뒤에 켜지므로 시행 중인 처리방침의 출처는 부를 때 찾는다. 처리방침 기능이 없으면 시행 중인 처리방침이 없는 것이다.
     */
    @Bean
    FormSubmissionService formSubmissions(PublicForms forms, PublicFormHandlers handlers,
            FormSubmissionRepository repository, AuditLog auditLog,
            ReplayLog replayLog, FormMails mails, FormReplies replies, MessageSource messages,
            ObjectProvider<EnforcedPrivacyPolicy> policies, ObjectProvider<PublicFormContacts> contacts,
            ObjectProvider<RetentionHolds> retentionHolds,
            Clock clock) {
        EnforcedPrivacyPolicy policy = () -> {
            EnforcedPrivacyPolicy registered = policies.getIfAvailable();
            return registered == null ? null : registered.current();
        };
        // 사업자 정보와 처리방침 기능도 뒤에 켜지므로 부를 때 찾는다. 저장한 연락처가 있는 첫 번째 것을 쓴다
        PublicFormContacts savedContacts = () -> {
            for (PublicFormContacts source : contacts.orderedStream()
                    .toList()) {
                PublicFormContacts.Contact contact = source.current();
                if (contact != null) {
                    return contact;
                }
            }
            return null;
        };
        // 자동 삭제 보류: 보류가 걸린 제출(직접, 또는 낸 회원에 걸린 보류의 기간 안에 낸 것)은 야간 파기가 건너뛴다. 파기할 때마다 묻는다
        FormSubmissionService.AutoPurge autoPurge = purge -> {
            RetentionHolds holds = retentionHolds.getIfAvailable();
            if (holds == null) {
                return purge.applyAsInt(Set.of());
            }
            return holds.autoDelete(held -> {
                Set<Long> ids = new HashSet<>(held.heldIds(FormSubmissionService.TARGET));
                for (RetentionHolds.MemberScope scope : held.memberScopes()) {
                    ids.addAll(repository.idsByMember(scope.memberId(), scope.from(), scope.until()));
                }
                return purge.applyAsInt(Set.copyOf(ids));
            });
        };
        // 관리자의 파기: "기타" 근거의 보류는 까닭을 받는다. 법적 근거의 보류는 걸 때 사본을 떠 두어 막지 않는다
        FormSubmissionService.PurgeGuard guard = new FormSubmissionService.PurgeGuard() {

            @Override
            public AdminPurgeCheck check(long submissionId, @Nullable Long memberId, Instant submittedAt) {
                RetentionHolds holds = retentionHolds.getIfAvailable();
                return holds == null
                        ? AdminPurgeCheck.FREE
                        : holds.adminDeletionCheck(FormSubmissionService.TARGET, submissionId, memberId, submittedAt);
            }

            @Override
            public void confirm(long submissionId, @Nullable Long memberId, Instant submittedAt,
                    @Nullable String reason) {
                RetentionHolds holds = retentionHolds.getIfAvailable();
                if (holds != null) {
                    holds.confirmAdminDeletion(FormSubmissionService.TARGET, submissionId, memberId, submittedAt,
                            reason);
                }
            }
        };
        return new FormSubmissionService(forms, handlers, repository, auditLog, replayLog, mails, replies, messages,
                policy,
                savedContacts,
                autoPurge,
                guard, clock);
    }

    /** 처리하지 않은 제출이 파기되기 전의 알림. 운영 알림 메일은 쓸 수 있을 때만 보낸다. */
    @Bean
    FormPurgeAlerts formPurgeAlerts(FormSubmissionRepository repository, ObjectProvider<RepeatedOpsAlerts> opsAlerts,
            Clock clock) {
        return new FormPurgeAlerts(repository, opsAlerts.getIfAvailable(), clock);
    }

    @Bean
    WeeklyCountProvider formWeeklyCounts(FormSubmissionService submissions) {
        // 대시보드의 "이번 주": 볼 수 있는 폼에 들어온 제출의 수
        return (admin, since) -> {
            Long count = submissions.receivedSince(admin, since);
            return count == null
                    ? List.of()
                    : List.of(new WeeklyCount("form-submissions", "kasl.review.weekly.form-submissions", count,
                            "forms"));
        };
    }

    /**
     * 점검 알림: 파기가 다가온 처리하지 않은 제출. 폼마다 하나씩 내고 그 폼의 메뉴를 붙인다: 최고관리자는 모두 보고, 그 폼의 메뉴를 볼 수 있는 관리자(제출을 맡은 담당자)는 자기 폼의 것만
     * 대시보드에서 본다(예약 공개 실패와 같은 기준).
     */
    @Bean
    ReviewAlertProvider formPurgeAlertProvider(FormPurgeAlerts purgeAlerts, PublicForms forms,
            MessageSource messages) {
        return ReviewAlertProvider.of(CoreReviewAlertType.class, () -> purgeAlerts.purgeSoonByForm()
                .stream()
                .map(soon -> {
                    Optional<PublicForm> form = forms.find(soon.formKey());
                    String label = form.map(found -> messages.getMessage(found.labelKey(), null, found.labelKey(),
                            KaslLocales.ADMIN_LOCALE))
                            .orElse(soon.formKey());
                    // 글의 값: 건수, 가장 이른 파기 예정일, 폼의 이름. 코드에서 사라진 폼의 제출은 메뉴가 없어 최고관리자만 본다
                    return new ReviewAlert(CoreReviewAlertType.FORM_PURGE_SOON, "waiting", soon.count(),
                            soon.earliestPurgeOn(),
                            List.of(soon.count(), soon.earliestPurgeOn(), label == null ? soon.formKey() : label),
                            form.map(PublicForm::menu)
                                    .orElse(null));
                })
                .toList());
    }

    @Bean
    ReplayHandler formPurgeReplayHandler(FormSubmissionService submissions) {
        return new FormReplayHandler(submissions);
    }

    /**
     * 웹 서버가 뜨는 앱 모드의 API.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class WebConfiguration {

        @Bean
        PopupZoneAdminController popupZoneAdminController(PopupZone popupZone) {
            return new PopupZoneAdminController(popupZone);
        }

        @Bean
        PopupZonePublicController popupZonePublicController(PopupZone popupZone) {
            return new PopupZonePublicController(popupZone);
        }

        @Bean
        AccessibilityMarkController accessibilityMarkController(AccessibilityMarks marks) {
            return new AccessibilityMarkController(marks);
        }

        // 안쪽 설정 클래스의 조건은 바깥 빈이 등록되기 전에 평가된다. 그래서 AdminThemes 대신 그것이 쓰는 설정 저장소를 조건으로 본다
        @Bean
        @ConditionalOnBean(Settings.class)
        AdminThemeController adminThemeController(AdminThemes themes) {
            return new AdminThemeController(themes);
        }

        @Bean
        AccessibilityMarkPublicController accessibilityMarkPublicController(AccessibilityMarks marks,
                KaslLocales locales) {
            return new AccessibilityMarkPublicController(marks, locales);
        }

        /** 인증마크를 모든 공개 페이지의 첫 HTML에 싣는다. */
        @Bean
        AccessibilityMarkLayoutData accessibilityMarkLayoutData(AccessibilityMarkPublicController controller) {
            return new AccessibilityMarkLayoutData(controller);
        }

        @Bean
        FormPublicController formPublicController(FormSubmissionService submissions, FormReplies replies) {
            return new FormPublicController(submissions, replies);
        }

        @Bean
        FormAdminController formAdminController(FormSubmissionService submissions) {
            return new FormAdminController(submissions);
        }

        /**
         * 공개 폼의 제출과 답변 링크: {@code /api/public}의 "GET만" 규칙의 예외. CSRF를 검사하고 방문자 IP별 횟수 제한을 건다. 링크 열기는 토큰을 본문으로 받으려고
         * POST이고(10분 30번), 링크 다시 받기는 메일을 일으키므로 더 좁다(10분 5번, 주소마다의 한도는 따로 있다).
         */
        @Bean
        PublicEndpointProvider formPublicEndpoints(KaslProperties properties) {
            KaslProperties.Forms forms = properties.forms();
            return () -> List.of(
                    PublicEndpoint.of(HttpMethod.POST, FormPublicController.SUBMISSIONS,
                            RateLimitPolicy.of(FORM_SUBMIT_LIMIT_KIND, forms.submitLimit(), forms.submitWindow())),
                    PublicEndpoint.of(HttpMethod.POST, FormPublicController.REPLY_VIEW,
                            RateLimitPolicy.of(FORM_REPLY_VIEW_LIMIT_KIND, 30, Duration.ofMinutes(10))),
                    PublicEndpoint.of(HttpMethod.POST, FormPublicController.REPLY_LINKS,
                            RateLimitPolicy.of(FORM_REPLY_LINKS_LIMIT_KIND, 5, Duration.ofMinutes(10))));
        }
    }
}
