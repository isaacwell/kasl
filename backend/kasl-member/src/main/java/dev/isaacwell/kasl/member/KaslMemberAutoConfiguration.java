package dev.isaacwell.kasl.member;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditActorProvider;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminMenu;
import dev.isaacwell.kasl.auth.AdminMenuGroup;
import dev.isaacwell.kasl.auth.PasskeyRelyingParty;
import dev.isaacwell.kasl.autoconfigure.ConditionalOnAppMode;
import dev.isaacwell.kasl.autoconfigure.KaslAuditAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslAuthAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslEnvironment;
import dev.isaacwell.kasl.autoconfigure.KaslFeaturesAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslFilesAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslMailAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslPolicyAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslPrivacyAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import dev.isaacwell.kasl.autoconfigure.KaslRateLimitAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslReplayAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslReviewAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslSchedulingAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslSecurityAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslSiteAutoConfiguration;
import dev.isaacwell.kasl.compliance.ComplianceCheck;
import dev.isaacwell.kasl.compliance.ComplianceCheckProvider;
import dev.isaacwell.kasl.compliance.SecurityBaseline;
import dev.isaacwell.kasl.exposure.ExposureAuthorNotifier;
import dev.isaacwell.kasl.files.FileOwnerTypes;
import dev.isaacwell.kasl.files.FileUploads;
import dev.isaacwell.kasl.files.HtmlBodies;
import dev.isaacwell.kasl.files.ImageSlots;
import dev.isaacwell.kasl.files.LinkedImages;
import dev.isaacwell.kasl.files.MediaUrls;
import dev.isaacwell.kasl.files.StoredFileOperations;
import dev.isaacwell.kasl.forms.FormReplies;
import dev.isaacwell.kasl.html.VideoProviders;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.MessageBasenames;
import dev.isaacwell.kasl.i18n.TypeNameSource;
import dev.isaacwell.kasl.legal.SiteLegalProfiles;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.mail.MailTestSends;
import dev.isaacwell.kasl.member.internal.ActiveMemberLookup;
import dev.isaacwell.kasl.member.internal.CurrentMemberArgumentResolver;
import dev.isaacwell.kasl.member.internal.MemberAccessInfoController;
import dev.isaacwell.kasl.member.internal.MemberAccounts;
import dev.isaacwell.kasl.member.internal.MemberAdminController;
import dev.isaacwell.kasl.member.internal.MemberAdminService;
import dev.isaacwell.kasl.member.internal.MemberAuthController;
import dev.isaacwell.kasl.member.internal.MemberConsents;
import dev.isaacwell.kasl.member.internal.MemberDormantHolds;
import dev.isaacwell.kasl.member.internal.MemberEditorController;
import dev.isaacwell.kasl.member.internal.MemberEmailChanges;
import dev.isaacwell.kasl.member.internal.MemberEmailCodes;
import dev.isaacwell.kasl.member.internal.MemberExposureNotices;
import dev.isaacwell.kasl.member.internal.MemberExtensions;
import dev.isaacwell.kasl.member.internal.MemberFormInquiries;
import dev.isaacwell.kasl.member.internal.MemberGuardians;
import dev.isaacwell.kasl.member.internal.MemberHoldSnapshots;
import dev.isaacwell.kasl.member.internal.MemberHoldTargetSearch;
import dev.isaacwell.kasl.member.internal.MemberIdentities;
import dev.isaacwell.kasl.member.internal.MemberIncidentChannel;
import dev.isaacwell.kasl.member.internal.MemberIncidentNoticeController;
import dev.isaacwell.kasl.member.internal.MemberInquiryController;
import dev.isaacwell.kasl.member.internal.MemberIpHasher;
import dev.isaacwell.kasl.member.internal.MemberJobs;
import dev.isaacwell.kasl.member.internal.MemberKeepLogins;
import dev.isaacwell.kasl.member.internal.MemberLoginIps;
import dev.isaacwell.kasl.member.internal.MemberMailLimitKeys;
import dev.isaacwell.kasl.member.internal.MemberMails;
import dev.isaacwell.kasl.member.internal.MemberMeController;
import dev.isaacwell.kasl.member.internal.MemberOwnContents;
import dev.isaacwell.kasl.member.internal.MemberPasskeys;
import dev.isaacwell.kasl.member.internal.MemberPepperRotation;
import dev.isaacwell.kasl.member.internal.MemberPolicyVersions;
import dev.isaacwell.kasl.member.internal.MemberProperties;
import dev.isaacwell.kasl.member.internal.MemberReplayHandlers;
import dev.isaacwell.kasl.member.internal.MemberReportParticipants;
import dev.isaacwell.kasl.member.internal.MemberRepository;
import dev.isaacwell.kasl.member.internal.MemberRequestAccess;
import dev.isaacwell.kasl.member.internal.MemberRetentionNoticeRecipient;
import dev.isaacwell.kasl.member.internal.MemberReviewAlertType;
import dev.isaacwell.kasl.member.internal.MemberScheduledSuspensions;
import dev.isaacwell.kasl.member.internal.MemberSecondChecks;
import dev.isaacwell.kasl.member.internal.MemberSessionFilter;
import dev.isaacwell.kasl.member.internal.MemberSessions;
import dev.isaacwell.kasl.member.internal.MemberSocialCallbackPages;
import dev.isaacwell.kasl.member.internal.MemberSocials;
import dev.isaacwell.kasl.member.internal.MemberSuspendedAccess;
import dev.isaacwell.kasl.member.internal.MemberTokens;
import dev.isaacwell.kasl.member.internal.MemberTwoStepAccess;
import dev.isaacwell.kasl.member.internal.MemberTwoSteps;
import dev.isaacwell.kasl.member.internal.MemberUploadController;
import dev.isaacwell.kasl.member.internal.MemberUploadDomains;
import dev.isaacwell.kasl.member.internal.MemberUploadSizes;
import dev.isaacwell.kasl.member.internal.MemberUsageNoticeAdminController;
import dev.isaacwell.kasl.member.internal.MemberUsageNoticeController;
import dev.isaacwell.kasl.member.internal.MemberUsageNoticeLinkController;
import dev.isaacwell.kasl.member.internal.MemberUsageNoticeMeController;
import dev.isaacwell.kasl.member.internal.MemberUsageNotices;
import dev.isaacwell.kasl.member.internal.MemberWithdrawalNotices;
import dev.isaacwell.kasl.member.internal.MemberWithdrawals;
import dev.isaacwell.kasl.member.internal.PasswordHasher;
import dev.isaacwell.kasl.member.internal.PasswordPolicy;
import dev.isaacwell.kasl.member.internal.SignupMode;
import dev.isaacwell.kasl.member.internal.Under14Policy;
import dev.isaacwell.kasl.moderation.ReportLookup;
import dev.isaacwell.kasl.moderation.ReportParticipants;
import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.PolicyFact;
import dev.isaacwell.kasl.policy.PolicyFactProvider;
import dev.isaacwell.kasl.privacy.IncidentNoticeDrafts;
import dev.isaacwell.kasl.privacy.PrivacyIncidents;
import dev.isaacwell.kasl.privacy.ProvisionLedger;
import dev.isaacwell.kasl.replay.ReplayFinisher;
import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.retention.RetentionHoldType;
import dev.isaacwell.kasl.retention.RetentionHolds;
import dev.isaacwell.kasl.retention.RetentionNoticeRecipient;
import dev.isaacwell.kasl.retention.RetentionTables;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.review.ReviewAlertProvider;
import dev.isaacwell.kasl.review.UsageNotices;
import dev.isaacwell.kasl.review.WeeklyCount;
import dev.isaacwell.kasl.review.WeeklyCountProvider;
import dev.isaacwell.kasl.security.Argon2Hashing;
import dev.isaacwell.kasl.security.ClientIpResolver;
import dev.isaacwell.kasl.security.CsrfTokenIssuer;
import dev.isaacwell.kasl.security.DevelopmentSecrets;
import dev.isaacwell.kasl.security.KaslHttpSecurityCustomizer;
import dev.isaacwell.kasl.security.MemberApiAccess;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.PublicEndpoint;
import dev.isaacwell.kasl.security.PublicEndpointProvider;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.security.RequestPaths;
import dev.isaacwell.kasl.security.RequiredSecret;
import dev.isaacwell.kasl.security.RequiredSecretProvider;
import dev.isaacwell.kasl.security.ServerKeys;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.status.RepeatedOpsAlerts;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Validator;
import java.net.URI;
import dev.isaacwell.kasl.sales.TradeRecords;
import java.time.Clock;
import java.time.Duration;
import java.time.Period;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import dev.isaacwell.kasl.audit.AuditNameSource;
import dev.isaacwell.kasl.member.internal.MemberAuditNames;
import dev.isaacwell.kasl.member.internal.MemberDataSubjects;
import dev.isaacwell.kasl.member.internal.MemberProvisionConsents;
import dev.isaacwell.kasl.member.internal.MemberTerminations;
import dev.isaacwell.kasl.member.internal.MemberTermsAgreements;
import dev.isaacwell.kasl.member.internal.MemberTermsInterceptor;
import dev.isaacwell.kasl.privacy.DataSubjectKind;
import dev.isaacwell.kasl.privacy.ProvisionRecipients;
import dev.isaacwell.kasl.web.ReservedNames;

/**
 * 회원 모듈의 자동 구성. 사이트가 {@code kasl-member}를 의존성에 넣으면 켜진다: {@code /api/member/**}, 회원 세션, 회원 관리 메뉴와 API, 메일, 예약 작업, 유출 통지
 * 발송 ({@code docs/recipes/modules.md} "회원").
 *
 * <p>
 * 테이블은 {@code migrate} 모드가 {@code db/kasl-member}에서 만든다. 코어의 필터 체인에는 {@link KaslHttpSecurityCustomizer}(회원 세션 필터),
 * {@link MemberApiAccess}(회원 로그인 필수), {@link PublicEndpointProvider}(로그인 없이 부르는 가입·로그인 API)로 끼운다. 사이트에는 보안 설정이 없다.
 */
@AutoConfiguration(after = {KaslAuditAutoConfiguration.class, KaslAuthAutoConfiguration.class,
        KaslFilesAutoConfiguration.class,
        KaslMailAutoConfiguration.class, KaslPolicyAutoConfiguration.class, KaslRateLimitAutoConfiguration.class,
        KaslReplayAutoConfiguration.class, KaslFeaturesAutoConfiguration.class,
        KaslPrivacyAutoConfiguration.class, KaslSiteAutoConfiguration.class}, before = {
                KaslSecurityAutoConfiguration.class,
                KaslReviewAutoConfiguration.class, KaslSchedulingAutoConfiguration.class})
@ConditionalOnBean({AuditLog.class, MailOutbox.class, RateLimiter.class, ReplayLog.class})
@EnableConfigurationProperties(MemberProperties.class)
class KaslMemberAutoConfiguration {

    /** 문구 사전의 기본 이름. */
    public static final String MESSAGE_BASENAME = "messages/kasl-member";

    /** 관리자 메뉴 "회원 관리"의 순서. */
    public static final int MENU_ORDER = 300;

    /** 비밀번호 페퍼의 설정 이름(비밀 값). */
    public static final String PEPPER_PROPERTY = "kasl.member.password-pepper";

    /** 예전 페퍼의 설정 이름. 뒤에 {@code .<라벨>}이 붙는다. */
    static final String PREVIOUS_PEPPERS_PROPERTY = "kasl.member.previous-peppers";

    /** 본인인증 DI의 HMAC 키의 설정 이름(비밀 값). */
    public static final String IDENTITY_KEY_PROPERTY = "kasl.member.identity.di-hmac-key";

    /** 개발 환경에서 DI의 HMAC 키 설정이 없을 때 쓰는 값. 운영 환경에서는 이 값을 적으면 시작하지 않고, 본인인증을 쓰면 설정이 꼭 있어야 한다. */
    static final String DEVELOPMENT_IDENTITY_KEY = "kasl-development-member-identity-key-not-for-production";

    /** 개발 환경에서 페퍼 설정이 없을 때 쓰는 값. 운영 환경에서는 설정이 꼭 있어야 하고 이 값과 같으면 시작하지 않는다. */
    static final String DEVELOPMENT_PEPPER = "kasl-development-member-pepper-not-for-production";

    private static final int PEPPER_MIN_LENGTH = 32;

    private static final Logger log = LoggerFactory.getLogger(KaslMemberAutoConfiguration.class);

    /** 로그인 잠금의 근거. 법령은 방향만 정하고 숫자는 KASL이 정했다. 관리자와 같은 값이다. */
    private static final String LOGIN_LOCK_BASIS = "KASL 보안 기준(방향: R-SAFE 제5조 ⑥, 숫자는 KASL)";

    private static final String DEVELOPMENT_BASE_URL = "http://localhost:8080";

    private static final RateLimitPolicy LOGIN_POLICY = RateLimitPolicy.of("member-login", 20, Duration.ofMinutes(1));

    private static final RateLimitPolicy AUTH_POLICY = RateLimitPolicy.of("member-auth", 30, Duration.ofMinutes(1));

    private static final RateLimitPolicy MAIL_REQUEST_POLICY = RateLimitPolicy.of("member-mail-request", 10,
            Duration.ofMinutes(10));

    /**
     * 가입 코드의 비교·연장과 가입의 확인된 상태 연장의 IP별 한도: 10분에 30회(세 API가 함께 센다). 코드 하나에는 다섯 번까지만 넣어 볼 수 있고, 이 한도는 한 IP가 여러 코드를 맞혀 보는
     * 것을 막는다.
     */
    private static final RateLimitPolicy CODE_POLICY = RateLimitPolicy.of("member-code", 30, Duration.ofMinutes(10));

    /** 보호자 동의의 본인인증 시작과 결과: IP별로 10분에 20회(두 API가 함께 센다). */
    private static final RateLimitPolicy GUARDIAN_POLICY = RateLimitPolicy.of("member-guardian", 20, Duration
            .ofMinutes(10));

    /**
     * 통지 메일의 "받지 않기" 링크의 확인과 선택: IP별로 10분에 30회(두 API가 함께 센다). 서명은 32바이트라 맞힐 수 없지만, 맞혀 보는 시도가 일으키는 DB 조회를 줄인다.
     */
    private static final RateLimitPolicy USAGE_NOTICE_LINK_POLICY = RateLimitPolicy.of("member-usage-notice-link", 30,
            Duration.ofMinutes(10));

    private static TransactionTemplate transaction(PlatformTransactionManager transactionManager) {
        return new TransactionTemplate(transactionManager);
    }

    // ---- 코어에 알리는 등록 ----

    /** 회원 관리 메뉴. 개인정보 처리 메뉴라 조회·열람이 자동으로 기록된다. 내려받기 동작은 유출 경로가 되므로 두지 않는다. */
    @Bean
    AdminMenu memberMenu() {
        return AdminMenu
                .core(MemberFeature.MENU, "kasl.member.menu", AdminMenuGroup.ENGAGEMENT, PermissionAction.VIEW,
                        PermissionAction.UPDATE, PermissionAction.DELETE)
                .withPersonalData()
                .withOrder(MENU_ORDER);
    }

    @Bean
    MessageBasenames memberMessageBasenames() {
        return () -> List.of(MESSAGE_BASENAME);
    }

    /**
     * 기준이 있는 설정의 검사. 로그인 잠금, 세션, 비밀번호 길이는 KASL 보안 기준이라 느슨하면 앱이 시작하지 않는다. 승인 대기 신청의 보관과 장기 미이용 파기는 법령에 숫자가 없는 권장 값이라
     * 느슨해도 시작 로그와 점검 알림으로 경고만 한다.
     */
    @Bean
    ComplianceCheckProvider memberComplianceChecks(MemberProperties properties) {
        return () -> List.of(
                ComplianceCheck.atMost("kasl.member.login-failure-limit", LOGIN_LOCK_BASIS,
                        properties.loginFailureLimit(), SecurityBaseline.LOGIN_FAILURE_LIMIT)
                        .securityBaseline(),
                ComplianceCheck.atLeast("kasl.member.login-lock-duration", LOGIN_LOCK_BASIS,
                        properties.loginLockDuration(), SecurityBaseline.LOGIN_LOCK_DURATION)
                        .securityBaseline(),
                ComplianceCheck.atMost("kasl.member.session-idle-timeout",
                        "KASL 보안 기준(방향: R-SAFE 제6조 ④, 숫자는 KASL)", properties.sessionIdleTimeout(),
                        SecurityBaseline.MEMBER_SESSION_IDLE_TIMEOUT)
                        .securityBaseline(),
                ComplianceCheck.atLeast("kasl.member.password-min-length",
                        "KASL 보안 기준(T-NIST-63B·T-OWASP-PW, 법령에 숫자 없음)", properties.passwordMinLength(),
                        SecurityBaseline.MEMBER_PASSWORD_MIN_LENGTH)
                        .securityBaseline(),
                ComplianceCheck.atMost("kasl.member.approval-retention",
                        "KASL 권장 값(법령에 일수 없음, 방향: R-PIPA 제15조 ① 4호 해설)", properties.approvalRetention(),
                        MemberProperties.APPROVAL_RETENTION_RECOMMENDED)
                        .recommended(),
                ComplianceCheck.atMost("kasl.member.dormant.period", "KASL 권장 값(장기 미이용 파기는 의무가 아님)",
                        properties.dormant()
                                .period(),
                        MemberProperties.DORMANT_PERIOD_RECOMMENDED)
                        .recommended(),
                ComplianceCheck.atLeast("kasl.member.dormant.notice", "KASL 권장 값(법령에 일수 없음)",
                        properties.dormant()
                                .notice(),
                        MemberProperties.DORMANT_NOTICE_RECOMMENDED)
                        .recommended());
    }

    /** 운영 환경에서 꼭 있어야 하는 비밀 값: 비밀번호 페퍼. */
    @Bean
    RequiredSecretProvider memberRequiredSecrets() {
        return () -> List.of(new RequiredSecret(PEPPER_PROPERTY, "회원 비밀번호 해시의 페퍼"));
    }

    /**
     * 처리방침에 적히는 사실: 가입 방식, 만 14세 미만 가입, 로그인 유지, 장기 미이용 파기, 로그인 IP 기록의 보관 기간. 회원 업로드·본인인증·소셜 로그인과 승인·초대 가입의 보관 기간, 사이트가
     * 가입에 더한 항목은 그 기능을 쓰는 사이트만 낸다.
     */
    @Bean
    PolicyFactProvider memberPolicyFacts(MemberProperties properties, ObjectProvider<IdentityVerifier> verifiers,
            ObjectProvider<SocialLoginProvider> socialProviders, MemberExtensions extensions,
            ObjectProvider<MemberConsentItem> consentItems) {
        // 처리하는 항목을 적지 않은 동의가 있으면 여기서 예외가 나 앱이 시작하지 않는다
        List<PolicyFact> consentFacts = MemberConsents.policyFacts(consentItems.orderedStream()
                .toList());
        return () -> {
            List<PolicyFact> facts = new ArrayList<>();
            // 쓰는 사이트에서만 사실로 낸다: 쓰지 않는 기능 때문에 처리방침이 "갱신 필요"로 뜨지 않게 한다.
            if (properties.upload()
                    .enabled()) {
                facts.add(PolicyFact.of("member.upload", "on"));
            }
            if (properties.upload()
                    .documents()
                    .enabled()) {
                facts.add(PolicyFact.of("member.upload-documents", "on"));
            }
            List<String> identityProviders = verifiers.orderedStream()
                    .map(IdentityVerifier::provider)
                    .sorted()
                    .toList();
            if (!identityProviders.isEmpty()) {
                facts.add(PolicyFact.of("member.identity.providers", String.join(",", identityProviders)));
                facts.add(PolicyFact.of("member.identity.store", properties.identity()
                        .store()
                        .stream()
                        .map(MemberProperties.IdentityItem::name)
                        .sorted()
                        .collect(Collectors.joining(","))));
            }
            List<String> socialKeys = socialProviders.orderedStream()
                    .map(SocialLoginProvider::key)
                    .sorted()
                    .toList();
            if (!socialKeys.isEmpty()) {
                facts.add(PolicyFact.of("member.social.providers", String.join(",", socialKeys)));
            }
            facts.add(PolicyFact.of("member.signup-mode", properties.signupMode()
                    .name()
                    .toLowerCase(Locale.ROOT)));
            // 이용약관의 해지 조항에 적는 날수: 화면이 같은 값으로 지키게 한다
            facts.add(PolicyFact.of("member.termination-opinion-days", Long.toString(MemberTerminations.OPINION_PERIOD
                    .toDays())));
            // 법정대리인 동의를 켰어도 본인인증 업체 연동이 없으면 만 14세 미만 가입을 받지 않는다: 처리방침에는 실제 동작(block)을 적는다
            Under14Policy under14 = properties.under14() == Under14Policy.GUARDIAN_CONSENT
                    && identityProviders.isEmpty() ? Under14Policy.BLOCK : properties.under14();
            facts.add(PolicyFact.of("member.under-14", under14
                    .name()
                    .toLowerCase(Locale.ROOT)
                    .replace('_', '-')));
            if (under14 == Under14Policy.GUARDIAN_CONSENT) {
                // 14세 미만 가입을 받는 사이트만: 법정대리인 동의의 확인 방법(휴대폰 본인인증만)과 "만 14세 미만 확인됨" 계정의
                // 보호자 동의 기한
                facts.add(PolicyFact.of("member.under-14.guardian", "phone-identity;" + properties
                        .guardianRequiredDeadline()));
            }
            // 로그인 유지: 기기에 오래 남는 쿠키와 기기 이름을 두므로 처리방침의 자동 수집 장치 항목에 적는다. 켜고 끄거나 기간을 바꾸면 갱신 필요
            facts.add(PolicyFact.of("member.keep-login", properties.keepLogin()
                    .enabled()
                            ? properties.keepLogin()
                                    .validity()
                                    .toString()
                            : "off"));
            facts.add(PolicyFact.of("member.dormant-purge", properties.dormant()
                    .enabled()
                            ? properties.dormant()
                                    .period()
                                    .toString()
                            : "off"));
            // 이용약관의 탈퇴 조항에 적는 기간: 안내 메일을 보내는 작업과 같은 설정이다
            if (properties.dormant()
                    .enabled()) {
                facts.add(PolicyFact.of("member.dormant-notice", properties.dormant()
                        .notice()
                        .toString()));
            }
            // 승인을 기다리는 가입 신청의 파기 기한: 처리방침의 회원 행에 적는다
            if (properties.signupMode() == SignupMode.APPROVAL) {
                facts.add(PolicyFact.of("member.approval-retention", properties.approvalRetention()
                        .toString()));
            }
            // 초대 가입: 초대받는 사람의 이메일은 가입하거나 초대 기한이 지나면 지운다(kasl.member_invite). 처리방침의 초대 행에 적는다
            if (properties.signupMode() == SignupMode.INVITE) {
                facts.add(PolicyFact.of("member.invite-retention", MemberAdminService.INVITE_VALIDITY.toString()));
            }
            // 새 기기 로그인 알림에 쓰는 IP 기록의 보관 기간: 처리방침의 회원 행에 적는다
            facts.add(PolicyFact.of("member.login-ip-retention", MemberLoginIps.RETENTION.toString()));
            // 사이트가 회원 가입에 더한 항목: 처리방침의 회원 행과 별도 동의 행에 적는다
            facts.addAll(extensions.policyFacts());
            // 사이트가 따로 받는 선택 동의: 처리방침에 동의마다 행을 둔다
            facts.addAll(consentFacts);
            return facts;
        };
    }

    /**
     * 회원 업로드를 켠 사이트의 media 도메인과 이미지 크기 한도 검사. 등록 도메인이 본 사이트와 같거나 회원의 한도가 코어의 한도보다 크면 앱이 시작하지 않는다.
     */
    @Bean
    MemberUploadDomainCheck memberUploadDomainCheck(MemberProperties properties, KaslProperties kaslProperties) {
        if (properties.upload()
                .enabled()) {
            MemberUploadDomains.verify(kaslProperties.site()
                    .baseUrl(),
                    kaslProperties.media()
                            .baseUrl(),
                    kaslProperties.environment() == KaslEnvironment.PRODUCTION);
            MemberUploadSizes.verify(properties.upload()
                    .imageMaxSize(),
                    kaslProperties.files()
                            .imageMaxSize());
        }
        MemberUploadSizes.verifyDocuments(properties.upload()
                .enabled(),
                properties.upload()
                        .documents(),
                kaslProperties.files()
                        .documentMaxSize());
        return new MemberUploadDomainCheck(properties.upload()
                .enabled());
    }

    /**
     * 시작할 때 회원 업로드의 주소 검사를 마쳤다는 표시.
     *
     * @param uploadEnabled
     *            회원 업로드를 켰는지
     */
    record MemberUploadDomainCheck(boolean uploadEnabled) {
    }

    // ---- 서비스 ----

    @Bean
    PasswordHasher memberPasswordHasher(MemberProperties properties, KaslProperties kaslProperties,
            Argon2Hashing argon2) {
        String pepper = pepper(properties, kaslProperties);
        requireUsablePrevious(kaslProperties.environment(), pepper, properties.previousPeppers());
        return new PasswordHasher(pepper, properties.previousPeppers()
                .values(), argon2);
    }

    /** 지금 페퍼. 운영 환경에서 없거나 짧거나 개발용 값이면 앱이 시작하지 않는다. */
    private static String pepper(MemberProperties properties, KaslProperties kaslProperties) {
        String pepper = properties.passwordPepper();
        DevelopmentSecrets.rejectInProduction(kaslProperties.environment(), PEPPER_PROPERTY, pepper,
                DEVELOPMENT_PEPPER);
        if (pepper == null || pepper.isBlank()) {
            if (kaslProperties.environment() == KaslEnvironment.PRODUCTION) {
                throw new IllegalStateException(PEPPER_PROPERTY + "가 없습니다. 운영 환경에서는 꼭 있어야 합니다");
            }
            pepper = DEVELOPMENT_PEPPER;
        }
        if (pepper.length() < PEPPER_MIN_LENGTH) {
            throw new IllegalStateException(PEPPER_PROPERTY + "는 " + PEPPER_MIN_LENGTH + "자 이상이어야 합니다");
        }
        return pepper;
    }

    /** 예전 페퍼가 쓸 수 있는 값인지. 오류 문장에는 설정 이름만 넣는다. */
    private static void requireUsablePrevious(KaslEnvironment environment, String pepper,
            Map<String, String> previous) {
        Map<String, String> propertyByPepperId = new LinkedHashMap<>();
        propertyByPepperId.put(PasswordHasher.pepperIdOf(pepper), PEPPER_PROPERTY);
        previous.forEach((label, value) -> {
            String property = PREVIOUS_PEPPERS_PROPERTY + "." + label;
            DevelopmentSecrets.rejectInProduction(environment, property, value, DEVELOPMENT_PEPPER);
            if (value.length() < PEPPER_MIN_LENGTH) {
                throw new IllegalStateException(property + "가 비었거나 " + PEPPER_MIN_LENGTH
                        + "자보다 짧습니다. 변경하기 전에 " + PEPPER_PROPERTY + "로 사용하던 값을 그대로 지정하세요");
            }
            String same = propertyByPepperId.putIfAbsent(PasswordHasher.pepperIdOf(value), property);
            if (same != null) {
                throw new IllegalStateException(property + "와 " + same
                        + "에 같은 값이 들어 있습니다. 예전 페퍼에는 변경하기 전의 값을, " + PEPPER_PROPERTY
                        + "에는 새로 만든 값을 지정하세요");
            }
        });
    }

    /** 페퍼를 변경한 뒷일: 필요한 예전 페퍼가 있는지, 예전 페퍼를 지워도 되는 때. */
    @Bean
    MemberPepperRotation memberPepperRotation(PasswordHasher hasher, MemberProperties properties,
            JdbcClient jdbcClient, AuditLog auditLog, ObjectProvider<RepeatedOpsAlerts> opsAlerts, Clock clock) {
        Map<String, String> labels = new LinkedHashMap<>();
        properties.previousPeppers()
                .forEach((label, value) -> labels.put(PasswordHasher.pepperIdOf(value), label));
        return new MemberPepperRotation(hasher, labels, properties.abandonedPepperIds(), jdbcClient, auditLog,
                opsAlerts::getIfAvailable, clock);
    }

    /**
     * 설정에 없는 페퍼로 저장한 비밀번호가 남아 있으면 운영 환경에서 시작을 막는다. 서버 명령 모드와 조건 보고 모드에서는 보지 않는다: 문제를 살피는 명령까지 막지 않는다.
     */
    @Bean
    @ConditionalOnAppMode
    SmartInitializingSingleton memberPepperStartupCheck(MemberPepperRotation rotation,
            KaslProperties kaslProperties) {
        return () -> rotation.checkAtStart(kaslProperties.environment() == KaslEnvironment.PRODUCTION);
    }

    /**
     * DB에 두는 IP 해시의 키. 운영 비밀 값을 늘리지 않게 비밀번호 페퍼에서 용도를 나눠 파생한다. 설정에 남겨 둔 이전 페퍼의 해시도 함께 찾는다.
     */
    @Bean
    MemberIpHasher memberIpHasher(MemberProperties properties, KaslProperties kaslProperties) {
        return new MemberIpHasher(pepper(properties, kaslProperties), properties.previousPeppers()
                .values());
    }

    @Bean
    PasswordPolicy memberPasswordPolicy(MemberProperties properties, MailComposer composer) {
        return new PasswordPolicy(properties.passwordMinLength(), composer.siteHost());
    }

    @Bean
    MemberRepository memberRepository(JdbcClient jdbcClient) {
        return new MemberRepository(jdbcClient);
    }

    /** 정보주체 종류 {@code member}: 제공 대장·정보주체 요구·유출 통지·감사 로그의 회원 찾기와 묶음. */
    @Bean
    DataSubjectKind memberDataSubjectKind(JdbcClient jdbcClient, MemberConsents consents) {
        return MemberDataSubjects.kind(jdbcClient, consents)
                .withConsents(new MemberProvisionConsents(jdbcClient));
    }

    /** 감사 로그 화면의 회원 이름과 이름·이메일 찾기. 기록에는 이름을 남기지 않고 볼 때만 지금 값을 읽는다. */
    @Bean
    AuditNameSource memberAuditNames(JdbcClient jdbcClient) {
        return new MemberAuditNames(jdbcClient);
    }

    @Bean
    MemberTokens memberTokens(JdbcClient jdbcClient, Clock clock) {
        return new MemberTokens(jdbcClient, clock);
    }

    @Bean
    MemberSessions memberSessions(JdbcClient jdbcClient, MemberTokens tokens, Clock clock,
            MemberProperties properties, KaslProperties kaslProperties) {
        checkSessionSettings(properties);
        checkGuardianSettings(properties);
        checkDormantSettings(properties);
        return new MemberSessions(jdbcClient, tokens, clock, properties.sessionIdleTimeout(), properties
                .sessionMaxLifetime(), secureCookies(kaslProperties));
    }

    @Bean
    MemberKeepLogins memberKeepLogins(JdbcClient jdbcClient, MemberTokens tokens, Clock clock,
            MemberProperties properties, KaslProperties kaslProperties) {
        MemberProperties.KeepLogin keepLogin = properties.keepLogin();
        return new MemberKeepLogins(jdbcClient, tokens, clock, keepLogin.enabled(), keepLogin.validity(),
                secureCookies(kaslProperties));
    }

    /** 쿠키에 {@code __Host-} 접두어와 {@code Secure}를 붙일지. 설정이 없으면 운영 환경에서만 붙인다. */
    private static boolean secureCookies(KaslProperties kaslProperties) {
        Boolean configured = kaslProperties.security()
                .secureCookies();
        return configured == null ? kaslProperties.environment() == KaslEnvironment.PRODUCTION : configured;
    }

    /**
     * 장기 미이용 파기의 미리 알림 기간은 0보다 커야 한다. 0이면 알리지 않고 파기하게 된다. 권장 값(30일)보다 짧은 것은 경고만 한다
     * ({@link #memberComplianceChecks(MemberProperties)}). 0 이하이면 앱이 시작하지 않는다.
     */
    static void checkDormantSettings(MemberProperties properties) {
        Period notice = properties.dormant()
                .notice();
        if (notice.isZero() || notice.isNegative()) {
            throw new IllegalStateException("kasl.member.dormant.notice는 0보다 커야 합니다: " + notice);
        }
    }

    /**
     * "만 14세 미만 확인됨" 계정의 보호자 동의 기한. 표준 개인정보 보호지침 제13조 ②에 맞춘 5일이 상한이고 사이트는 줄이기만 할 수 있다
     * ({@link MemberProperties#GUARDIAN_REQUIRED_DEADLINE_MAX}). 0 이하이거나 상한을 넘으면 앱이 시작하지 않는다.
     */
    static void checkGuardianSettings(MemberProperties properties) {
        Duration deadline = properties.guardianRequiredDeadline();
        if (deadline.isZero() || deadline.isNegative() || deadline.compareTo(
                MemberProperties.GUARDIAN_REQUIRED_DEADLINE_MAX) > 0) {
            throw new IllegalStateException("kasl.member.guardian-required-deadline은 0보다 크고 "
                    + MemberProperties.GUARDIAN_REQUIRED_DEADLINE_MAX + " 이하여야 합니다(이 상한은 늘릴 수 없습니다): "
                    + deadline);
        }
    }

    /**
     * 최대 유지 시간과 로그인 유지 기간의 범위. 법정 값이 아니라 제품의 기준이라 {@code ComplianceDefaults}가 아니라 여기서 본다. 벗어나면 앱이 시작하지 않는다.
     */
    static void checkSessionSettings(MemberProperties properties) {
        Duration max = properties.sessionMaxLifetime();
        if (max.compareTo(properties.sessionIdleTimeout()) < 0 || max.compareTo(
                MemberProperties.SESSION_MAX_LIFETIME_LIMIT) > 0) {
            throw new IllegalStateException("kasl.member.session-max-lifetime은 비활동 만료("
                    + properties.sessionIdleTimeout() + ") 이상, " + MemberProperties.SESSION_MAX_LIFETIME_LIMIT
                    + " 이하여야 합니다: " + max);
        }
        Duration validity = properties.keepLogin()
                .validity();
        if (validity.compareTo(MemberProperties.KEEP_LOGIN_VALIDITY_MIN) < 0 || validity.compareTo(
                MemberProperties.KEEP_LOGIN_VALIDITY_LIMIT) > 0) {
            throw new IllegalStateException(
                    "kasl.member.keep-login.validity는 " + MemberProperties.KEEP_LOGIN_VALIDITY_MIN
                            + " 이상, " + MemberProperties.KEEP_LOGIN_VALIDITY_LIMIT + " 이하여야 합니다: " + validity);
        }
    }

    @Bean
    MemberMails memberMails(MailComposer composer, MailOutbox outbox, KaslLocales locales, MessageSource messages,
            KaslProperties kaslProperties, ObjectProvider<SocialLoginProvider> socialProviders) {
        URI configured = kaslProperties.site()
                .baseUrl();
        if (configured == null && kaslProperties.environment() == KaslEnvironment.PRODUCTION) {
            throw new IllegalStateException("kasl.site.base-url이 없습니다. 회원에게 보내는 메일의 링크를 만드는 데 필요하니 사이트 주소를 지정하세요");
        }
        String baseUrl = configured == null ? DEVELOPMENT_BASE_URL : configured.toString();
        return new MemberMails(composer, outbox, locales, messages, baseUrl.endsWith("/")
                ? baseUrl.substring(0, baseUrl.length() - 1)
                : baseUrl,
                socialProviders.stream()
                        .findAny()
                        .isPresent());
    }

    /**
     * 사이트 부가 정보의 등록. 분류하지 않은 칸이나 지원하지 않는 타입의 칸이 있으면 여기서 예외가 나 앱이 시작하지 않는다.
     */
    @Bean
    MemberExtensions memberExtensions(ObjectProvider<MemberExtension<?>> extensions, Validator validator,
            MessageSource messages, KaslLocales locales) {
        return new MemberExtensions(extensions.orderedStream()
                .toList(), validator, messages, locales.defaultLocale());
    }

    @Bean
    MemberConsents memberConsents(JdbcClient jdbcClient, ObjectProvider<MemberConsentItem> items,
            MemberExtensions extensions, MessageSource messages, Clock clock, ObjectProvider<SiteLegalProfiles> legal,
            ObjectProvider<ProvisionRecipients> recipients) {
        // 사이트가 등록한 선택 항목에, 민감정보 칸 때문에 모듈이 만든 동의 항목을 더한다(사이트가 끌 수 없다).
        List<MemberConsentItem> all = new ArrayList<>(items.orderedStream()
                .toList());
        all.addAll(extensions.consentItems());
        // 회원이라는 사실만으로 민감정보가 드러나는 사이트이면 별도 동의를 가입 때 받는다. 답을 모르면 그런 사이트으로 다룬다.
        return new MemberConsents(jdbcClient, all, extensions.consentLabelArguments(), messages, clock, () -> {
            SiteLegalProfiles profiles = legal.getIfAvailable();
            return profiles == null || profiles.current()
                    .sensitive();
        }, () -> {
            // 제공받는 자 목록에서 회원에게 동의를 받는 항목. 목록이 대상 종류를 통해 이 빈을 거꾸로 부르므로 물을 때 찾는다
            ProvisionRecipients list = recipients.getIfAvailable();
            return list == null ? List.of() : list.siteConsentTerms(MemberFeature.MEMBER_TYPE);
        });
    }

    @Bean
    MemberPolicyVersions memberPolicyVersions(ObjectProvider<PolicyDocuments> documents) {
        return new MemberPolicyVersions(documents);
    }

    /** 관리자가 노출 점검 화면에서 회원의 글을 지우면 쓴 회원에게 이메일로 알린다. */
    @Bean
    ExposureAuthorNotifier memberExposureNotices(MemberRepository members, MemberMails mails) {
        return new MemberExposureNotices(members, mails);
    }

    @Bean
    MemberTermsAgreements memberTermsAgreements(ObjectProvider<PolicyDocuments> documents, MemberRepository members) {
        return new MemberTermsAgreements(documents, members);
    }

    /**
     * 코어의 1:1 문의(답변하는 공개 폼)와 회원을 잇는다: 로그인해서 낸 문의에 회원을 적고, 답변 알림을 계정 주소로 보내고, 회원을 파기하면 연결을 끊는다.
     */
    @Bean
    @ConditionalOnBean(FormReplies.class)
    MemberFormInquiries memberFormInquiries(MemberRepository members, FormReplies replies, MemberMails mails) {
        return new MemberFormInquiries(members, replies, mails);
    }

    /** 사이트의 기능이 회원의 메일 주소, 가입 시각, 지금 닉네임을 묻는 자리. */
    @Bean
    MemberLookup memberLookup(MemberRepository members, MemberMails mails) {
        return new ActiveMemberLookup(members, mails);
    }

    /** 신고 모듈(kasl-moderation)의 신고 기능과의 연결: 로그인한 신고인, 회원 게시자·신고인의 알림 주소. */
    @Bean
    ReportParticipants memberReportParticipants(MemberRepository members, MemberMails mails,
            MemberScheduledSuspensions suspensions) {
        return new MemberReportParticipants(members, mails, suspensions);
    }

    /** 예약 정지: 기관 등의 요청(저작권법 제133조의2 ②, 제133조의3)으로 정한 기간 정지를 시작 시각에 걸고 끝 시각에 푼다. */
    @Bean
    MemberScheduledSuspensions memberScheduledSuspensions(MemberRepository members, MemberSessions sessions,
            AuditLog auditLog, ReplayLog replayLog, MemberMails mails, JdbcClient jdbcClient,
            PlatformTransactionManager transactionManager,
            Clock clock) {
        return new MemberScheduledSuspensions(members, sessions, auditLog, replayLog, mails, jdbcClient, transaction(
                transactionManager), clock);
    }

    /**
     * 회원 글을 가진 기능의 이름({@link MemberContentHandler#ownContentNameKey()})을 공용 도우미에 알린다. 감사 로그가 탈퇴한 회원의 글을 정리한 기능을 이 이름으로
     * 보인다. 기능은 쓸 때 꺼낸다.
     */
    @Bean
    TypeNameSource memberContentTypeNames(ObjectProvider<MemberContentHandler> handlers) {
        return () -> {
            Map<String, String> keys = new LinkedHashMap<>();
            handlers.orderedStream()
                    .forEach(handler -> keys.put(handler.key(), handler.ownContentNameKey()));
            return keys;
        };
    }

    /** 탈퇴 화면에 표시하는 기능의 안내. */
    @Bean
    MemberWithdrawalNotices memberWithdrawalNotices(ObjectProvider<MemberContentHandler> handlers,
            MessageSource messages, KaslLocales locales) {
        return new MemberWithdrawalNotices(handlers.orderedStream()
                .toList(), messages, locales.locales());
    }

    @Bean
    MemberWithdrawals memberWithdrawals(MemberRepository members, ObjectProvider<MemberContentHandler> handlers,
            MemberExtensions extensions, ReplayLog replayLog, AuditLog auditLog, JdbcClient jdbcClient,
            PlatformTransactionManager transactionManager, Clock clock, ObjectProvider<RetentionHolds> retentionHolds,
            ObjectProvider<TradeRecords> tradeRecords) {
        return new MemberWithdrawals(members, handlers.orderedStream()
                .toList(), extensions, replayLog, auditLog, jdbcClient, transaction(transactionManager), clock,
                retentionHolds::getIfAvailable, tradeRecords::getIfAvailable);
    }

    /**
     * 자동 삭제 보류 화면의 "본인에게 통지 보내기"가 회원을 찾는 곳: 회원이면 그 이메일과 언어, 보류를 건 뒤 탈퇴했으면 보류 시점 사본의 이메일.
     */
    @Bean
    RetentionNoticeRecipient memberRetentionNoticeRecipient(JdbcClient jdbcClient) {
        return new MemberRetentionNoticeRecipient(jdbcClient);
    }

    @Bean
    MemberEmailCodes memberEmailCodes(JdbcClient jdbcClient, MemberIpHasher ipHasher, RateLimiter rateLimiter,
            Clock clock) {
        return new MemberEmailCodes(jdbcClient, ipHasher, rateLimiter, clock);
    }

    @Bean
    MemberSuspendedAccess memberSuspendedAccess(MemberRepository members, Clock clock) {
        return new MemberSuspendedAccess(members, clock);
    }

    @Bean
    MemberTwoStepAccess memberTwoStepAccess(MemberRepository members, Clock clock) {
        return new MemberTwoStepAccess(members, clock);
    }

    @Bean
    MemberAccounts memberAccounts(MemberRepository members, MemberTokens tokens, MemberEmailCodes codes,
            MemberSessions sessions, MemberKeepLogins keepLogins,
            PasswordHasher hasher, PasswordPolicy passwordPolicy, MemberMails mails, MemberConsents consents,
            MemberExtensions extensions, MemberWithdrawals withdrawals, MemberWithdrawalNotices withdrawalNotices,
            MemberLoginIps loginIps,
            MemberPolicyVersions policyVersions, MemberTermsAgreements termsAgreements, MemberGuardians guardians,
            MemberSuspendedAccess suspendedAccess, MemberTwoStepAccess twoStepAccess, AuditLog auditLog,
            ReplayLog replayLog, RateLimiter rateLimiter,
            MemberMailLimitKeys mailLimitKeys,
            MemberProperties properties, KaslLocales locales, ReservedNames reservedNames,
            PlatformTransactionManager transactionManager,
            Clock clock) {
        return new MemberAccounts(members, tokens, codes, sessions, keepLogins, hasher, passwordPolicy, mails, consents,
                extensions,
                withdrawals, withdrawalNotices, loginIps, policyVersions, termsAgreements, guardians, suspendedAccess,
                twoStepAccess,
                auditLog,
                replayLog,
                rateLimiter,
                mailLimitKeys,
                properties, locales, reservedNames, transaction(transactionManager), clock);
    }

    /**
     * 만 14세 미만의 그 자리 보호자 동의. 본인인증 업체 연동이 없는 사이트에서도 빈은 있고, 그때는 만 14세 미만 가입을 받지 않는다.
     */
    @Bean
    MemberGuardians memberGuardians(MemberIdentities identities, MemberConsents consents, MemberRepository members,
            MemberWithdrawals withdrawals, AuditLog auditLog, MemberProperties properties, JdbcClient jdbcClient,
            PlatformTransactionManager transactionManager, Clock clock, MemberPolicyVersions policyVersions,
            MemberTermsAgreements termsAgreements) {
        MemberGuardians guardians = new MemberGuardians(identities, consents, members, withdrawals, auditLog,
                properties, jdbcClient, transaction(transactionManager), clock, policyVersions, termsAgreements);
        if (properties.under14() == Under14Policy.GUARDIAN_CONSENT && !guardians.available()) {
            log.warn("kasl.member.under-14=guardian-consent이지만 본인인증 업체 연동(IdentityVerifier 빈)이 없습니다. 법정대리인의 "
                    + "동의를 확인할 수 없어 만 14세 미만 가입을 받지 않습니다");
        }
        return guardians;
    }

    @Bean
    MemberLoginIps memberLoginIps(JdbcClient jdbcClient, MemberIpHasher ipHasher, Clock clock) {
        return new MemberLoginIps(jdbcClient, ipHasher, clock);
    }

    @Bean
    MemberEmailChanges memberEmailChanges(MemberAccounts accounts, MemberRepository members, MemberTokens tokens,
            MemberEmailCodes codes, MemberSessions sessions, MemberMails mails, AuditLog auditLog,
            PlatformTransactionManager transactionManager, Clock clock) {
        return new MemberEmailChanges(accounts, members, tokens, codes, sessions, mails, auditLog,
                transaction(transactionManager), clock);
    }

    @Bean
    MemberAdminService memberAdminService(MemberRepository members, MemberTokens tokens, MemberSessions sessions,
            MemberConsents consents, MemberExtensions extensions, MemberWithdrawals withdrawals,
            MemberGuardians guardians, MemberTermsAgreements termsAgreements, MemberMails mails,
            AuditLog auditLog, ReplayLog replayLog, RateLimiter rateLimiter, MemberMailLimitKeys mailLimitKeys,
            MemberProperties properties, KaslLocales locales, PlatformTransactionManager transactionManager,
            Clock clock) {
        return new MemberAdminService(members, tokens, sessions, consents, extensions, withdrawals, guardians,
                termsAgreements, mails, auditLog, replayLog, rateLimiter, mailLimitKeys, properties, locales,
                transaction(transactionManager),
                clock);
    }

    /**
     * 주소마다의 메일 한도의 키. 서버 키에서 파생한 키의 HMAC이다.
     */
    @Bean
    MemberMailLimitKeys memberMailLimitKeys(ServerKeys serverKeys) {
        return new MemberMailLimitKeys(serverKeys);
    }

    /**
     * 유출 통지의 회원 메일 경로. 사고·신고 기록은 코어의 유출 사고가 맡고, 이 경로는 대상 회원을 골라 통지를 보낸다.
     */
    @Bean
    @ConditionalOnBean({PrivacyIncidents.class, IncidentNoticeDrafts.class})
    MemberIncidentChannel memberIncidentChannel(JdbcClient jdbcClient, PrivacyIncidents incidents,
            IncidentNoticeDrafts drafts, AuditLog auditLog, PlatformTransactionManager transactionManager,
            MessageSource messages) {
        return new MemberIncidentChannel(jdbcClient, incidents, drafts, auditLog, transaction(transactionManager),
                messages);
    }

    /**
     * 회원에게 보내는 개인정보 이용·제공 내역 통지와 회원의 통지 거부. 이행 점검의 통지 경로({@code UsageNoticeChannel})로도 등록된다.
     */
    @Bean
    @ConditionalOnBean({PolicyDocuments.class, MailComposer.class})
    MemberUsageNotices memberUsageNotices(JdbcClient jdbcClient, ObjectProvider<UsageNotices> usageNotices,
            PolicyDocuments documents,
            MailComposer composer, MailOutbox outbox, KaslLocales locales, AuditLog auditLog, MessageSource messages,
            PlatformTransactionManager transactionManager, Clock clock, MemberMails mails, ServerKeys serverKeys,
            ReplayLog replayLog, ObjectProvider<ProvisionLedger> ledger, ObjectProvider<MailTestSends> testSends) {
        return new MemberUsageNotices(jdbcClient, usageNotices::getIfAvailable, documents, composer, outbox,
                testSends::getIfAvailable, locales,
                auditLog,
                messages, transaction(transactionManager), clock, mails, serverKeys, replayLog, ledger::getIfAvailable);
    }

    /**
     * 본인인증 결과의 보관. 업체 연동({@link IdentityVerifier} 빈)을 등록한 사이트에서만 설정을 검사한다: CI 보관은 지원하지 않아 시작을 거부하고, 운영 환경에서는 DI의 HMAC
     * 키가 꼭 있어야 한다.
     */
    @Bean
    MemberIdentities memberIdentities(ObjectProvider<IdentityVerifier> verifiers, MemberProperties properties,
            KaslProperties kaslProperties, JdbcClient jdbcClient, AuditLog auditLog,
            PlatformTransactionManager transactionManager, Clock clock) {
        List<IdentityVerifier> registered = verifiers.orderedStream()
                .toList();
        String key = properties.identity()
                .diHmacKey();
        checkDevelopmentIdentityKey(properties.identity(), kaslProperties.environment());
        if (!registered.isEmpty()) {
            checkIdentitySettings(properties.identity(), kaslProperties.environment());
            checkTestOnlyVerifiers(registered, kaslProperties.environment());
        }
        return new MemberIdentities(registered, properties.identity()
                .store(), key == null || key.isBlank() ? DEVELOPMENT_IDENTITY_KEY : key, jdbcClient, auditLog,
                transaction(transactionManager), clock);
    }

    /**
     * 운영 환경에서는 테스트 전용 업체 연동({@link IdentityVerifier#testOnly()})을 받지 않는다: 아무나 성인 보호자로 확인되는 테스트용 인증기를 등록한 채 운영에 나가는 일을
     * 막는다.
     */
    static void checkTestOnlyVerifiers(List<IdentityVerifier> verifiers, KaslEnvironment environment) {
        if (environment != KaslEnvironment.PRODUCTION) {
            return;
        }
        for (IdentityVerifier verifier : verifiers) {
            if (verifier.testOnly()) {
                throw new IllegalStateException("운영 환경의 본인인증 업체 연동이 테스트 전용 구현(" + verifier.getClass()
                        .getName() + ", " + verifier.provider() + ")입니다. 실제 업체 연동만 등록하세요");
            }
        }
    }

    /**
     * 운영 환경에서 DI의 HMAC 키에 코드의 개발용 값을 적었으면 시작을 막는다. 본인인증 업체를 등록하지 않았어도 본다: 값이 설정에 있으면 언젠가 쓰인다.
     */
    static void checkDevelopmentIdentityKey(MemberProperties.Identity identity, KaslEnvironment environment) {
        DevelopmentSecrets.rejectInProduction(environment, IDENTITY_KEY_PROPERTY, identity.diHmacKey(),
                DEVELOPMENT_IDENTITY_KEY);
    }

    /** 본인인증 업체 연동을 등록한 사이트의 설정 검사. 틀리면 앱이 시작하지 않는다. */
    static void checkIdentitySettings(MemberProperties.Identity identity, KaslEnvironment environment) {
        if (identity.store()
                .contains(MemberProperties.IdentityItem.CI)) {
            throw new IllegalStateException("kasl.member.identity.store에 CI를 지정할 수 없습니다. CI를 보관하는 기능은 "
                    + "지원하지 않습니다");
        }
        String key = identity.diHmacKey();
        if (key == null || key.isBlank()) {
            if (environment == KaslEnvironment.PRODUCTION) {
                throw new IllegalStateException(IDENTITY_KEY_PROPERTY + "가 없습니다. 본인인증을 사용하는 운영 환경에서는 꼭 "
                        + "있어야 합니다");
            }
        } else if (key.length() < PEPPER_MIN_LENGTH) {
            throw new IllegalStateException(IDENTITY_KEY_PROPERTY + "는 " + PEPPER_MIN_LENGTH + "자 이상이어야 합니다");
        }
    }

    /** 회원 업로드와 회원당 용량 집계. */
    @Bean
    MemberUploads memberUploads(FileUploads uploads, StoredFileOperations files, ImageSlots slots,
            JdbcClient jdbcClient,
            AuditLog auditLog, PlatformTransactionManager transactionManager, Clock clock,
            MemberProperties properties, RateLimiter rateLimiter, ObjectProvider<MemberUploadQuotas> quotas) {
        return new MemberUploads(uploads, files, slots, jdbcClient, auditLog, transaction(transactionManager), clock,
                properties.upload(), rateLimiter, quotas.getIfAvailable());
    }

    /** 회원이 편집기로 쓴 본문의 저장과 출력. */
    @Bean
    MemberBodies memberBodies(HtmlBodies bodies, MemberUploads uploads, RateLimiter rateLimiter,
            MemberProperties properties) {
        return new MemberBodies(bodies, uploads, rateLimiter, properties.writing());
    }

    /** 회원이 본문 밖에 붙이는 이미지와 그 설명. */
    @Bean
    MemberImages memberImages(LinkedImages images, StoredFileOperations files, MemberUploads uploads) {
        return new MemberImages(images, files, uploads);
    }

    /** 예약 작업. 테스트에서는 스케줄러가 꺼져 있어도 빈은 있고 테스트가 메소드를 직접 부른다. */
    @Bean
    MemberJobs memberJobs(MemberRepository members, MemberWithdrawals withdrawals, MemberSessions sessions,
            MemberKeepLogins keepLogins, MemberAccounts accounts, MemberTokens tokens,
            MemberEmailChanges emailChanges, MemberLoginIps loginIps, MemberMails mails,
            MemberGuardians guardians, MemberDormantHolds dormantHolds,
            AuditLog auditLog, MemberProperties properties, PlatformTransactionManager transactionManager,
            Clock clock) {
        return new MemberJobs(members, withdrawals, sessions, keepLogins, accounts, tokens, emailChanges, loginIps,
                mails, guardians, dormantHolds, auditLog, properties, transaction(transactionManager), clock);
    }

    /** 장기 미이용 파기에서 건너뛰는 회원(처리 중인 신고의 당사자, 정지된 회원)과 그 알림. */
    @Bean
    MemberDormantHolds memberDormantHolds(MemberRepository members, ObjectProvider<ReportLookup> reports,
            ObjectProvider<RetentionHolds> retentionHolds, ObjectProvider<RepeatedOpsAlerts> opsAlerts,
            MemberProperties properties, Clock clock) {
        // 신고 조회는 쓸 때 꺼낸다: 신고 기능이 회원 모듈의 빈(ReportParticipants)을 받는다
        return new MemberDormantHolds(members, reports::getIfAvailable, retentionHolds::getIfAvailable, opsAlerts
                .getIfAvailable(), properties, clock);
    }

    /**
     * 회원을 자동 삭제 보류의 대상으로 등록한다: 회원을 자동으로 파기하는 작업이 건너뛰고, 기간을 두면 그 회원이 그 기간에 쓴 댓글과 접수한 신고도 함께 보류된다.
     */
    @Bean
    RetentionHoldType memberRetentionHoldType(JdbcClient jdbcClient) {
        // 보류 등록 화면에서 회원을 닉네임·이메일로 찾는다. 닉네임과 이메일을 보인다.
        // 영장·법령 근거의 보류는 등록하는 순간 회원 정보의 사본을 뜬다. 그 뒤의 탈퇴는 평소대로 파기한다
        return RetentionHoldType.member("kasl.member.retention-type", MemberHoldTargetSearch.create(jdbcClient),
                new MemberHoldSnapshots(jdbcClient));
    }

    /**
     * 회원과 회원에 딸린 개인정보는 회원의 보류 종류로 지킨다. 회원을 자동으로 파기하는 모든 작업은 "기타" 근거의 보류가 걸린 회원을
     * 건너뛰고({@link MemberDormantHolds#autoDelete}), 딸린 테이블은 회원 행과 함께 지워진다. 영장·법령 근거의 보류는 걸 때 사본을 뜬다.
     */
    @Bean
    RetentionTables memberRetentionTables(
            @Qualifier("memberRetentionHoldType") RetentionHoldType memberRetentionHoldType) {
        return RetentionTables.heldBy(memberRetentionHoldType, "kasl.member", "kasl.member_terms_history",
                "kasl.member_consent",
                "kasl.member_guardian", "kasl.member_identity", "kasl.member_login_ip", "kasl.member_social",
                "kasl.member_upload", "kasl.member_incident_recipient", "kasl.member_usage_notice_refusal",
                "kasl.member_scheduled_suspension");
    }

    /** 로그인 수단·세션과 일회성 토큰. */
    @Bean
    RetentionTables memberKeyRetentionTables() {
        return RetentionTables.notHeld("세션, 토큰, 로그인 유지, 메일 확인 코드, 로그인 수단(비밀번호·패스키): 로그인하는 데만 쓰는 값이라 보존할 개인정보가 아니고"
                + " 보류 시점 사본에도 넣지 않는다", "kasl.member_session", "kasl.member_token",
                "kasl.member_keep_login", "kasl.member_email_code", "kasl.member_credential",
                "kasl.member_passkey_handle");
    }

    /** 회원 모듈의 일회성·운영 데이터. */
    @Bean
    RetentionTables memberQueueRetentionTables() {
        return RetentionTables.notHeld("초대(쓰거나 기한이 지나면 지운다), 다시 적용 뒤의 재설정 안내 대기열(회원 id와 시각만), 예약 작업의 실패 상태:"
                + " 일회성 데이터이거나 개인정보가 없다", "kasl.member_invite", "kasl.member_reset_notice",
                "kasl.member_job_state");
    }

    // ---- 다시 적용 처리기 ----

    @Bean
    ReplayHandler memberDestroyReplayHandler(MemberAdminService admin) {
        return MemberReplayHandlers.destroy(admin);
    }

    @Bean
    ReplayHandler memberSuspendReplayHandler(MemberAdminService admin, MemberScheduledSuspensions suspensions) {
        return MemberReplayHandlers.suspend(admin, suspensions);
    }

    @Bean
    ReplayHandler memberUnder14MarkReplayHandler(MemberAdminService admin) {
        return MemberReplayHandlers.under14Mark(admin);
    }

    /** 마무리: 보호자 동의를 기다리는 계정의 기한을 새로 잡는다. 공개 상태를 다시 계산하는 마무리보다 앞에 돈다. */
    @Bean
    @Order(100)
    ReplayFinisher memberGuardianDeadlineReplayFinisher(MemberGuardians guardians) {
        return MemberReplayHandlers.guardianDeadlines(guardians);
    }

    /** 마무리: 장기 미이용 회원과 승인을 기다리는 신청의 자동 파기 기간을 새로 재게 한다. */
    @Bean
    @Order(100)
    ReplayFinisher memberPurgeDeadlineReplayFinisher(MemberRepository members, Clock clock) {
        return MemberReplayHandlers.purgeDeadlines(members, clock);
    }

    @Bean
    ReplayHandler memberUnder14RevertReplayHandler(MemberAdminService admin) {
        return MemberReplayHandlers.under14Revert(admin);
    }

    @Bean
    ReplayHandler memberConsentWithdrawReplayHandler(MemberAccounts accounts) {
        return MemberReplayHandlers.consentWithdraw(accounts);
    }

    @Bean
    ReplayHandler memberTermsCancelReplayHandler(MemberAdminService admin) {
        return MemberReplayHandlers.termsCancel(admin);
    }

    @Bean
    ReplayHandler memberCredentialCloseReplayHandler(MemberAccounts accounts) {
        return MemberReplayHandlers.credentialClose(accounts);
    }

    /** 통지 기능은 처리방침·메일 기능이 있을 때만 있으므로 쓸 때 찾는다. */
    @Bean
    ReplayHandler memberUsageNoticeRefuseReplayHandler(ObjectProvider<MemberUsageNotices> notices) {
        return MemberReplayHandlers.usageNoticeRefuse(notices::getIfAvailable);
    }

    @Bean
    ReplayHandler memberUsageNoticeAcceptReplayHandler(ObjectProvider<MemberUsageNotices> notices) {
        return MemberReplayHandlers.usageNoticeAccept(notices::getIfAvailable);
    }

    // ---- 점검 알림 ----

    /** 대시보드의 "이번 주": 회원 관리 메뉴를 볼 수 있는 관리자에게 새로 가입 신청한 회원 수. */
    @Bean
    WeeklyCountProvider memberWeeklyCounts(MemberAdminService admin) {
        return (principal, since) -> principal.has(MemberFeature.MENU, PermissionAction.VIEW)
                ? List.of(new WeeklyCount("members-joined", "kasl.member.dashboard.joined", admin.joinedSince(since),
                        "members"))
                : List.of();
    }

    @Bean
    ReviewAlertProvider memberReviewAlerts(MemberAdminService admin, MemberWithdrawals withdrawals,
            MemberDormantHolds dormantHolds, MemberConsents consents, Clock clock) {
        return ReviewAlertProvider.of(MemberReviewAlertType.class, () -> {
            List<ReviewAlert> alerts = new ArrayList<>();
            long pending = admin.approvalPendingCount();
            if (pending > 0) {
                alerts.add(ReviewAlert.counted(MemberReviewAlertType.APPROVAL_PENDING, "waiting", (int) Math.min(
                        pending, Integer.MAX_VALUE)));
            }
            withdrawals.contentPurgeFailures()
                    .ifPresent(failures -> alerts.add(ReviewAlert.counted(MemberReviewAlertType.CONTENT_PURGE_FAILED,
                            "retrying", failures)));
            int heldByReport = dormantHolds.reportHeldCount();
            if (heldByReport > 0) {
                alerts.add(ReviewAlert.counted(MemberReviewAlertType.PURGE_HELD_REPORT, "waiting", heldByReport));
            }
            MemberDormantHolds.SuspendedDormant suspended = dormantHolds.suspendedDormant();
            if (suspended.count() > 0) {
                // 문구에 넣는 값: 회원 수, 그 가운데 가장 오래 이용하지 않은 회원의 미이용 날수
                alerts.add(new ReviewAlert(MemberReviewAlertType.SUSPENDED_DORMANT, "waiting", suspended.count(),
                        null, List.of(suspended.count(), suspended.oldestDays())));
            }
            long missingConsent = consents.missingMembershipConsentCount();
            if (missingConsent > 0) {
                alerts.add(ReviewAlert.counted(MemberReviewAlertType.SENSITIVE_CONSENT_MISSING, "open", (int) Math.min(
                        missingConsent, Integer.MAX_VALUE)));
            }
            return alerts;
        });
    }

    /** 웹 서버가 뜨는 앱 모드에서만: 회원 세션 필터, 경로 규칙, API. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class WebConfiguration {

        /** {@code /api/member/**}는 회원 로그인이 필요하다. 이 빈이 있어야 그 영역이 열린다. */
        @Bean
        MemberApiAccess memberApiAccess(MemberSessions sessions, MemberKeepLogins keepLogins) {
            return new MemberRequestAccess(sessions, keepLogins);
        }

        /** 회원 세션 필터를 인가 판정 앞(CSRF 검사 뒤)에 끼운다. */
        @Bean
        KaslHttpSecurityCustomizer memberHttpSecurityCustomizer(MemberSessions sessions, MemberKeepLogins keepLogins,
                MemberAccounts accounts, MemberTermsAgreements termsAgreements, ClientIpResolver clientIpResolver) {
            return http -> http.addFilterBefore(new MemberSessionFilter(sessions, keepLogins, accounts,
                    termsAgreements, clientIpResolver), AuthorizationFilter.class);
        }

        /** 로그인 없이 부르는 회원 API. 모두 CSRF를 검사하고 IP별 횟수 제한을 건다. */
        @Bean
        PublicEndpointProvider memberPublicEndpoints() {
            return () -> List.of(PublicEndpoint.get(MemberAuthController.SIGNUP_OPTIONS_PATH, AUTH_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, MemberAuthController.SIGNUP_CODE_PATH, MAIL_REQUEST_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, MemberAuthController.SIGNUP_CODE_VERIFY_PATH, CODE_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, MemberAuthController.SIGNUP_CODE_EXTEND_PATH, CODE_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, MemberAuthController.SIGNUP_EXTEND_PATH, CODE_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, MemberAuthController.SIGNUP_PATH, AUTH_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, MemberAuthController.RESET_REQUEST_PATH, MAIL_REQUEST_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, MemberAuthController.RESET_CHECK_PATH, AUTH_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, MemberAuthController.RESET_CONFIRM_PATH, AUTH_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, MemberAuthController.INVITE_CHECK_PATH, AUTH_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, MemberAuthController.INVITE_ACCEPT_PATH, AUTH_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, MemberAuthController.GUARDIAN_START_PATH, GUARDIAN_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, MemberAuthController.GUARDIAN_VERIFY_PATH, GUARDIAN_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, MemberAuthController.LOGIN_PATH, LOGIN_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, MemberAuthController.LOGOUT_PATH, AUTH_POLICY),
                    PublicEndpoint.get(MemberAuthController.SUSPENDED_CONTENT_PATH, AUTH_POLICY),
                    PublicEndpoint.of(HttpMethod.DELETE, MemberAuthController.SUSPENDED_CONTENT_ITEM_PATH, AUTH_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, MemberAuthController.SUSPENDED_WITHDRAWAL_PATH, AUTH_POLICY),
                    PublicEndpoint.get(MemberAuthController.SUSPENDED_WITHDRAWAL_NOTICES_PATH, AUTH_POLICY),
                    PublicEndpoint.get(MemberAuthController.SOCIAL_PROVIDERS_PATH, AUTH_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, MemberAuthController.SOCIAL_START_PATH, LOGIN_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, MemberAuthController.SOCIAL_CALLBACK_PATH, LOGIN_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, MemberAuthController.PASSKEY_OPTIONS_PATH, LOGIN_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, MemberAuthController.PASSKEY_VERIFY_PATH, LOGIN_POLICY),
                    PublicEndpoint.get(MemberAuthController.TWO_STEP_PATH, AUTH_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, MemberAuthController.TWO_STEP_CODE_PATH, MAIL_REQUEST_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, MemberAuthController.TWO_STEP_CODE_VERIFY_PATH, CODE_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, MemberAuthController.TWO_STEP_CODE_EXTEND_PATH, CODE_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, MemberAuthController.TWO_STEP_PASSKEY_OPTIONS_PATH,
                            LOGIN_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, MemberAuthController.TWO_STEP_PASSKEY_VERIFY_PATH,
                            LOGIN_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, MemberUsageNoticeLinkController.CHECK_PATH,
                            USAGE_NOTICE_LINK_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, MemberUsageNoticeLinkController.CHOOSE_PATH,
                            USAGE_NOTICE_LINK_POLICY));
        }

        /** 감사 기록의 행위자: 로그인한 회원. 이름은 남기지 않는다(개인정보). */
        @Bean
        AuditActorProvider memberAuditActorProvider() {
            return () -> {
                RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
                if (!(attributes instanceof ServletRequestAttributes servletAttributes)) {
                    return null;
                }
                HttpServletRequest request = servletAttributes.getRequest();
                MemberPrincipal current = MemberSessions.current(request);
                // 바뀐 약관에 동의하지 않은 회원이 자기 게시물을 지운 기록에도 행위자가 남는다
                MemberPrincipal principal = current == null ? MemberSessions.unagreed(request) : current;
                String path = RequestPaths.of(request);
                // 이용이 정지된 회원이 로그인 화면에서 탈퇴·삭제하는 주소: 세션이 없으므로 표를 확인한 회원이 행위자다
                if (path.startsWith(MemberAuthController.SUSPENDED_PREFIX)) {
                    Long suspended = MemberSuspendedAccess.confirmed(request);
                    return suspended == null ? null : AuditActor.member(suspended, null);
                }
                // 두 번째 확인을 기다리는 회원도 세션이 없다. 이 브라우저에 로그인해 둔 다른 회원이 있어도 행위자는 표의 회원이다
                if (path.equals(MemberAuthController.TWO_STEP_PATH) || path.startsWith(
                        MemberAuthController.TWO_STEP_PATH + "/")) {
                    Long waiting = MemberTwoStepAccess.confirmed(request);
                    return waiting == null ? null : AuditActor.member(waiting, null);
                }
                // 관리자 API에서는 회원 쿠키가 함께 와도 행위자는 관리자다.
                boolean memberApi = path.startsWith("/api/member/");
                return principal == null || !memberApi ? null : AuditActor.member(principal.id(), null);
            };
        }

        @Bean
        WebMvcConfigurer memberWebMvcConfigurer() {
            return new WebMvcConfigurer() {

                @Override
                public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
                    resolvers.add(new CurrentMemberArgumentResolver());
                }

                @Override
                public void addInterceptors(InterceptorRegistry registry) {
                    registry.addInterceptor(new MemberTermsInterceptor())
                            .addPathPatterns(MemberTermsInterceptor.PATTERN);
                }
            };
        }

        /** 소셜 로그인의 흐름. 제공자는 사이트가 {@link SocialLoginProvider} 빈으로 등록한다. */
        @Bean
        MemberSocials memberSocials(ObjectProvider<SocialLoginProvider> providers, MemberAccounts accounts,
                JdbcClient jdbcClient, AuditLog auditLog, PlatformTransactionManager transactionManager, Clock clock,
                KaslProperties kaslProperties) {
            URI configured = kaslProperties.site()
                    .baseUrl();
            String baseUrl = configured == null ? DEVELOPMENT_BASE_URL : configured.toString();
            return new MemberSocials(providers.orderedStream()
                    .toList(), accounts, jdbcClient, auditLog, transaction(transactionManager), clock,
                    baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl);
        }

        /** 소셜 제공자가 돌려보내는 화면의 첫 HTML. 등록된 제공자의 이름이 아니면 404다. */
        @Bean
        MemberSocialCallbackPages memberSocialCallbackPages(MemberSocials socials) {
            return new MemberSocialCallbackPages(socials);
        }

        /** 선택 패스키. 검증은 코어의 것을 쓴다. */
        @Bean
        MemberPasskeys memberPasskeys(PasskeyRelyingParty relyingParty, MemberAccounts accounts,
                JdbcClient jdbcClient, AuditLog auditLog, PlatformTransactionManager transactionManager,
                Clock clock) {
            return new MemberPasskeys(relyingParty, accounts, jdbcClient, auditLog, transaction(transactionManager),
                    clock);
        }

        /** 로그인 수단을 바꾸기 전에 한 번 더 하는 확인. */
        @Bean
        MemberSecondChecks memberSecondChecks(MemberAccounts accounts, MemberEmailCodes codes,
                MemberPasskeys passkeys, MemberMails mails, AuditLog auditLog,
                PlatformTransactionManager transactionManager, Clock clock) {
            return new MemberSecondChecks(accounts, codes, passkeys, mails, auditLog, transaction(transactionManager),
                    clock);
        }

        /** 2단계 로그인의 두 번째 확인과 켜고 끄기. */
        @Bean
        MemberTwoSteps memberTwoSteps(MemberAccounts accounts, MemberRepository members, MemberEmailCodes codes,
                MemberTwoStepAccess access, MemberPasskeys passkeys, MemberSecondChecks secondChecks,
                MemberSessions sessions, MemberKeepLogins keepLogins, MemberMails mails, AuditLog auditLog,
                MemberProperties properties,
                PlatformTransactionManager transactionManager, Clock clock) {
            return new MemberTwoSteps(accounts, members, codes, access, passkeys, secondChecks, sessions, keepLogins,
                    mails, auditLog,
                    properties, transaction(transactionManager), clock);
        }

        @Bean
        MemberOwnContents memberOwnContents(ObjectProvider<MemberContentHandler> handlers, MessageSource messages) {
            return new MemberOwnContents(handlers.orderedStream()
                    .toList(), messages);
        }

        @Bean
        MemberAuthController memberAuthController(MemberAccounts accounts, MemberPasskeys passkeys,
                MemberSocials socials, MemberGuardians guardians, ClientIpResolver clientIpResolver,
                CsrfTokenIssuer csrfTokenIssuer, KaslLocales locales, MemberSuspendedAccess suspendedAccess,
                MemberOwnContents ownContents, MemberWithdrawalNotices withdrawalNotices, MemberTwoSteps twoSteps) {
            return new MemberAuthController(accounts, passkeys, socials, guardians, suspendedAccess, ownContents,
                    withdrawalNotices, twoSteps, clientIpResolver,
                    csrfTokenIssuer, locales);
        }

        @Bean
        MemberMeController memberMeController(MemberAccounts accounts, MemberEmailChanges emailChanges,
                MemberPasskeys passkeys, MemberIdentities identities, MemberSocials socials,
                MemberGuardians guardians, MemberTwoSteps twoSteps, MemberSecondChecks secondChecks,
                ClientIpResolver clientIpResolver, MemberWithdrawalNotices withdrawalNotices, KaslLocales locales) {
            return new MemberMeController(accounts, emailChanges, passkeys, identities, socials, guardians, twoSteps,
                    secondChecks, clientIpResolver, withdrawalNotices, locales);
        }

        /** 내 정보의 열람 안내: 제3자 제공 현황과 열람 요구에 답변할 때 넣는 안내 문구. */
        @Bean
        MemberAccessInfoController memberAccessInfoController(ObjectProvider<ProvisionLedger> ledger,
                ObjectProvider<Settings> settings, MessageSource messages) {
            return new MemberAccessInfoController(ledger.getIfAvailable(), settings.getIfAvailable(), messages);
        }

        /** 내 정보의 "내 문의". */
        @Bean
        @ConditionalOnBean(FormReplies.class)
        MemberInquiryController memberInquiryController(FormReplies replies) {
            return new MemberInquiryController(replies);
        }

        @Bean
        MemberUploadController memberUploadController(MemberUploads uploads, StoredFileOperations files,
                MediaUrls mediaUrls,
                ClientIpResolver clientIpResolver) {
            return new MemberUploadController(uploads, files, mediaUrls, clientIpResolver);
        }

        /** 회원의 글쓰기 편집기가 쓰는 API. */
        @Bean
        MemberEditorController memberEditorController(MemberUploads uploads, StoredFileOperations files,
                MediaUrls mediaUrls,
                VideoProviders videoProviders, FileOwnerTypes ownerTypes) {
            return new MemberEditorController(uploads, files, mediaUrls, videoProviders, ownerTypes);
        }

        @Bean
        MemberAdminController memberAdminController(MemberAdminService service) {
            return new MemberAdminController(service);
        }

        /** 이용·제공 내역 통지의 회원 메일 API. 빈은 바깥 설정에 있어 늦게 찾는다. */
        @Bean
        MemberUsageNoticeController memberUsageNoticeController(ObjectProvider<MemberUsageNotices> notices) {
            return new MemberUsageNoticeController(notices::getIfAvailable);
        }

        /** 내 정보의 이용·제공 내역 통지 거부. */
        @Bean
        MemberUsageNoticeMeController memberUsageNoticeMeController(ObjectProvider<MemberUsageNotices> notices) {
            return new MemberUsageNoticeMeController(notices::getIfAvailable);
        }

        /** 통지 메일의 "받지 않기" 링크. 로그인 없이 부른다. */
        @Bean
        MemberUsageNoticeLinkController memberUsageNoticeLinkController(ObjectProvider<MemberUsageNotices> notices) {
            return new MemberUsageNoticeLinkController(notices::getIfAvailable);
        }

        /** 관리자 회원 상세의 이용·제공 내역 통지 거부 대리 입력. */
        @Bean
        MemberUsageNoticeAdminController memberUsageNoticeAdminController(ObjectProvider<MemberUsageNotices> notices) {
            return new MemberUsageNoticeAdminController(notices::getIfAvailable);
        }

        /** 유출 통지의 회원 메일 경로 API. 경로 빈은 바깥 설정에 있어 늦게 찾는다. */
        @Bean
        MemberIncidentNoticeController memberIncidentNoticeController(ObjectProvider<MemberIncidentChannel> channel) {
            return new MemberIncidentNoticeController(channel::getIfAvailable);
        }
    }
}
