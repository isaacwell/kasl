package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminMenus;
import dev.isaacwell.kasl.core.internal.CurrentActorIdProvider;
import dev.isaacwell.kasl.files.FileAccess;
import dev.isaacwell.kasl.files.FileOwnerType;
import dev.isaacwell.kasl.files.FileOwnerTypes;
import dev.isaacwell.kasl.files.HtmlBodies;
import dev.isaacwell.kasl.files.ImageSlots;
import dev.isaacwell.kasl.files.LinkedImages;
import dev.isaacwell.kasl.files.MediaUrls;
import dev.isaacwell.kasl.files.StoredFileOperations;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.files.internal.BodyHtmlRenderer;
import dev.isaacwell.kasl.files.internal.BodySaveCheck;
import dev.isaacwell.kasl.files.internal.FileRepository;
import dev.isaacwell.kasl.files.internal.VideoDescriptionAudit;
import dev.isaacwell.kasl.html.HtmlSanitizer;
import dev.isaacwell.kasl.html.VideoProvider;
import dev.isaacwell.kasl.html.VideoProviders;
import dev.isaacwell.kasl.html.internal.EditorController;
import dev.isaacwell.kasl.html.internal.HtmlCleaner;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.publishing.AiAssistMarks;
import dev.isaacwell.kasl.publishing.ContentPurgeGuard;
import dev.isaacwell.kasl.publishing.ContentPurges;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.publishing.ContentTypes;
import dev.isaacwell.kasl.publishing.InitialContent;
import dev.isaacwell.kasl.publishing.internal.InitialContents;
import dev.isaacwell.kasl.publishing.HeldPurgeHandler;
import dev.isaacwell.kasl.publishing.PublicContentSearch;
import dev.isaacwell.kasl.publishing.Publishing;
import dev.isaacwell.kasl.publishing.Translations;
import dev.isaacwell.kasl.publishing.internal.ContentLocaleAlertType;
import dev.isaacwell.kasl.publishing.internal.ContentLocales;
import dev.isaacwell.kasl.publishing.internal.ContentLocalesController;
import dev.isaacwell.kasl.publishing.internal.ContentPurgeHoldStore;
import dev.isaacwell.kasl.publishing.internal.ContentReplayHandlers;
import dev.isaacwell.kasl.publishing.internal.ContentTables;
import dev.isaacwell.kasl.publishing.internal.ImageDescriptionRequests;
import dev.isaacwell.kasl.publishing.internal.ImageDescriptionRequestsController;
import dev.isaacwell.kasl.publishing.internal.MembersOnlyDataSourcePostProcessor;
import dev.isaacwell.kasl.publishing.internal.MembersOnlyTables;
import dev.isaacwell.kasl.publishing.internal.PublicExposure;
import dev.isaacwell.kasl.publishing.internal.ReadOnlyDatabase;
import dev.isaacwell.kasl.publishing.internal.ScheduledPublisher;
import dev.isaacwell.kasl.publishing.internal.TranslationController;
import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayFinisher;
import dev.isaacwell.kasl.review.ReviewAlertProvider;
import dev.isaacwell.kasl.review.internal.CoreReviewAlertType;
import dev.isaacwell.kasl.security.AdminMenuKeys;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.tags.Tags;
import dev.isaacwell.kasl.tags.internal.TagAdminController;
import dev.isaacwell.kasl.tags.internal.TagStore;
import dev.isaacwell.kasl.trash.TrashOperations;
import dev.isaacwell.kasl.trash.internal.TrashController;
import dev.isaacwell.kasl.viewcount.ViewCounts;
import jakarta.persistence.EntityManagerFactory;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.task.TaskDecorator;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import dev.isaacwell.kasl.i18n.TypeNameSource;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * 콘텐츠 기반의 자동 구성: HTML 정화와 본문 출력, 공개 상태({@code Publishing})와 예약 공개, 휴지통, 그 다시 적용 처리기 ({@code docs/recipes/README.md}
 * "코어가 제공하는 기능").
 *
 * <p>
 * 기능은 {@link ContentType} 빈으로 자기 종류를 알린다. 예약 작업({@code ContentScheduledJobs})은 {@link KaslSchedulingAutoConfiguration}이
 * 등록한다.
 */
@AutoConfiguration(after = {KaslFilesAutoConfiguration.class, KaslI18nAutoConfiguration.class}, before = {
        KaslSecurityAutoConfiguration.class, KaslSchedulingAutoConfiguration.class})
@ConditionalOnBean({StoredFileOperations.class, EntityManagerFactory.class})
public class KaslContentAutoConfiguration {

    /** 다시 적용 마무리의 순서: 파일의 공개 상태 재계산(1000)보다 먼저 글과 파일 소유자의 공개 범위를 맞춘다. */
    public static final int REPLAY_FINISH_OWNER_VISIBILITY_ORDER = 900;

    // ---- HTML ----

    @Bean
    VideoProviders videoProviders(ObjectProvider<VideoProvider> providers, KaslProperties properties) {
        return new VideoProviders(providers.orderedStream()
                .toList(),
                properties.html()
                        .embedOrigins());
    }

    @Bean
    HtmlSanitizer htmlSanitizer(VideoProviders videoProviders, KaslProperties properties) {
        return new HtmlSanitizer(videoProviders, properties.html()
                .lightBackground());
    }

    @Bean
    BodyHtmlRenderer bodyHtmlRenderer(VideoProviders videoProviders, FileRepository repository, MediaUrls mediaUrls,
            ImageSlots slots, MessageSource messages, KaslProperties properties) {
        KaslProperties.Html html = properties.html();
        return new BodyHtmlRenderer(new HtmlCleaner(videoProviders, html.lightBackground()), repository, mediaUrls,
                slots, videoProviders, messages, properties.theme()
                        .dark()
                        .enabled(),
                html.darkBackground());
    }

    @Bean
    LinkedImages linkedImages(StoredFileOperations files, FileAccess access) {
        return new LinkedImages(files, access);
    }

    /** 동영상에 "화면 해설 필요 없음"을 고른 본문의 저장을 감사 로그에 남긴다. */
    @Bean
    VideoDescriptionAudit videoDescriptionAudit(AuditLog auditLog) {
        return new VideoDescriptionAudit(auditLog);
    }

    @Bean
    HtmlBodies htmlBodies(HtmlSanitizer sanitizer, LinkedImages images, BodyHtmlRenderer renderer,
            ObjectProvider<BodySaveCheck> checks, FileOwnerTypes ownerTypes) {
        return new HtmlBodies(sanitizer, images, renderer, () -> checks.orderedStream()
                .toList(), ownerTypes);
    }

    // ---- 공개 상태, 휴지통 ----

    @Bean
    ContentTypes contentTypes(ObjectProvider<ContentType<?>> types) {
        List<ContentType<?>> registered = types.orderedStream()
                .toList();
        return new ContentTypes(registered);
    }

    /**
     * 콘텐츠 종류의 이름(휴지통의 종류 이름과 같은 메시지 키)을 공용 도우미에 알린다.
     */
    @Bean
    @Order(100)
    TypeNameSource contentTypeNames(ObjectProvider<ContentTypes> types) {
        return () -> {
            Map<String, String> keys = new LinkedHashMap<>();
            types.getObject()
                    .all()
                    .forEach(type -> keys.put(type.type(), type.labelKey()));
            return keys;
        };
    }

    /**
     * 회원만 보는 글의 테이블: 회원 전용 콘텐츠 종류와 코어 밖의 모듈이 알리는 회원 전용 대상(신고 대상).
     */
    @Bean
    MembersOnlyTables membersOnlyTables(ObjectProvider<ContentTypes> types,
            ObjectProvider<MembersOnlyTables.Source> sources) {
        return new MembersOnlyTables(types, sources);
    }

    /**
     * 앱의 데이터 소스를 감싸 공개 노출 경로(공개 API의 읽기, {@code /api} 밖의 요청, 첫 HTML, sitemap, RSS)에서 회원만 보는 글의 테이블을 읽는 SQL을 JDBC 층에서
     * 막는다. JPA, {@code JdbcClient}, {@code JdbcTemplate}이 모두 지난다.
     */
    @Bean
    static BeanPostProcessor kaslMembersOnlyDataSource(ObjectProvider<MembersOnlyTables> tables) {
        return new MembersOnlyDataSourcePostProcessor(tables);
    }

    /**
     * Spring이 관리하는 실행기({@code @Async}, 앱의 작업 실행기)로 넘긴 일에 공개 노출 범위와 DB에 쓰지 않는 범위를 잇는다. Spring Boot는
     * {@link TaskDecorator} 빈을 모두 함께 적용하므로 사이트의 것도 그대로 쓰인다.
     */
    @Bean
    TaskDecorator kaslPublicExposureTaskDecorator() {
        return task -> PublicExposure.propagate(ReadOnlyDatabase.propagate(task));
    }

    /**
     * 사이트가 선언한 처음 내용을 앱을 시작할 때 저장한다. 서버 명령은 자료를 만들지 않으므로 앱 모드에서만 등록한다.
     */
    @Bean
    @ConditionalOnAppMode
    @ConditionalOnBean(InitialContent.class)
    InitialContents initialContents(ObjectProvider<InitialContent> contents, ContentTypes types, KaslLocales locales,
            HtmlSanitizer sanitizer, AuditLog auditLog, JdbcClient jdbcClient,
            PlatformTransactionManager transactionManager) {
        return new InitialContents(contents.orderedStream()
                .toList(), types, locales, sanitizer, auditLog, jdbcClient, transactionManager);
    }

    @Bean
    ContentTables contentTables(JdbcClient jdbcClient) {
        return new ContentTables(jdbcClient);
    }

    /**
     * 등록된 콘텐츠 종류의 테이블에 코어가 다루는 열(공개 상태, 휴지통, 제목, 정화 규칙 버전)이 모두 있는지 시작할 때 확인한다. 빠져 있으면 시작을 막는다.
     */
    @Bean
    SmartInitializingSingleton contentTypeSchemaValidator(ContentTypes types, ContentTables tables) {
        return () -> {
            List<String> problems = new ArrayList<>();
            for (ContentType<?> type : types.all()) {
                for (String problem : tables.missingColumns(type)) {
                    problems.add("콘텐츠 종류 " + type.type() + ": " + problem);
                }
            }
            if (!problems.isEmpty()) {
                throw new IllegalStateException("콘텐츠 종류의 테이블이 등록과 맞지 않습니다(스키마 변경 파일을 확인하세요):\n  "
                        + String.join("\n  ", problems));
            }
        };
    }

    /**
     * 콘텐츠 종류와 파일 소유자 종류에 적은 메뉴 키가 등록된 관리자 메뉴인지 시작할 때 확인한다. 틀리면 그 메뉴의 권한을 받은 관리자에게 휴지통의 글, 번역, 글에 연결한 파일이 보이지 않는데
     * 최고관리자에게는 보여 드러나지 않으므로 시작을 막는다. 관리자 인증이 없는 구성이면 보지 않는다.
     */
    @Bean
    SmartInitializingSingleton contentMenuKeyValidator(ContentTypes types, FileOwnerTypes ownerTypes,
            ObjectProvider<AdminMenus> adminMenus) {
        return () -> {
            AdminMenus menus = adminMenus.getIfAvailable();
            if (menus != null) {
                requireMenuKeys(types.all(), ownerTypes.all(), menus.actionsByKey());
            }
        };
    }

    static void requireMenuKeys(List<ContentType<?>> types, List<FileOwnerType> ownerTypes,
            Map<String, Set<PermissionAction>> menus) {
        List<String> problems = new ArrayList<>();
        for (ContentType<?> type : types) {
            AdminMenuKeys.problem("콘텐츠 종류(ContentType) " + type.type(), type.menu(), null, menus)
                    .ifPresent(problems::add);
        }
        for (FileOwnerType type : ownerTypes) {
            String menu = type.menu();
            // 메뉴가 없으면 최고관리자만 편집하는 종류다
            if (menu != null) {
                AdminMenuKeys.problem("파일 소유자 종류(FileOwnerType) " + type.type(), menu, null, menus)
                        .ifPresent(problems::add);
            }
        }
        if (!problems.isEmpty()) {
            throw new IllegalStateException("등록에 지정한 관리자 메뉴의 키가 잘못됐습니다:\n  " + String.join("\n  ", problems));
        }
    }

    @Bean
    Publishing publishing(ContentTypes types, FileOwnerTypes ownerTypes, StoredFileOperations files,
            ContentTables tables,
            AuditLog auditLog, ReplayLog replayLog, ApplicationEventPublisher events, Clock clock) {
        return new Publishing(types, ownerTypes, files, tables, auditLog, replayLog, events, clock);
    }

    @Bean
    ScheduledPublisher scheduledPublisher(ContentTypes types, ContentTables tables, Publishing publishing,
            AuditLog auditLog, EntityManagerFactory entityManagerFactory,
            PlatformTransactionManager transactionManager, Clock clock) {
        return new ScheduledPublisher(types, tables, publishing, auditLog,
                SharedEntityManagerCreator.createSharedEntityManager(entityManagerFactory), transactionManager, clock);
    }

    @Bean
    TrashOperations trash(ContentTypes types, ContentTables tables, Publishing publishing, StoredFiles files,
            FileOwnerTypes ownerTypes, AuditLog auditLog, ReplayLog replayLog,
            ObjectProvider<CurrentActorIdProvider> actorIdProvider, ObjectProvider<ViewCounts> viewCounts,
            ObjectProvider<AiAssistMarks> aiAssistMarks, Tags tags, ContentPurges purges, MessageSource messages,
            Clock clock, KaslProperties properties) {
        return new TrashOperations(types, tables, publishing, files, ownerTypes, auditLog, replayLog, actorIdProvider,
                viewCounts, aiAssistMarks, tags, purges, messages, clock, properties.trash()
                        .retention());
    }

    /**
     * 글의 영구 삭제 알림과 영구 삭제 전의 확인. 휴지통과, 휴지통 없이 지우는 기능이 부른다. 알림을 받은 쪽은 댓글처럼 글에 딸린 것을 지운다.
     *
     * <p>
     * 확인과 마무리를 맡는 빈(휴지통, 신고·댓글 모듈)은 쓸 때 꺼낸다. 그 빈들이 이 빈을 주입받기 때문이다.
     */
    @Bean
    ContentPurges contentPurges(ApplicationEventPublisher events, ObjectProvider<ContentPurgeGuard> guards,
            ObjectProvider<HeldPurgeHandler> handlers, AuditLog auditLog, JdbcClient jdbcClient,
            PlatformTransactionManager transactionManager, Clock clock) {
        return new ContentPurges(events, () -> guards.orderedStream()
                .toList(),
                () -> handlers.orderedStream()
                        .toList(),
                auditLog, new ContentPurgeHoldStore(jdbcClient), new TransactionTemplate(transactionManager), clock);
    }

    /** 글의 태그. 쓰는 기능만 부른다. 글을 영구 삭제하면 휴지통이 함께 지운다. */
    @Bean
    Tags tags(JdbcClient jdbcClient, ContentTypes types, AuditLog auditLog) {
        return new Tags(new TagStore(jdbcClient), types, auditLog);
    }

    /** 공개된 콘텐츠의 키워드 검색(방문자 AI의 지식). */
    @Bean
    PublicContentSearch publicContentSearch(ContentTypes types, ContentTables tables) {
        return new PublicContentSearch(types, tables);
    }

    /** 번역 묶음과 "번역 만들기". 콘텐츠 종류에 {@code withTranslation}을 붙이면 그 종류를 지원한다. */
    @Bean
    Translations translations(ContentTypes types, EntityManagerFactory entityManagerFactory, KaslLocales locales,
            HtmlBodies bodies, AuditLog auditLog, ObjectProvider<AiAssistMarks> aiAssistMarks,
            ContentTables tables) {
        return new Translations(types, SharedEntityManagerCreator.createSharedEntityManager(entityManagerFactory),
                locales, bodies, auditLog, aiAssistMarks, tables);
    }

    /** 글의 언어와 사이트 언어 목록을 맞대어 본다: 관리자 목록의 언어 필터, 꺼진 언어의 글 알림. */
    @Bean
    ContentLocales contentLocales(ContentTypes types, ContentTables tables, KaslLocales locales,
            MessageSource messages) {
        return new ContentLocales(types, tables, locales, messages);
    }

    /** 꺼진 언어의 글이 있으면 콘텐츠 종류마다 점검 알림을 띄운다. 지울 법적 근거가 없어 지우지 않는다. */
    @Bean
    ReviewAlertProvider contentLocaleReviewAlerts(ContentLocales contentLocales) {
        return ReviewAlertProvider.of(ContentLocaleAlertType.class, contentLocales::reviewAlerts);
    }

    /** 이미지 설명 요청이 남은 글: 그 종류를 고칠 수 있는 관리자의 알림과 목록 화면. */
    @Bean
    ImageDescriptionRequests imageDescriptionRequests(ContentTypes types, ContentTables tables,
            StoredFileOperations files,
            MessageSource messages) {
        return new ImageDescriptionRequests(types, tables, files, messages);
    }

    @Bean
    ReviewAlertProvider imageDescriptionReviewAlerts(ImageDescriptionRequests imageDescriptionRequests) {
        return ReviewAlertProvider.of(CoreReviewAlertType.class, imageDescriptionRequests::reviewAlerts);
    }

    /** 앱이 뜬 뒤 꺼진 언어의 글을 WARN 로그로 알린다. */
    @Bean
    ApplicationListener<ApplicationReadyEvent> contentLocalesStartWarning(ContentLocales contentLocales) {
        return event -> contentLocales.warnOnStart();
    }

    // ---- 다시 적용 ----

    @Bean
    ContentReplayHandlers contentReplayHandlers(ContentTypes types, ContentTables tables, TrashOperations trash,
            StoredFiles files,
            FileOwnerTypes ownerTypes, Clock clock) {
        return new ContentReplayHandlers(types, tables, trash, files, ownerTypes, clock);
    }

    @Bean
    ReplayHandler contentUnpublishReplayHandler(ContentReplayHandlers handlers) {
        return handlers.unpublish();
    }

    @Bean
    ReplayHandler contentTrashReplayHandler(ContentReplayHandlers handlers) {
        return handlers.trash();
    }

    @Bean
    ReplayHandler contentPurgeReplayHandler(ContentReplayHandlers handlers) {
        return handlers.purge();
    }

    @Bean
    @Order(REPLAY_FINISH_OWNER_VISIBILITY_ORDER)
    ReplayFinisher contentVisibilityReplayFinisher(ContentReplayHandlers handlers) {
        return handlers.ownerVisibilitySync();
    }

    /** 마무리: 휴지통에 있는 글의 보관 기간을 복원한 때부터 다시 잰다. */
    @Bean
    @Order(100)
    ReplayFinisher contentTrashReplayFinisher(ContentReplayHandlers handlers) {
        return handlers.trashDeadlines();
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class WebConfiguration {

        @Bean
        TrashController trashController(TrashOperations trash) {
            return new TrashController(trash);
        }

        @Bean
        ContentLocalesController contentLocalesController(ContentLocales contentLocales) {
            return new ContentLocalesController(contentLocales);
        }

        @Bean
        ImageDescriptionRequestsController imageDescriptionRequestsController(
                ImageDescriptionRequests imageDescriptionRequests) {
            return new ImageDescriptionRequestsController(imageDescriptionRequests);
        }

        @Bean
        TranslationController translationController(Translations translations) {
            return new TranslationController(translations);
        }

        @Bean
        TagAdminController tagAdminController(Tags tags, ContentTypes types, KaslLocales locales) {
            return new TagAdminController(tags, types, locales);
        }

        @Bean
        EditorController editorController(VideoProviders providers) {
            return new EditorController(providers);
        }
    }
}
