package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.core.internal.ProblemResponseWriter;
import dev.isaacwell.kasl.files.CachePurger;
import dev.isaacwell.kasl.files.DocumentRule;
import dev.isaacwell.kasl.files.EicarOnlyScanner;
import dev.isaacwell.kasl.files.FileAccess;
import dev.isaacwell.kasl.files.FileCopyGuard;
import dev.isaacwell.kasl.files.FileOwnerType;
import dev.isaacwell.kasl.files.FileOwnerTypes;
import dev.isaacwell.kasl.files.FileQuarantine;
import dev.isaacwell.kasl.files.FileStore;
import dev.isaacwell.kasl.files.FileUploads;
import dev.isaacwell.kasl.files.FileVault;
import dev.isaacwell.kasl.files.ImageIngest;
import dev.isaacwell.kasl.files.ImageProcessingException;
import dev.isaacwell.kasl.files.ImageProcessor;
import dev.isaacwell.kasl.files.ImageSlots;
import dev.isaacwell.kasl.files.ImageTransform;
import dev.isaacwell.kasl.files.MalwareScanner;
import dev.isaacwell.kasl.files.MediaUrls;
import dev.isaacwell.kasl.files.StoredFileOperations;
import dev.isaacwell.kasl.files.internal.AdminFileController;
import dev.isaacwell.kasl.files.internal.AdminImageController;
import dev.isaacwell.kasl.files.internal.AdminImageCopyController;
import dev.isaacwell.kasl.files.internal.ClamdScanner;
import dev.isaacwell.kasl.files.internal.CloudflareCachePurger;
import dev.isaacwell.kasl.files.internal.DocumentRules;
import dev.isaacwell.kasl.files.internal.FileConsistency;
import dev.isaacwell.kasl.files.internal.FilePurgeAlerts;
import dev.isaacwell.kasl.files.internal.FilePurgeJobs;
import dev.isaacwell.kasl.files.internal.FileReplayHandlers;
import dev.isaacwell.kasl.files.internal.FileRepository;
import dev.isaacwell.kasl.files.internal.FileSettings;
import dev.isaacwell.kasl.files.internal.ImageCopies;
import dev.isaacwell.kasl.files.internal.ImageLimits;
import dev.isaacwell.kasl.files.internal.ImageSlotState;
import dev.isaacwell.kasl.files.internal.ImageVariantRegenerator;
import dev.isaacwell.kasl.files.internal.ImagingGate;
import dev.isaacwell.kasl.files.internal.ImagingSourceServer;
import dev.isaacwell.kasl.files.internal.ImgproxyImageProcessor;
import dev.isaacwell.kasl.files.internal.LocalFileStore;
import dev.isaacwell.kasl.files.internal.MediaServingFilter;
import dev.isaacwell.kasl.files.internal.NoopCachePurger;
import dev.isaacwell.kasl.files.internal.OgImageJobs;
import dev.isaacwell.kasl.files.internal.ReceivedPart;
import dev.isaacwell.kasl.files.internal.RegenerateImagesOpsCommand;
import dev.isaacwell.kasl.files.internal.SlotImageIngest;
import dev.isaacwell.kasl.files.internal.UploadBlockAlerts;
import dev.isaacwell.kasl.files.internal.UploadSizeExceptionHandler;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.publishing.internal.MembersOnlyTables;
import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayFinisher;
import dev.isaacwell.kasl.security.KaslHttpSecurityCustomizer;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.security.RekeyTarget;
import dev.isaacwell.kasl.security.RekeyTargetProvider;
import dev.isaacwell.kasl.security.RequiredSecret;
import dev.isaacwell.kasl.security.RequiredSecretProvider;
import dev.isaacwell.kasl.security.SealedColumn;
import dev.isaacwell.kasl.security.ServerKeys;
import dev.isaacwell.kasl.status.OpsAlerts;
import dev.isaacwell.kasl.status.RepeatedOpsAlerts;
import dev.isaacwell.kasl.status.internal.HostJobStatusReader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import jakarta.servlet.ServletContext;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.web.header.HeaderWriterFilter;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 파일과 미디어의 자동 구성: 저장소, 업로드 검사, 생애주기와 공개 상태, media 제공, 캐시 퍼지, 격리.
 *
 * <p>
 * 서비스와 다시 적용 처리기는 DB가 있는 모든 모드에서 켜진다(서버 명령 {@code replay}가 쓴다). media 제공 필터와 관리자 API는 웹 서버가 뜨는 앱 모드에서만 켜진다.
 *
 * <p>
 * 운영 환경에서 시작을 막는 것: 업로드 폴더({@code kasl.files.dir})가 없음, media 도메인({@code kasl.media.base-url})이 없음, 서명 키가 없거나 짧음,
 * <b>검사기가 {@code clamd} 구현이 아님</b>, 업로드 한도가 {@code StreamMaxLength} 설정값보다 큼, 캐시 퍼지 설정이 없음.
 */
@AutoConfiguration(after = {KaslCoreAutoConfiguration.class, KaslAuditAutoConfiguration.class,
        KaslReplayAutoConfiguration.class, KaslMailAutoConfiguration.class, KaslStatusAutoConfiguration.class,
        KaslAuthAutoConfiguration.class}, before = KaslSecurityAutoConfiguration.class)
@ConditionalOnBean({AuditLog.class, ReplayLog.class, MailOutbox.class, HostJobStatusReader.class, JdbcClient.class,
        PlatformTransactionManager.class})
public class KaslFilesAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(KaslFilesAutoConfiguration.class);

    /** Cloudflare API 토큰의 설정 이름. */
    static final String CLOUDFLARE_TOKEN_PROPERTY = "kasl.cache-purge.cloudflare.api-token";

    /** 캐시 퍼지 방법의 설정 이름. */
    static final String CACHE_PURGE_PROVIDER_PROPERTY = "kasl.cache-purge.provider";

    /** 시작 오류가 가리키는 운영 환경 조건 문서. */
    static final String ENVIRONMENT_DOC = "운영 환경 조건: docs/environment/README.md";

    /**
     * 파일 설정. 운영 환경에 꼭 있어야 하는 값이 없거나 한도가 서로 맞지 않으면 여기서 시작을 막는다.
     */
    @Bean
    FileSettings fileSettings(KaslProperties properties, Environment environment) {
        return FileSettings.from(properties, environment);
    }

    /**
     * 저장소. 지금은 로컬 디스크뿐이다.
     */
    @Bean
    @ConditionalOnMissingBean(FileStore.class)
    FileStore fileStore(FileSettings settings) {
        return new LocalFileStore(settings.root());
    }

    /**
     * 악성프로그램 검사기. {@code clamd} 접속 설정이 있으면 {@link ClamdScanner}다. 없으면 개발 환경은 EICAR 테스트 문자열만 잡는 테스트용 검사기를 쓰고, 운영 환경은
     * 시작하지 않는다. 사이트가 {@link MalwareScanner} 빈을 두면 이 빈은 만들지 않는다.
     */
    @Bean
    @ConditionalOnMissingBean(MalwareScanner.class)
    MalwareScanner malwareScanner(KaslProperties properties) {
        KaslProperties.Clamd clamd = properties.files()
                .clamd();
        Path socket = clamd.socket();
        String host = clamd.host();
        if (socket != null && host != null && !host.isBlank()) {
            throw new IllegalStateException("kasl.files.clamd.socket과 kasl.files.clamd.host는 하나만 지정하세요");
        }
        if (socket != null) {
            return new ClamdScanner(ClamdScanner.Endpoint.unix(socket), clamd.timeout());
        }
        if (host != null && !host.isBlank()) {
            return new ClamdScanner(ClamdScanner.Endpoint.tcp(host, clamd.port()), clamd.timeout());
        }
        if (properties.environment() == KaslEnvironment.PRODUCTION) {
            throw new IllegalStateException("업로드 검사기가 없습니다. 운영 환경에서는 업로드를 악성프로그램 검사기로 검사해야 합니다: clamd 접속 설정"
                    + "(kasl.files.clamd.socket 또는 kasl.files.clamd.host)을 지정하거나 MalwareScanner 빈을 두세요 "
                    + "(" + ENVIRONMENT_DOC + ")");
        }
        log.warn("clamd 설정이 없어 EICAR 테스트 문자열만 잡는 테스트용 검사기를 씁니다. 실제 악성프로그램은 잡지 못합니다(개발 환경 전용)");
        return new EicarOnlyScanner();
    }

    /**
     * 운영 환경에서는 검사기가 테스트 전용 구현({@link MalwareScanner#testOnly()})이면 시작을 막는다. 테스트의 검사기 빈을 등록한 채 운영에 나가는 일을 막는다. 사이트가 둔 다른
     * 구현은 받는다.
     */
    @Bean
    SmartInitializingSingleton malwareScannerValidator(MalwareScanner scanner, KaslProperties properties) {
        return () -> {
            if (properties.environment() == KaslEnvironment.PRODUCTION && scanner.testOnly()) {
                throw new IllegalStateException("운영 환경의 악성프로그램 검사기가 테스트 전용 구현(" + scanner.getClass()
                        .getName() + ")입니다. 실제 검사기(clamd 설정 또는 사이트의 MalwareScanner 빈)를 두세요");
            }
        };
    }

    /**
     * 이 사이트의 이미지 슬롯. 값이 규칙을 어기면 여기서 시작을 막는다.
     */
    @Bean
    ImageSlots imageSlots(KaslProperties properties) {
        return ImageSlots.resolve(properties.imageSlots());
    }

    /**
     * 형식별 원본 화소 한도.
     */
    @Bean
    ImageLimits imageLimits(KaslProperties properties) {
        KaslProperties.ImageLimits limits = properties.imaging()
                .limits();
        return new ImageLimits(limits.jpegPixels(), limits.progressiveJpegPixels(), limits.pngPixels());
    }

    /**
     * 이미지 처리기. {@code kasl.imaging.base-url}이 있으면 imgproxy를 부른다. 없으면 개발 환경은 "쓸 수 없음" 처리기를 쓰고(이미지 올리기를 이유와 함께 거부한다), 운영
     * 환경은 시작하지 않는다. 사이트가 {@link ImageProcessor} 빈을 두면 이 빈은 만들지 않는다.
     */
    @Bean
    @ConditionalOnMissingBean(ImageProcessor.class)
    ImageProcessor imageProcessor(KaslProperties properties, DataSource dataSource, Clock clock) {
        KaslProperties.Imaging imaging = properties.imaging();
        boolean production = properties.environment() == KaslEnvironment.PRODUCTION;
        URI baseUrl = imaging.baseUrl();
        if (baseUrl == null) {
            if (production) {
                throw new IllegalStateException("kasl.imaging.base-url이 없습니다. 운영 환경에서는 이미지를 앱 밖의 격리된 이미지 처리기로 "
                        + "처리해야 합니다: imgproxy 주소를 지정하거나 ImageProcessor 빈을 두세요 (" + ENVIRONMENT_DOC + ")");
            }
            log.warn("kasl.imaging.base-url이 없어 이미지 업로드를 받지 않습니다(개발 환경). 개발용 imgproxy를 실행하고 그 주소를 적으세요");
            return new UnavailableImageProcessor();
        }
        requireHttp("kasl.imaging.base-url", baseUrl);
        URI sourceBase = imaging.sourceBaseUrl();
        String sourceBaseUrl = null;
        if (sourceBase != null) {
            requireHttp("kasl.imaging.source-base-url", sourceBase);
            sourceBaseUrl = sourceBase.toString();
            if (sourceBaseUrl.endsWith("/")) {
                sourceBaseUrl = sourceBaseUrl.substring(0, sourceBaseUrl.length() - 1);
            }
        } else if (production) {
            throw new IllegalStateException("kasl.imaging.source-base-url이 없습니다. 이미지 처리기가 원본을 가지러 올 앱의 주소입니다"
                    + "(이미지 처리기에서 본 앱의 이름과 kasl.imaging.source-port, 예: http://app:8081, " + ENVIRONMENT_DOC + ")");
        }
        // 일회용 주소는 호출 한 번의 시간 제한보다 오래 살 이유가 없다.
        ImagingSourceServer sources = new ImagingSourceServer(imaging.sourceBindAddress(), imaging.sourcePort(),
                sourceBaseUrl, imaging.timeout(), clock);
        return new ImgproxyImageProcessor(baseUrl, sources, new ImagingGate(dataSource, imaging.queueTimeout()),
                imaging.timeout());
    }

    private static void requireHttp(String property, URI uri) {
        String scheme = uri.getScheme();
        if (uri.getHost() == null || scheme == null || !(scheme.equals("http") || scheme.equals("https"))
                || uri.getRawQuery() != null) {
            throw new IllegalStateException(property + "은 http(s) 주소여야 합니다: " + uri);
        }
    }

    /**
     * 운영 환경에서는 이미지 처리기가 테스트 전용 구현({@link ImageProcessor#testOnly()})이면 시작을 막는다. 테스트용 처리기(디코딩 없이 원본을 그대로 저장한다)를 등록한 채
     * 운영에 나가는 일을 막는다. 사이트가 둔 다른 구현은 받는다.
     */
    @Bean
    SmartInitializingSingleton imageProcessorValidator(ImageProcessor processor, KaslProperties properties) {
        return () -> {
            if (properties.environment() == KaslEnvironment.PRODUCTION && processor.testOnly()) {
                throw new IllegalStateException("운영 환경의 이미지 처리기가 테스트 전용 구현(" + processor.getClass()
                        .getName() + ")입니다. 실제 처리기(kasl.imaging.base-url 또는 사이트의 ImageProcessor 빈)를 두세요");
            }
        };
    }

    /**
     * 이미지 올리기의 처리 단계: 머리 검사, 원본 한도, 슬롯 규칙, 보관본과 사본. 사이트가 {@link ImageIngest} 빈을 등록하면 그것을 쓴다.
     */
    @Bean
    @ConditionalOnMissingBean(ImageIngest.class)
    ImageIngest imageIngest(ImageProcessor processor, ImageSlots slots, ImageLimits limits) {
        return new SlotImageIngest(processor, slots, limits);
    }

    /** 이미지 처리기 설정이 없는 개발 환경의 처리기: 아무것도 처리하지 않는다. */
    private static final class UnavailableImageProcessor implements ImageProcessor {

        @Override
        public boolean testOnly() {
            return true;
        }

        @Override
        public boolean available() {
            return false;
        }

        @Override
        public Rendered render(Source source, ImageTransform transform, Path target) {
            throw new ImageProcessingException(ImageProcessingException.Reason.UNAVAILABLE, "이미지 처리기 설정이 없습니다");
        }
    }

    /**
     * 캐시 퍼지. 운영 환경은 방법({@code kasl.cache-purge.provider})을 꼭 적는다: 빠지면 시작하지 않는다(앞단 캐시가 있는데 퍼지를 빠뜨리는 일을 막는다). 개발 환경의 기본은
     * {@code none}이다. {@code cloudflare}는 그 설정(zone id, media 도메인, API 토큰)이 없으면 시작하지 않는다. 앞단에 캐시가 없는 운영 사이트는
     * {@code none}을 적는다. 다른 CDN은 사이트가 {@link CachePurger} 빈을 둔다.
     */
    @Bean
    @ConditionalOnMissingBean(CachePurger.class)
    CachePurger cachePurger(KaslProperties properties, FileSettings settings) {
        if (provider(properties) == KaslProperties.CachePurgeProvider.NONE) {
            return new NoopCachePurger();
        }
        KaslProperties.Cloudflare cloudflare = properties.cachePurge()
                .cloudflare();
        String zoneId = cloudflare.zoneId();
        String token = cloudflare.apiToken();
        if (zoneId == null || zoneId.isBlank()) {
            throw new IllegalStateException(
                    "kasl.cache-purge.cloudflare.zone-id가 없습니다. 삭제하거나 비공개로 변경한 파일을 엣지 캐시에서 삭제할 수 없습니다. "
                            + "앞단에 캐시가 없으면 kasl.cache-purge.provider=none으로 두세요");
        }
        if (settings.mediaBaseUrl() == null) {
            throw new IllegalStateException("Cloudflare 캐시 퍼지를 사용하려면 kasl.media.base-url이 있어야 합니다(삭제할 주소를 만들 수 없습니다)");
        }
        if (token == null || token.isBlank()) {
            throw new IllegalStateException(CLOUDFLARE_TOKEN_PROPERTY + "이 없습니다(비밀 값 보관소, 캐시 퍼지 권한만 가진 API 토큰)");
        }
        return new CloudflareCachePurger(cloudflare.apiBaseUrl(), zoneId, token, cloudflare.batchSize(),
                cloudflare.timeout());
    }

    private static KaslProperties.CachePurgeProvider provider(KaslProperties properties) {
        KaslProperties.CachePurgeProvider configured = properties.cachePurge()
                .provider();
        if (configured != null) {
            return configured;
        }
        if (properties.environment() == KaslEnvironment.PRODUCTION) {
            throw new IllegalStateException(CACHE_PURGE_PROVIDER_PROPERTY
                    + "가 없습니다. 운영 환경에서는 앞단(CDN) 캐시를 비우는 방법을 지정해야 합니다: "
                    + "cloudflare 또는 앞단에 캐시가 없으면 none(다른 CDN은 CachePurger 빈을 두세요) (" + ENVIRONMENT_DOC + ")");
        }
        return KaslProperties.CachePurgeProvider.NONE;
    }

    /**
     * 서명 키는 운영 환경에서 꼭 있어야 한다. Cloudflare 캐시 퍼지를 쓰면 API 토큰도 있어야 한다({@code docs/environment/README.md}).
     */
    @Bean
    RequiredSecretProvider fileRequiredSecrets(KaslProperties properties) {
        List<RequiredSecret> secrets = new ArrayList<>();
        secrets.add(new RequiredSecret(FileSettings.SIGNING_KEY_PROPERTY,
                "서명된 임시 주소의 키(HMAC-SHA256, KASL_MEDIA_SIGNING_KEY)"));
        if (properties.cachePurge()
                .provider() == KaslProperties.CachePurgeProvider.CLOUDFLARE) {
            secrets.add(new RequiredSecret(CLOUDFLARE_TOKEN_PROPERTY, "Cloudflare 캐시 퍼지 API 토큰(캐시 퍼지 권한만)"));
        }
        return () -> secrets;
    }

    @Bean
    MediaUrls mediaUrls(FileSettings settings, Clock clock) {
        return new MediaUrls(settings.mediaBaseUrl(), settings.mediaHost(), settings.signingKey()
                .getBytes(StandardCharsets.UTF_8), clock);
    }

    @Bean
    FileRepository fileRepository(JdbcClient jdbcClient) {
        return new FileRepository(jdbcClient);
    }

    @Bean
    FilePurgeJobs filePurgeJobs(JdbcClient jdbcClient, PlatformTransactionManager transactionManager, FileStore store,
            CachePurger purger, MediaUrls mediaUrls, Clock clock) {
        return new FilePurgeJobs(jdbcClient, transactionManager, store, purger, mediaUrls, clock);
    }

    /** 오래 끝내지 못한 삭제·퍼지의 알림. 운영 알림 메일은 쓸 수 있을 때만 보낸다. */
    @Bean
    FilePurgeAlerts filePurgeAlerts(FilePurgeJobs jobs, ObjectProvider<RepeatedOpsAlerts> opsAlerts, Clock clock) {
        return new FilePurgeAlerts(jobs, opsAlerts.getIfAvailable(), clock);
    }

    /**
     * 등록된 파일 소유자 종류. 기능이 {@link FileOwnerType} 빈으로 등록한 것을 모은다.
     */
    @Bean
    FileOwnerTypes fileOwnerTypes(ObjectProvider<FileOwnerType> types) {
        return new FileOwnerTypes(types.orderedStream()
                .toList());
    }

    /**
     * 자리마다 받을 문서의 형식과 크기. 기능이 {@link DocumentRule} 빈으로 등록한 것을 모은다.
     */
    @Bean
    DocumentRules documentRules(ObjectProvider<DocumentRule> rules, FileOwnerTypes ownerTypes, FileSettings settings) {
        return new DocumentRules(rules.orderedStream()
                .toList(), ownerTypes, settings.documentMaxBytes(), settings.allowZip());
    }

    /**
     * 공유 이미지({@code og}) 사본 만들기의 대기열.
     */
    @Bean
    OgImageJobs ogImageJobs(JdbcClient jdbcClient, PlatformTransactionManager transactionManager,
            FileRepository repository, FileStore store, ImageProcessor processor, FilePurgeJobs purgeJobs,
            FileOwnerTypes ownerTypes, Clock clock, KaslProperties properties) {
        return new OgImageJobs(jdbcClient, transactionManager, repository, store, processor, purgeJobs, ownerTypes,
                clock, properties.imaging()
                        .async());
    }

    @Bean
    StoredFileOperations files(FileRepository repository, FilePurgeJobs purgeJobs, OgImageJobs ogJobs,
            MediaUrls mediaUrls,
            FileOwnerTypes ownerTypes, AuditLog auditLog, ReplayLog replayLog, Clock clock, FileSettings settings,
            ObjectProvider<MembersOnlyTables> membersOnly, DocumentRules documentRules) {
        // 회원만 보는 글(콘텐츠 종류, 신고 대상)과 같은 이름의 소유자 종류는 파일을 공개하지 않는다. 쓸 때 꺼낸다(종류 빈이 기능의 서비스를 늦게
        // 꺼내므로)
        return new StoredFileOperations(repository, purgeJobs, ogJobs, mediaUrls, ownerTypes, auditLog, replayLog,
                clock,
                settings.temporaryRetention(), ownerType -> {
                    MembersOnlyTables tables = membersOnly.getIfAvailable();
                    return tables != null && tables.membersOnlyType(ownerType);
                }, documentRules);
    }

    /**
     * 직전 실행의 슬롯 설정과 비교하는 기록.
     */
    @Bean
    ImageSlotState imageSlotState(JdbcClient jdbcClient, PlatformTransactionManager transactionManager,
            ImageSlots slots, Clock clock) {
        return new ImageSlotState(jdbcClient, transactionManager, slots, clock);
    }

    @Bean
    ImageVariantRegenerator imageVariantRegenerator(FileRepository repository, FileStore store,
            ImageProcessor processor, FilePurgeJobs purgeJobs, PlatformTransactionManager transactionManager) {
        return new ImageVariantRegenerator(repository, store, processor, purgeJobs, transactionManager);
    }

    /**
     * 서버 명령 {@code regenerate-images}.
     */
    @Bean
    RegenerateImagesOpsCommand regenerateImagesOpsCommand(ImageSlots slots, ImageProcessor processor,
            ImageVariantRegenerator regenerator, ImageSlotState state) {
        return new RegenerateImagesOpsCommand(slots, processor, regenerator, state);
    }

    /**
     * 업로드 차단의 운영 알림. 차단을 DB에 쌓아 두었다가 예약 작업이 5분마다 한 통으로 보낸다.
     */
    @Bean
    UploadBlockAlerts uploadBlockAlerts(JdbcClient jdbcClient, OpsAlerts opsAlerts, AuditLog auditLog,
            PlatformTransactionManager transactionManager, Clock clock) {
        return new UploadBlockAlerts(jdbcClient, opsAlerts, auditLog, transactionManager, clock);
    }

    /**
     * 파일 올리기. 멀티파트 파트를 읽지 못했을 때 서버 백신이 막은 것인지 가르려고 Tomcat이 파트 파일을 두는 폴더(서블릿 임시 폴더나
     * {@code spring.servlet.multipart.location})를 알려 준다.
     */
    @Bean
    FileUploads fileUploads(FileStore store, MalwareScanner scanner, ImageIngest imageIngest,
            FileRepository repository, AuditLog auditLog, UploadBlockAlerts blockAlerts,
            PlatformTransactionManager transactionManager, Clock clock, FileSettings settings,
            DocumentRules documentRules, ObjectProvider<ServletContext> servletContext, Environment environment) {
        return new FileUploads(store, scanner, imageIngest, repository, auditLog, blockAlerts, transactionManager,
                clock,
                documentRules, settings.imageMaxBytes(),
                () -> ReceivedPart.partDirectory(servletContext.getIfAvailable(),
                        environment.getProperty("spring.servlet.multipart.location")));
    }

    @Bean
    FileQuarantine fileQuarantine(FileRepository repository, FilePurgeJobs purgeJobs, HostJobStatusReader statusReader,
            AuditLog auditLog, ReplayLog replayLog, OpsAlerts opsAlerts, Clock clock) {
        return new FileQuarantine(repository, purgeJobs, statusReader, auditLog, replayLog, opsAlerts, clock);
    }

    /**
     * 파일의 암호화 보관: 관리자가 받은 서류와 보류 시점 사본의 파일. 암호문은 업로드 폴더의 {@code .vault/}에 두고(백업에 들어간다), 데이터 키는 서버 키에서 파생한 키로 감싼다.
     */
    @Bean
    @ConditionalOnBean(ServerKeys.class)
    FileVault fileVault(FileRepository repository, FileStore store, FileSettings settings, ServerKeys keys,
            JdbcClient jdbcClient, AuditLog auditLog, Clock clock) {
        return new FileVault(repository, store, settings.root()
                .toAbsolutePath()
                .resolve(LocalFileStore.VAULT_DIRECTORY), FileVault.sealer(keys), jdbcClient,
                auditLog, clock);
    }

    /** 마스터 키를 변경하면 받은 서류의 감싼 데이터 키를 다시 감싼다. 암호문 파일은 건드리지 않는다. */
    @Bean
    @ConditionalOnBean(ServerKeys.class)
    RekeyTargetProvider fileVaultRekeyTargets(ServerKeys keys, JdbcClient jdbcClient,
            PlatformTransactionManager transactionManager) {
        RekeyTarget target = SealedColumn.of(FileVault.sealer(keys), "kasl.rekey.target.file-vault")
                .column("kasl.file_vault", "wrapped_key")
                .contextColumns("vault_name")
                .context(row -> String.valueOf(row.get("vault_name")))
                .build(jdbcClient, transactionManager);
        return () -> List.of(target);
    }

    @Bean
    FileConsistency fileConsistency(FileStore store, FileRepository repository, AuditLog auditLog,
            OpsAlerts opsAlerts, PlatformTransactionManager transactionManager, Clock clock) {
        return new FileConsistency(store, repository, auditLog, opsAlerts, transactionManager, clock);
    }

    @Bean
    FileAccess fileAccess(StoredFileOperations files, FileOwnerTypes ownerTypes) {
        return new FileAccess(files, ownerTypes);
    }

    /**
     * 다른 글에서 복사한 이미지의 서버 사본. 신고 모듈이 있으면 그 확인({@link FileCopyGuard})을 함께 지난다.
     */
    @Bean
    ImageCopies imageCopies(FileRepository repository, FileStore store, MalwareScanner scanner, FileAccess access,
            AuditLog auditLog, RateLimiter rateLimiter, PlatformTransactionManager transactionManager, Clock clock,
            ObjectProvider<FileCopyGuard> guards) {
        return new ImageCopies(repository, store, scanner, access, auditLog, rateLimiter, transactionManager, clock,
                () -> guards.orderedStream()
                        .toList());
    }

    // ---- 다시 적용 ----

    @Bean
    FileReplayHandlers fileReplayHandlers(StoredFileOperations files, FileQuarantine quarantine,
            FilePurgeJobs purgeJobs,
            FileStore store, CachePurger purger) {
        return new FileReplayHandlers(files, quarantine, purgeJobs, store, purger);
    }

    @Bean
    ReplayHandler fileDeleteReplayHandler(FileReplayHandlers handlers) {
        return handlers.fileDelete();
    }

    @Bean
    ReplayHandler fileQuarantineReplayHandler(FileReplayHandlers handlers) {
        return handlers.fileQuarantine();
    }

    /**
     * 마무리: 파일의 공개 상태를 다시 계산한다. 글의 공개 범위를 다시 맞추는 마무리 작업(공개 상태 영역)은 이보다 앞 순서로 등록한다.
     */
    @Bean
    @Order(REPLAY_FINISH_VISIBILITY_ORDER)
    ReplayFinisher fileVisibilityReplayFinisher(FileReplayHandlers handlers) {
        return handlers.visibilityRecalculation();
    }

    /**
     * 마무리: 캐시 전체를 지운다. 맨 끝에 돈다.
     */
    @Bean
    @Order(REPLAY_FINISH_CACHE_PURGE_ORDER)
    ReplayFinisher cachePurgeReplayFinisher(FileReplayHandlers handlers) {
        return handlers.cachePurge();
    }

    /** 파일 공개 상태 재계산의 순서. 글의 공개 범위를 맞추는 마무리 작업은 이보다 작은 값을 쓴다. */
    public static final int REPLAY_FINISH_VISIBILITY_ORDER = 1000;

    /** 전체 캐시 퍼지의 순서. 다른 마무리 작업이 모두 끝난 뒤다. */
    public static final int REPLAY_FINISH_CACHE_PURGE_ORDER = 2000;

    /**
     * 웹 서버가 뜨는 앱 모드의 구성: media 제공 필터와 관리자 API.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class WebConfiguration {

        /**
         * media 제공 필터를 필터 체인의 보안 헤더 필터 앞에 끼운다. media 요청은 여기서 끝나므로 본 사이트용 보안 헤더(CSP)와 세션·CSRF 처리가 붙지 않는다. 필터를 빈으로 두지
         * 않는다(빈으로 두면 서블릿 컨테이너에도 한 번 더 등록된다).
         */
        @Bean
        KaslHttpSecurityCustomizer mediaHttpSecurityCustomizer(MediaUrls mediaUrls, FileRepository repository,
                FileStore store, FileSettings settings, KaslProperties properties) {
            MediaServingFilter filter = new MediaServingFilter(mediaUrls, repository, store, settings.siteOrigin(),
                    properties.environment() == KaslEnvironment.PRODUCTION, properties.media()
                            .browserMaxAge());
            return http -> http.addFilterBefore(filter, HeaderWriterFilter.class);
        }

        @Bean
        AdminFileController adminFileController(FileUploads uploads, StoredFileOperations files, FileAccess access,
                MediaUrls mediaUrls, DocumentRules documentRules) {
            return new AdminFileController(uploads, files, access, mediaUrls, documentRules);
        }

        @Bean
        AdminImageCopyController adminImageCopyController(ImageCopies copies, StoredFileOperations files,
                MediaUrls mediaUrls) {
            return new AdminImageCopyController(copies, files, mediaUrls);
        }

        /**
         * 멀티파트 한도를 넘은 요청의 오류 응답을 올리기 거부의 {@code code}로 맞춘다.
         */
        @Bean
        UploadSizeExceptionHandler uploadSizeExceptionHandler(ProblemResponseWriter problems) {
            return new UploadSizeExceptionHandler(problems);
        }

        @Bean
        AdminImageController adminImageController(FileUploads uploads, StoredFileOperations files, MediaUrls mediaUrls,
                ImageSlots slots, ImageIngest ingest, ImageLimits limits, ImageSlotState slotState,
                FileSettings settings) {
            return new AdminImageController(uploads, files, mediaUrls, slots, ingest, limits, slotState,
                    settings.imageMaxBytes());
        }

        /**
         * 웹 앱이 시작할 때: 이미지 처리기의 시작 처리({@link ImageProcessor#start()}, imgproxy는 원본 전용 포트를 미리 열어 포트 충돌을 일찍 드러낸다)를 부르고,
         * 이미지 슬롯 설정이 직전 실행과 달라졌는지 비교해 로그로 알린다.
         */
        @Bean
        SmartInitializingSingleton imagingStartup(ImageProcessor processor, ImageSlotState slotState) {
            return () -> {
                processor.start();
                slotState.sync();
            };
        }
    }
}
