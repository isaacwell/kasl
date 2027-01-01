package dev.isaacwell.kasl.comment;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminMenu;
import dev.isaacwell.kasl.auth.AdminMenuGroup;
import dev.isaacwell.kasl.auth.AdminMenus;
import dev.isaacwell.kasl.autoconfigure.KaslAuditAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslAuthAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslContentAutoConfiguration;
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
import dev.isaacwell.kasl.comment.internal.BoardCommentSummaryController;
import dev.isaacwell.kasl.comment.internal.BoardCommentTargets;
import dev.isaacwell.kasl.comment.internal.CommentAdmin;
import dev.isaacwell.kasl.comment.internal.CommentAdminController;
import dev.isaacwell.kasl.comment.internal.CommentEmailCodes;
import dev.isaacwell.kasl.comment.internal.CommentExposureSource;
import dev.isaacwell.kasl.comment.internal.CommentGuards;
import dev.isaacwell.kasl.comment.internal.CommentHoldSnapshots;
import dev.isaacwell.kasl.comment.internal.CommentIncidentChannel;
import dev.isaacwell.kasl.comment.internal.CommentIncidentNoticeController;
import dev.isaacwell.kasl.comment.internal.CommentJobs;
import dev.isaacwell.kasl.comment.internal.CommentKeys;
import dev.isaacwell.kasl.comment.internal.CommentLifecycle;
import dev.isaacwell.kasl.comment.internal.CommentMails;
import dev.isaacwell.kasl.comment.internal.CommentMemberController;
import dev.isaacwell.kasl.comment.internal.CommentMemberLinks;
import dev.isaacwell.kasl.comment.internal.CommentNotices;
import dev.isaacwell.kasl.comment.internal.CommentProperties;
import dev.isaacwell.kasl.comment.internal.CommentPublicController;
import dev.isaacwell.kasl.comment.internal.CommentReportTarget;
import dev.isaacwell.kasl.comment.internal.CommentRepository;
import dev.isaacwell.kasl.comment.internal.CommentReviewAlertType;
import dev.isaacwell.kasl.comment.internal.CommentSettings;
import dev.isaacwell.kasl.comment.internal.CommentTargetsLayoutData;
import dev.isaacwell.kasl.comment.internal.CommentWithdrawnContent;
import dev.isaacwell.kasl.comment.internal.Comments;
import dev.isaacwell.kasl.comment.internal.MemberCommentLinks;
import dev.isaacwell.kasl.exposure.ExposureSource;
import dev.isaacwell.kasl.exposure.Exposures;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.MessageBasenames;
import dev.isaacwell.kasl.legal.SiteLegalProfiles;
import dev.isaacwell.kasl.moderation.KaslModerationAutoConfiguration;
import dev.isaacwell.kasl.privacy.IncidentNoticeDrafts;
import dev.isaacwell.kasl.privacy.PrivacyIncidents;
import org.jspecify.annotations.Nullable;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.moderation.ReportEdits;
import dev.isaacwell.kasl.moderation.ReportLookup;
import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.PolicyFact;
import dev.isaacwell.kasl.policy.PolicyFactProvider;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.publishing.ContentPurges;
import dev.isaacwell.kasl.publishing.ContentTypes;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.review.ReviewAlertProvider;
import dev.isaacwell.kasl.review.WeeklyCount;
import dev.isaacwell.kasl.review.WeeklyCountProvider;
import dev.isaacwell.kasl.security.AdminMenuKeys;
import dev.isaacwell.kasl.security.Argon2Hashing;
import dev.isaacwell.kasl.security.ClientIpResolver;
import dev.isaacwell.kasl.security.IpHasher;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.PublicEndpoint;
import dev.isaacwell.kasl.security.PublicEndpointProvider;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.security.RekeyTarget;
import dev.isaacwell.kasl.security.RekeyTargetProvider;
import dev.isaacwell.kasl.security.SealedColumn;
import dev.isaacwell.kasl.security.ServerKeys;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Period;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;
import dev.isaacwell.kasl.comment.internal.CommentDataSubjects;
import dev.isaacwell.kasl.comment.internal.CommentHoldTargetSearch;
import dev.isaacwell.kasl.comment.internal.CommentRetention;
import dev.isaacwell.kasl.privacy.DataSubjectKind;
import dev.isaacwell.kasl.retention.HoldTargetReauth;
import dev.isaacwell.kasl.retention.RetentionHoldType;
import dev.isaacwell.kasl.retention.RetentionHoldOperations;
import dev.isaacwell.kasl.retention.RetentionTables;
import dev.isaacwell.kasl.web.ReservedNameSource;
import dev.isaacwell.kasl.web.ReservedNames;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import dev.isaacwell.kasl.board.DeclaredBoards;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 댓글 모듈의 자동 구성 ({@code docs/recipes/modules.md} "댓글"). 사이트가 {@code kasl-comment}를 의존성에 넣으면 켜진다. 댓글을 받을 기능은
 * {@link CommentTarget} 빈을 등록한다.
 *
 * <ul>
 * <li>코어만 있으면 비회원 댓글만 받는다. 회원 모듈이 함께 있으면 회원 댓글({@code /api/member/comments})과 탈퇴·보호자 동의 처리가 켜진다.
 * <li>댓글 알림 메일: 비회원(쓸 때 따로 동의했을 때)과 회원의 댓글에 달린 답글, 회원의 글에 달린 새 댓글({@link CommentTarget#noticeTo}).
 * <li>기본 게시판이 함께 있으면 게시판 글({@code board-post})에 게시판마다 댓글을 켤 수 있다(기본은 끔).
 * <li>신고는 신고 모듈(kasl-moderation)의 신고 기능에 종류 {@code comment}로 등록한다.
 * <li>키(비회원 비밀번호 해시의 암호화, 작성자 IP 해시, 통지용 이메일 암호화, 작성 표, 알림 끄기 링크, 주소 지우기 링크, 이메일 인증 코드)는 코어 서버 키에서 파생한다. 운영 비밀 값을 늘리지
 * 않는다.
 * </ul>
 */
@AutoConfiguration(after = {KaslAuditAutoConfiguration.class, KaslAuthAutoConfiguration.class,
        KaslContentAutoConfiguration.class, KaslMailAutoConfiguration.class, KaslPolicyAutoConfiguration.class,
        KaslRateLimitAutoConfiguration.class, KaslReplayAutoConfiguration.class,
        KaslModerationAutoConfiguration.class, KaslPrivacyAutoConfiguration.class,
        KaslSiteAutoConfiguration.class}, afterName = {
                "dev.isaacwell.kasl.member.KaslMemberAutoConfiguration",
                "dev.isaacwell.kasl.board.KaslBoardAutoConfiguration"}, before = {KaslSecurityAutoConfiguration.class,
                        KaslReviewAutoConfiguration.class,
                        KaslSchedulingAutoConfiguration.class})
@ConditionalOnBean({AuditLog.class, MailOutbox.class, RateLimiter.class, ReplayLog.class, ServerKeys.class,
        ReportLookup.class})
@EnableConfigurationProperties(CommentProperties.class)
class KaslCommentAutoConfiguration {

    /** 문구 사전의 기본 이름. */
    public static final String MESSAGE_BASENAME = "messages/kasl-comment";

    /** 관리자 메뉴 "댓글"의 순서(콘텐츠 구역). */
    public static final int MENU_ORDER = 400;

    private static final String DEVELOPMENT_BASE_URL = "http://localhost:8080";

    /** 비회원 작성: IP별 10분 5건(하루 30건과 세션 한도는 서비스가 센다). */
    private static final RateLimitPolicy GUEST_WRITE = RateLimitPolicy.of("comment-guest", 5, Duration.ofMinutes(10));

    /** 비회원 수정·삭제 요청(비밀번호 확인의 한도는 서비스가 따로 센다). */
    private static final RateLimitPolicy GUEST_CHANGE = RateLimitPolicy.of("comment-guest-change", 30, Duration
            .ofMinutes(10));

    /** 작성 표 발급: IP별 10분 60번. */
    private static final RateLimitPolicy FORM_TOKEN = RateLimitPolicy.of("comment-form-token", 60, Duration.ofMinutes(
            10));

    /** 비회원의 승인 대기 댓글 상태 확인: 댓글 목록을 받을 때마다 한 번. IP별. */
    private static final RateLimitPolicy GUEST_STATE = RateLimitPolicy.of("comment-guest-state", 120, Duration
            .ofMinutes(10));

    /** 삭제 확인 링크 받기: 메일을 일으키므로 좁게. */
    private static final RateLimitPolicy DELETE_LINK = RateLimitPolicy.of("comment-delete-link", 5, Duration.ofMinutes(
            10));

    /** 비회원이 댓글에 남길 이메일의 인증 코드 받기: IP별(주소별·하루 한도는 서비스가 메일을 보낼 때만 센다). */
    private static final RateLimitPolicy EMAIL_CODE = RateLimitPolicy.of("comment-email-code", 10, Duration.ofMinutes(
            10));

    /** 이메일 인증 코드의 확인과 시간 연장: IP별. */
    private static final RateLimitPolicy EMAIL_CODE_CHECK = RateLimitPolicy.of("comment-email-code-check", 30, Duration
            .ofMinutes(10));

    /** 링크로 지우기·알림 끄기·이메일 지우기. */
    private static final RateLimitPolicy LINK_USE = RateLimitPolicy.of("comment-link", 20, Duration.ofMinutes(10));

    private static TransactionTemplate transaction(PlatformTransactionManager transactionManager) {
        return new TransactionTemplate(transactionManager);
    }

    @Bean
    MessageBasenames commentMessageBasenames() {
        return () -> List.of(MESSAGE_BASENAME);
    }

    /** 댓글 메뉴: 승인 대기 큐, 모든 댓글, 글별 댓글. 개인정보 처리 메뉴로 등록하지 않는다(화면에 나오는 것은 공개될 글과 닉네임뿐). */
    @Bean
    AdminMenu commentMenu() {
        return AdminMenu.core(CommentFeature.MENU, "kasl.comment.menu", AdminMenuGroup.CONTENT,
                PermissionAction.VIEW, PermissionAction.UPDATE, PermissionAction.DELETE)
                .withOrder(MENU_ORDER);
    }

    /** 댓글 설정 메뉴: 댓글을 쓸 수 있는 사람·검토 방식, 금지어, 막은 방문자. */
    @Bean
    AdminMenu commentSettingsMenu() {
        return AdminMenu.core(CommentFeature.SETTINGS_MENU, "kasl.comment.settings-menu", AdminMenuGroup.SETTINGS,
                PermissionAction.VIEW, PermissionAction.UPDATE)
                .withOrder(MENU_ORDER + 1);
    }

    @Bean
    CommentRepository commentRepository(JdbcClient jdbcClient) {
        return new CommentRepository(jdbcClient);
    }

    @Bean
    CommentSettings commentSettings(ObjectProvider<CommentTarget> targets,
            ObjectProvider<CommentMemberLinks> members, JdbcClient jdbcClient, AuditLog auditLog,
            PlatformTransactionManager transactionManager, Clock clock) {
        return new CommentSettings(targets.orderedStream()
                .toList(), members.getIfAvailable() != null, jdbcClient, auditLog,
                transaction(
                        transactionManager),
                clock);
    }

    /**
     * 댓글 대상에 적은 메뉴 키가 등록된 관리자 메뉴인지 시작할 때 확인한다. 틀리면 최고관리자가 아닌 관리자에게 그 글의 댓글이 보이지 않는데 최고관리자에게는 보여 드러나지 않으므로 시작을 막는다. 관리자
     * 인증이 없는 구성이면 보지 않는다.
     */
    @Bean
    SmartInitializingSingleton commentTargetMenuKeyValidator(CommentSettings settings,
            ObjectProvider<AdminMenus> adminMenus) {
        return () -> {
            AdminMenus menus = adminMenus.getIfAvailable();
            if (menus != null) {
                requireMenuKeys(settings.targets(), menus.actionsByKey());
            }
        };
    }

    static void requireMenuKeys(List<CommentTarget> targets, Map<String, Set<PermissionAction>> menus) {
        List<String> problems = new ArrayList<>();
        for (CommentTarget target : targets) {
            AdminMenuKeys.problem("댓글 대상(CommentTarget) " + target.type(), target.menu(), PermissionAction.VIEW, menus)
                    .ifPresent(problems::add);
        }
        if (!problems.isEmpty()) {
            throw new IllegalStateException("등록에 지정한 관리자 메뉴의 키가 잘못됐습니다:\n  " + String.join("\n  ", problems));
        }
    }

    @Bean
    CommentKeys commentKeys(ServerKeys keys, Argon2Hashing argon2) {
        return new CommentKeys(keys, argon2);
    }

    @Bean
    CommentGuards commentGuards(JdbcClient jdbcClient, AuditLog auditLog, CommentProperties properties, Clock clock) {
        return new CommentGuards(jdbcClient, auditLog, properties, clock);
    }

    @Bean
    CommentMails commentMails(MailComposer composer, MailOutbox outbox, KaslLocales locales,
            KaslProperties kaslProperties, ObjectProvider<PolicyDocuments> policyDocuments) {
        URI configured = kaslProperties.site()
                .baseUrl();
        String baseUrl = configured == null ? DEVELOPMENT_BASE_URL : configured.toString();
        return new CommentMails(composer, outbox, locales, baseUrl.endsWith("/")
                ? baseUrl.substring(0, baseUrl.length() - 1)
                : baseUrl, () -> termsInForce(policyDocuments.getIfAvailable()));
    }

    /** 비회원이 댓글에 남길 이메일의 인증 코드. 회원 모듈이 없어도 있다. */
    @Bean
    CommentEmailCodes commentEmailCodes(JdbcClient jdbcClient, CommentKeys keys, RateLimiter rateLimiter,
            Clock clock) {
        return new CommentEmailCodes(jdbcClient, keys, rateLimiter, clock);
    }

    /** 이용약관이 시행 중인지. 시행 중이면 숨김·삭제 알림이 약관의 문의처를, 아니면 사이트의 문의처를 안내한다. */
    private static boolean termsInForce(@Nullable PolicyDocuments documents) {
        return documents != null && documents.hasCurrent(PolicyKind.TERMS);
    }

    /** 시행 중인 이용약관이 비회원이 쓴 댓글도 다루는지. 아니면 비회원 댓글을 받지 않는다. */
    private static boolean termsCoverGuests(@Nullable PolicyDocuments documents) {
        return documents != null && documents.termsCoverGuests();
    }

    /** 비회원 댓글을 다루는 처리방침이 시행 중이면 그 버전. 처리방침 기능이 없는 앱이면 시행 중인 처리방침도 없다: 비회원 댓글을 받지 않는다. */
    private static @Nullable String privacyVersion(@Nullable PolicyDocuments documents) {
        return documents == null ? null : documents.privacyVersionForGuestComments();
    }

    /** 답글 알림과 회원 글의 댓글 알림, 비회원이 남긴 이메일의 등록 안내와 지우기. 비회원도 받으므로 회원 모듈이 없어도 있다. */
    @Bean
    CommentNotices commentNotices(JdbcClient jdbcClient, CommentRepository repository, CommentSettings settings,
            ObjectProvider<CommentMemberLinks> members, CommentKeys keys, ServerKeys serverKeys, CommentMails mails,
            ReplayLog replayLog, PlatformTransactionManager transactionManager,
            Clock clock) {
        return new CommentNotices(jdbcClient, repository, settings, memberLinks(members), keys, CommentKeys
                .emailSealer(serverKeys), mails, replayLog, transaction(transactionManager), clock);
    }

    /**
     * 사전조치의무사업자(운영 주체의 법적 성격 질문 7이 "예")는 댓글 폼의 불법촬영물 사전 안내를 끌 수 없다: 전기통신사업법 시행령 제30조의6 ② 4호와 불법촬영물등 유통방지 고시 제8조가 게재하기
     * 전에 삭제·접속차단과 처벌을 미리 알리게 한다. "아니요"면 끌 수 있다.
     *
     * @throws IllegalStateException
     *             사전조치의무사업자인데 {@code kasl.comment.illegal-filming-notice}가 {@code false}일 때
     */
    static void requireIllegalFilmingNotice(CommentProperties properties, @Nullable SiteLegalProfiles legal) {
        if (properties.illegalFilmingNotice() || legal == null || !legal.current()
                .preventiveMeasureDuty()) {
            return;
        }
        throw new IllegalStateException(
                "kasl.comment.illegal-filming-notice가 false입니다. kasl.legal.preventive-measure-operator가 "
                        + "yes(사전조치의무사업자)면 전기통신사업법 시행령 제30조의6 ② 4호와 「불법촬영물등 유통방지를 위한 기술적·관리적 조치 기준」 "
                        + "제8조에 따라 불법촬영물등을 게재하면 삭제·접속차단되고 처벌받을 수 있다는 것을 이용자에게 미리 알려야 합니다. 설정을 삭제하거나 "
                        + "true로 수정하세요(사전조치의무사업자가 아니면 preventive-measure-operator를 수정하세요)");
    }

    /** {@code kasl.comment.reserved-nicknames}로 더한 쓸 수 없는 닉네임과, 관리자가 쓴 댓글에 보이는 이름. 회원의 닉네임에도 적용된다. */
    @Bean
    ReservedNameSource commentReservedNames(CommentProperties properties) {
        return () -> Stream.concat(properties.reservedNicknames()
                .stream(), Stream.of(properties.adminDisplayName()))
                .toList();
    }

    @Bean
    Comments comments(CommentSettings settings, CommentRepository repository,
            ObjectProvider<CommentMemberLinks> members, CommentGuards guards, CommentKeys keys, ServerKeys serverKeys,
            ReportLookup reports, ReportEdits reportEdits, CommentReportTarget reportTarget, RateLimiter rateLimiter,
            CommentMails mails, CommentNotices notices, CommentEmailCodes emailCodes, ReplayLog replayLog,
            CommentProperties properties, JdbcClient jdbcClient,
            PlatformTransactionManager transactionManager, Clock clock, ReservedNames reservedNames,
            ObjectProvider<SiteLegalProfiles> legal,
            ObjectProvider<PolicyDocuments> policyDocuments, ObjectProvider<Exposures> exposures) {
        requireIllegalFilmingNotice(properties, legal.getIfAvailable());
        Supplier<@Nullable String> privacyPolicyVersion = () -> privacyVersion(policyDocuments.getIfAvailable());
        return new Comments(settings, repository, memberLinks(members), guards, keys, new IpHasher(serverKeys,
                "kasl.comment.ip-hash"), CommentKeys.emailSealer(serverKeys), reports, reportEdits, reportTarget,
                rateLimiter, mails, notices, emailCodes,
                replayLog, properties,
                jdbcClient, transaction(transactionManager), clock, reservedNames,
                privacyPolicyVersion, () -> termsCoverGuests(policyDocuments.getIfAvailable()),
                exposures::getIfAvailable);
    }

    @Bean
    CommentAdmin commentAdmin(CommentSettings settings, CommentRepository repository, Comments comments,
            ObjectProvider<CommentMemberLinks> members, CommentGuards guards, AuditLog auditLog, ReplayLog replayLog,
            PlatformTransactionManager transactionManager, Clock clock,
            CommentRetention retention, CommentNotices notices, ReportLookup reports) {
        return new CommentAdmin(settings, repository, comments, memberLinks(members), guards, auditLog,
                replayLog, transaction(transactionManager), clock, retention, notices, reports);
    }

    /** 댓글의 자동 삭제 보류: 댓글 하나에 걸린 보류와, 회원에 걸린 보류의 기간 안에 그 회원이 쓴 댓글. */
    @Bean
    CommentRetention commentRetention(ObjectProvider<RetentionHoldOperations> holds,
            ObjectProvider<CommentMemberLinks> members) {
        return new CommentRetention(holds::getIfAvailable, memberLinks(members));
    }

    /** 정보주체 종류 {@code comment}(비회원 댓글): 제공 대장·정보주체 요구·감사 로그의 찾기. */
    @Bean
    DataSubjectKind commentDataSubjectKind(JdbcClient jdbcClient) {
        return CommentDataSubjects.kind(jdbcClient);
    }

    /**
     * 댓글 하나를 자동 삭제 보류의 대상으로 등록한다. 보류 등록 화면의 찾기는 {@link CommentHoldTargetSearch}가 한다.
     */
    @Bean
    RetentionHoldType commentRetentionHoldType(JdbcClient jdbcClient, ServerKeys serverKeys,
            ObjectProvider<CommentMemberLinks> members) {
        // 영장·법령 근거의 보류는 등록하는 순간 댓글의 사본을 뜬다: 그 뒤의 본인 수정·삭제는 평소대로다.
        // 회원 댓글의 작성자 연결은 회원 모듈이 있을 때만 있다. 바깥 구성의 빈 메소드는 회원 모듈의 타입(MemberCommentLinks는
        // MemberContentHandler를 구현한다)을 시그니처에 두지 않는다: 회원 모듈이 없는 사이트에서 클래스를 못 찾아 시작이 멈춘다
        Supplier<CommentMemberLinks> links = memberLinks(members);
        return RetentionHoldType.of(CommentFeature.TYPE, "kasl.comment.retention-type", HoldTargetReauth.NOT_REQUIRED,
                new CommentHoldTargetSearch(jdbcClient, () -> links.get().available()),
                new CommentHoldSnapshots(jdbcClient, CommentKeys.emailSealer(serverKeys),
                        () -> links.get().available()));
    }

    /** 댓글과 그 묶음, 유출 통지를 받은 비회원 댓글은 댓글의 보류 종류로 지킨다. */
    @Bean
    RetentionTables commentRetentionTables(
            @Qualifier("commentRetentionHoldType") RetentionHoldType commentRetentionHoldType) {
        return RetentionTables.heldBy(commentRetentionHoldType, "kasl.comment", "kasl.comment_thread",
                "kasl.comment_incident_recipient");
    }

    /** 댓글 모듈의 설정과 일회성 데이터. */
    @Bean
    RetentionTables commentSettingRetentionTables() {
        return RetentionTables.notHeld("댓글을 쓸 수 있는 사람·검토 방식 설정, 금지어, 기한이 있는 방문자 막기(IP 해시), 본인 삭제 확인 링크(24시간),"
                + " 비회원 이메일의 인증 코드(인증 뒤 30분까지. 주소는 키 있는 해시로만 있다),"
                + " 댓글 알림의 묶음(보낸 뒤 이틀. 받는 사람은 키 있는 해시로만 있다): 설정 값이거나"
                + " 기한이 지나면 지우는 일회성 데이터다. 댓글의 글은 없다", "kasl.comment_target_setting", "kasl.comment_banned_word",
                "kasl.comment_block", "kasl.comment_delete_token", "kasl.comment_email_code", "kasl.comment_notice",
                "kasl.comment_notice_item");
    }

    /** 댓글을 밤마다의 개인정보 노출 점검에 내준다(종류 {@code comment}). */
    @Bean
    ExposureSource commentExposureSource(CommentRepository repository, CommentAdmin admin) {
        return new CommentExposureSource(repository, admin);
    }

    /** 댓글을 신고 모듈(kasl-moderation)의 신고 기능에 등록한다(종류 {@code comment}). */
    @Bean
    CommentReportTarget commentReportTarget(CommentRepository repository, CommentSettings settings,
            ObjectProvider<CommentMemberLinks> members, ServerKeys serverKeys, ObjectProvider<ContentPurges> purges,
            CommentRetention retention, AuditLog auditLog, Clock clock) {
        return new CommentReportTarget(repository, settings, memberLinks(members), CommentKeys.emailSealer(serverKeys),
                purges::getIfAvailable, retention, auditLog, clock);
    }

    /** 글의 영구 삭제, 보관 기간 정리, 다시 적용. 신고된 댓글이 달린 원본 글의 영구 삭제를 미루는 확인 장치이기도 하다. */
    @Bean
    CommentLifecycle commentLifecycle(CommentRepository repository, CommentGuards guards,
            CommentEmailCodes emailCodes, AuditLog auditLog, ReplayLog replayLog, ReportLookup reports,
            CommentRetention retention, CommentProperties properties,
            JdbcClient jdbcClient, PlatformTransactionManager transactionManager, Clock clock,
            ObjectProvider<Exposures> exposures) {
        return new CommentLifecycle(repository, guards, emailCodes, auditLog, replayLog, reports, retention, properties,
                jdbcClient,
                transaction(transactionManager), clock, exposures::getIfAvailable);
    }

    @Bean
    CommentJobs commentJobs(CommentLifecycle lifecycle) {
        return new CommentJobs(lifecycle);
    }

    /** 목록의 "댓글 n". */
    @Bean
    CommentCounts commentCounts(CommentRepository repository) {
        return repository::counts;
    }

    /**
     * 처리방침에 적히는 사실. 댓글을 받는 곳이 없으면 비어 있다. 있으면 작성자 IP 해시의 보관 기간과 방문자를 막는 최대 기간, 비회원 댓글을 받으면 그 항목(닉네임, 비밀번호 해시, IP 해시, 통지용
     * 이메일(선택), 따로 동의하는 답글 알림(선택)), 회원 댓글을 받는지를 적는다. 관리자가 비회원 댓글을 켜고 끄면 값이 바뀌어 "갱신 필요"가 뜬다.
     */
    @Bean
    PolicyFactProvider commentPolicyFacts(CommentSettings settings, CommentProperties properties) {
        return () -> {
            List<PolicyFact> facts = new ArrayList<>();
            if (settings.targets()
                    .isEmpty()) {
                return facts;
            }
            boolean guests = settings.guestsEnabledAnywhere();
            boolean members = settings.membersEnabledAnywhere();
            if (!guests && !members) {
                return facts;
            }
            facts.add(PolicyFact.of("comment.ip-hash-retention", properties.ipHashRetention()
                    .toString()));
            // 막은 방문자의 IP 해시는 막은 기간(최대 30일)만 둔다: 처리방침의 댓글 행에 적는다
            facts.add(PolicyFact.of("comment.block-max", Period.ofDays(CommentGuards.BLOCK_MAX_DAYS)
                    .toString()));
            if (guests) {
                facts.add(PolicyFact.of("comment.guest", "nickname,password-hash,ip-hash,email-optional,"
                        + "reply-notice-optional"));
            }
            if (members) {
                facts.add(PolicyFact.of("comment.member", "on"));
            }
            return facts;
        };
    }

    /** 대시보드의 "이번 주": 댓글 메뉴를 볼 수 있는 관리자에게 새로 쓰인 댓글의 수. */
    @Bean
    WeeklyCountProvider commentWeeklyCounts(CommentRepository repository) {
        return (admin, since) -> admin.has(CommentFeature.MENU, PermissionAction.VIEW)
                ? List.of(new WeeklyCount("comments-written", "kasl.comment.dashboard.written",
                        repository.countCreatedSince(since), "comments-all"))
                : List.of();
    }

    /** 점검 알림: 승인을 기다리는 댓글. */
    @Bean
    ReviewAlertProvider commentReviewAlerts(CommentRepository repository, CommentSettings settings) {
        return ReviewAlertProvider.of(CommentReviewAlertType.class, () -> {
            List<ReviewAlert> alerts = new ArrayList<>();
            repository.pendingSummary()
                    .ifPresent(summary -> alerts.add(ReviewAlert.counted(CommentReviewAlertType.PENDING, "waiting",
                            summary.count())));
            return alerts;
        });
    }

    /** 유출 통지의 비회원 댓글 메일 경로. 사고·신고 기록은 코어의 유출 사고가 맡는다. */
    @Bean
    @ConditionalOnBean({PrivacyIncidents.class, IncidentNoticeDrafts.class})
    CommentIncidentChannel commentIncidentChannel(JdbcClient jdbcClient, PrivacyIncidents incidents,
            IncidentNoticeDrafts drafts, ServerKeys keys, AuditLog auditLog,
            PlatformTransactionManager transactionManager, MessageSource messages) {
        return new CommentIncidentChannel(jdbcClient, incidents, drafts, CommentKeys.emailSealer(keys), auditLog,
                transaction(
                        transactionManager),
                messages);
    }

    private static Supplier<CommentMemberLinks> memberLinks(ObjectProvider<CommentMemberLinks> members) {
        return () -> members.getIfAvailable(() -> CommentMemberLinks.NONE);
    }

    /** 마스터 키를 변경해도 비회원의 비밀번호와 통지용 이메일을 계속 쓴다. */
    @Bean
    RekeyTargetProvider commentRekeyTargets(ServerKeys keys, JdbcClient jdbcClient,
            PlatformTransactionManager transactionManager) {
        List<RekeyTarget> targets = List.of(
                SealedColumn.of(CommentKeys.passwordSealer(keys), "kasl.comment.rekey.password")
                        .column("kasl.comment", "password_hash")
                        .context(row -> CommentKeys.passwordContext(row.get("id")))
                        .build(jdbcClient, transactionManager),
                SealedColumn.of(CommentKeys.emailSealer(keys), "kasl.comment.rekey.guest-email")
                        .column("kasl.comment", "guest_email")
                        .context(row -> Comments.emailContext(row.get("id")))
                        .build(jdbcClient, transactionManager));
        return () -> targets;
    }

    /** 웹 서버가 뜨는 앱 모드의 API. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class WebConfiguration {

        @Bean
        CommentPublicController commentPublicController(Comments comments, CommentNotices notices,
                CommentEmailCodes emailCodes, ClientIpResolver clientIpResolver) {
            return new CommentPublicController(comments, notices, emailCodes, clientIpResolver);
        }

        /** 댓글 대상의 공개 범위를 첫 HTML에 싣는다(화면이 공개 범위를 따로 적지 않는다). */
        @Bean
        CommentTargetsLayoutData commentTargetsLayoutData(Comments comments) {
            return new CommentTargetsLayoutData(comments);
        }

        @Bean
        CommentAdminController commentAdminController(CommentAdmin admin, CommentSettings settings,
                CommentGuards guards, PlatformTransactionManager transactionManager,
                ObjectProvider<PolicyDocuments> policyDocuments) {
            return new CommentAdminController(admin, settings, guards, transaction(transactionManager),
                    () -> termsCoverGuests(policyDocuments.getIfAvailable()), () -> privacyVersion(policyDocuments
                            .getIfAvailable()) != null);
        }

        /** 로그인 없이 부르는 댓글 API. 쓰기는 모두 CSRF를 검사하고 IP별 횟수 제한을 건다. */
        @Bean
        PublicEndpointProvider commentPublicEndpoints() {
            return () -> List.of(PublicEndpoint.get(CommentPublicController.FORM_TOKEN, FORM_TOKEN),
                    PublicEndpoint.of(HttpMethod.POST, CommentPublicController.CREATE, GUEST_WRITE),
                    PublicEndpoint.of(HttpMethod.POST, CommentPublicController.EDIT, GUEST_CHANGE),
                    PublicEndpoint.of(HttpMethod.POST, CommentPublicController.OWN, GUEST_CHANGE),
                    PublicEndpoint.of(HttpMethod.POST, CommentPublicController.GUEST_STATES, GUEST_STATE),
                    PublicEndpoint.of(HttpMethod.POST, CommentPublicController.DELETE, GUEST_CHANGE),
                    PublicEndpoint.of(HttpMethod.POST, CommentPublicController.DELETE_LINK, DELETE_LINK),
                    PublicEndpoint.of(HttpMethod.POST, CommentPublicController.DELETE_BY_LINK, LINK_USE),
                    PublicEndpoint.of(HttpMethod.POST, CommentPublicController.NOTICE_OFF, LINK_USE),
                    PublicEndpoint.of(HttpMethod.POST, CommentPublicController.EMAIL_CODE, EMAIL_CODE),
                    PublicEndpoint.of(HttpMethod.POST, CommentPublicController.EMAIL_CODE_VERIFY, EMAIL_CODE_CHECK),
                    PublicEndpoint.of(HttpMethod.POST, CommentPublicController.EMAIL_CODE_EXTEND, EMAIL_CODE_CHECK),
                    PublicEndpoint.of(HttpMethod.POST, CommentPublicController.EMAIL_REMOVE, LINK_USE));
        }

        /** 유출 통지의 비회원 댓글 메일 API. 경로 빈은 바깥 설정에 있어 늦게 찾는다. */
        @Bean
        CommentIncidentNoticeController commentIncidentNoticeController(
                ObjectProvider<CommentIncidentChannel> channel) {
            return new CommentIncidentNoticeController(channel::getIfAvailable);
        }
    }

    /**
     * 회원 모듈이 함께 켜졌을 때: 회원 댓글, 탈퇴·보호자 동의 처리({@code MemberContentHandler}), 회원의 알림 설정. 회원 모듈의 클래스가 있어도 그 자동 구성이 꺼져
     * 있으면(사이트가 뺐으면) 켜지 않는다: 비회원 댓글만 받는다.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "dev.isaacwell.kasl.member.KaslMemberAutoConfiguration")
    @ConditionalOnBean(type = "dev.isaacwell.kasl.member.KaslMemberAutoConfiguration")
    static class MemberConfiguration {

        /**
         * 회원 댓글의 작성자 연결과 알림 설정. 작성자 연결은 댓글의 보류 종류로 지키고, 알림 설정은 보류 대상이 아니다.
         */
        @Bean
        RetentionTables commentMemberRetentionTables(
                @Qualifier("commentRetentionHoldType") RetentionHoldType commentRetentionHoldType) {
            return RetentionTables.heldBy(commentRetentionHoldType, "kasl.comment_member_author");
        }

        @Bean
        RetentionTables commentMemberNoticeRetentionTables() {
            return RetentionTables.notHeld("회원의 댓글 알림 설정: 설정 값이다", "kasl.comment_member_setting");
        }

        @Bean
        MemberCommentLinks memberCommentLinks(JdbcClient jdbcClient, CommentRepository repository,
                ReportLookup reports, Clock clock, ObjectProvider<Comments> comments) {
            return new MemberCommentLinks(jdbcClient, repository, reports, clock, comments::getObject);
        }

        /** 탈퇴한 회원이 남긴 댓글을 정보주체 요구로 지운다. */
        @Bean
        CommentWithdrawnContent commentWithdrawnContent(CommentRepository repository, CommentSettings settings,
                ObjectProvider<CommentMemberLinks> members, Comments comments, CommentRetention retention) {
            return new CommentWithdrawnContent(repository, settings, memberLinks(members), comments, retention);
        }

        /** 웹 서버가 뜨는 앱 모드의 회원 API. */
        @Configuration(proxyBeanMethods = false)
        @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
        static class MemberWebConfiguration {

            @Bean
            CommentMemberController commentMemberController(Comments comments, CommentNotices notices,
                    ClientIpResolver clientIpResolver) {
                return new CommentMemberController(comments, notices, clientIpResolver);
            }
        }
    }

    /** 기본 게시판이 함께 있을 때: 게시판 글의 댓글(게시판마다, 기본 끔). */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "dev.isaacwell.kasl.board.BoardFeature")
    static class BoardConfiguration {

        @Bean
        CommentTarget boardPostComments(ContentTypes contentTypes, JdbcClient jdbcClient, DeclaredBoards declared) {
            return BoardCommentTargets.target(contentTypes, jdbcClient, declared);
        }

        /** 게시판 편집 화면의 "이 게시판의 댓글" 요약. */
        @Configuration(proxyBeanMethods = false)
        @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
        static class BoardWebConfiguration {

            @Bean
            BoardCommentSummaryController boardCommentSummaryController(CommentSettings settings) {
                return new BoardCommentSummaryController(settings);
            }
        }
    }
}
