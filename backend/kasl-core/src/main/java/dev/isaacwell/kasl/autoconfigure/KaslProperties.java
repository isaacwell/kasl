package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.popupzone.PopupZonePlacement;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.db.DbRoles;
import dev.isaacwell.kasl.legal.RetentionChoices;
import dev.isaacwell.kasl.security.ClientIpResolver;
import dev.isaacwell.kasl.web.AiCrawlerPolicy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Period;
import java.util.List;
import java.util.Map;
import org.hibernate.validator.constraints.time.DurationMax;
import org.hibernate.validator.constraints.time.DurationMin;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;
import org.springframework.validation.annotation.Validated;

/**
 * KASL 설정 속성({@code kasl.*}). 시작할 때 검증하고, 맞지 않으면 앱이 시작하지 않는다.
 *
 * <p>
 * 앱의 DB 접속은 표준 {@code spring.datasource.*}를 {@code app} 계정으로 쓴다. 비밀 값은 Podman secret을 Spring Boot의 {@code configtree:}로
 * 읽어 속성으로 들어온다({@code docs/environment/roles/app-runtime.md}). 환경 변수나 설정 파일에 적지 않는다.
 *
 * @param mode
 *            실행 모드. {@code app}(웹 서버와 예약 작업), {@code migrate}(스키마 변경), {@code migrate-repair}(실패한 스키마 변경의 뒷정리),
 *            {@code conditions}(조건 평가 보고). {@code app}이 아닌 모드는 웹 서버 없이 그 일만 하고 끝난다. 명령줄
 *            인자({@code --kasl.mode=migrate})나 환경 변수로만 정한다
 * @param ops
 *            실행할 서버 명령의 이름. 명령줄 인자({@code --kasl.ops=replay})로만 준다. 있으면 웹 서버와 예약 작업 없이 그 명령만 실행하고 끝난다
 * @param environment
 *            실행 환경. {@code production}(운영과 스테이징)이나 {@code development}(개발 PC와 테스트). 기본값은 운영이다. 개발 PC와 테스트는
 *            {@code development}를 명시한다
 * @param instanceId
 *            앱 인스턴스의 이름(blue-green의 컨테이너 이름 등). 없으면 호스트 이름을 쓴다. 인스턴스마다 따로 쓰는 파일의 이름에 들어간다
 * @param site
 *            사이트 정보
 * @param migrate
 *            스키마 변경 설정
 * @param i18n
 *            언어 설정
 * @param audit
 *            감사 로그 설정
 * @param replay
 *            다시 적용 기록 설정
 * @param settings
 *            설정 저장소 설정
 * @param scheduling
 *            예약 작업 설정
 * @param admin
 *            관리자 화면 설정
 * @param security
 *            보안 헤더, 쿠키, 횟수 제한 설정
 * @param proxy
 *            앞단(Caddy) 설정
 * @param status
 *            서버 작업 결과 파일 설정
 * @param frontend
 *            프론트 빌드 산출물 설정
 * @param media
 *            media 도메인 설정
 * @param html
 *            본문 HTML 설정
 * @param theme
 *            공개 화면의 테마 설정
 * @param analytics
 *            방문 분석 설정
 * @param secrets
 *            비밀 값 설정
 * @param auth
 *            관리자 인증 설정
 * @param mail
 *            메일 발송 설정
 * @param files
 *            파일 저장과 업로드 검사 설정
 * @param cachePurge
 *            캐시 퍼지 설정
 * @param opsAlert
 *            운영 알림 메일 설정
 * @param imaging
 *            이미지 처리(imaging 컨테이너) 설정
 * @param imageSlots
 *            이미지 슬롯의 사이트별 변경({@code kasl.image-slots.<이름>}). 적지 않은 슬롯은 기본값이다
 * @param trash
 *            휴지통 설정
 * @param popupZone
 *            팝업존 설정
 * @param seo
 *            검색엔진 설정
 * @param forms
 *            공개 폼 설정
 * @param access
 *            IP 접근 제어 설정
 * @param accountReview
 *            정기 권한 점검의 날짜와 최대 간격
 * @param review
 *            정기 점검의 알림과 이상 징후 기준
 * @param maintenance
 *            점검 모드 설정
 * @param db
 *            DB 역할 이름 설정
 * @param retention
 *            자동 삭제 보류 설정
 * @param inbound
 *            외부 서버가 호출하는 주소의 설정
 */
@ConfigurationProperties("kasl")
@Validated
public record KaslProperties(@DefaultValue("app") @NotNull KaslMode mode, @Nullable String ops,
        @DefaultValue("production") @NotNull KaslEnvironment environment,
        @Pattern(regexp = "[A-Za-z0-9_.-]{1,64}") @Nullable String instanceId, @DefaultValue @Valid Site site,
        @DefaultValue @Valid Migrate migrate, @DefaultValue @Valid I18n i18n, @DefaultValue @Valid Audit audit,
        @DefaultValue @Valid Replay replay, @DefaultValue @Valid Settings settings,
        @DefaultValue @Valid Scheduling scheduling, @DefaultValue @Valid Admin admin,
        @DefaultValue @Valid Security security, @DefaultValue @Valid Proxy proxy, @DefaultValue @Valid Status status,
        @DefaultValue @Valid Frontend frontend, @DefaultValue @Valid Media media, @DefaultValue @Valid Html html,
        @DefaultValue @Valid Theme theme,
        @DefaultValue @Valid Analytics analytics, @DefaultValue @Valid Secrets secrets,
        @DefaultValue @Valid Auth auth, @DefaultValue @Valid Mail mail, @DefaultValue @Valid Files files,
        @DefaultValue @Valid CachePurge cachePurge, @DefaultValue @Valid OpsAlert opsAlert,
        @DefaultValue @Valid Imaging imaging, @DefaultValue Map<String, @Valid ImageSlotSettings> imageSlots,
        @DefaultValue @Valid Trash trash, @DefaultValue @Valid PopupZone popupZone, @DefaultValue @Valid Seo seo,
        @DefaultValue @Valid Forms forms,
        @DefaultValue @Valid Access access, @DefaultValue @Valid AccountReview accountReview,
        @DefaultValue @Valid Review review, @DefaultValue @Valid Maintenance maintenance, @DefaultValue @Valid Db db,
        @DefaultValue @Valid Retention retention, @DefaultValue @Valid Inbound inbound) {

    /**
     * 외부 서버가 호출하는 주소({@code @InboundCall})의 설정.
     *
     * @param callers
     *            호출자마다의 비밀 값({@code kasl.inbound.callers.<이름>}). 이름은 {@code @InboundCall}에 지정한 호출자의 이름과 같다
     * @param eventRetention
     *            이미 처리한 이벤트의 번호를 보관하는 기간(7~90일). 업체가 다시 보내는 기간보다 길어야 한다. 지난 뒤에 다시 온 이벤트는 서명 시각으로만 구분한다
     */
    public record Inbound(@DefaultValue Map<String, InboundCaller> callers,
            @DefaultValue("30d") @NotNull @DurationMin(days = 7) @DurationMax(days = 90) Duration eventRetention) {
    }

    /**
     * 외부 서버 하나와 나누어 가진 비밀 값. 값의 검사는 Bean Validation이 아니라 {@code InboundEndpoints}가 한다: Bean Validation의 실패 메시지는 입력값을
     * 담으므로 비밀 값이 로그에 남을 수 있다.
     *
     * @param secret
     *            비밀 값. 비밀 값 보관소에서 온다. 공백 없는 영문·숫자·기호 32자 이상이고, 업체가 발급한 값으로 선언했으면 16자 이상이다. 운영 환경에서는 꼭 있어야 하고, 개발 환경에서
     *            없으면 그 주소는 503으로 답한다
     * @param previousSecret
     *            교체하는 동안 함께 받는 이전 비밀 값
     */
    public record InboundCaller(@Nullable String secret, @Nullable String previousSecret) {

        /**
         * 비밀 값이 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "InboundCaller[secret=" + (secret == null ? "없음" : "****") + ", previousSecret="
                    + (previousSecret == null ? "없음" : "****") + "]";
        }
    }

    /**
     * 자동 삭제 보류 설정.
     *
     * @param accessLogRequestFile
     *            방문자 접속 로그 보전 요청 파일(운영: {@code /data/log-preserve/access-log.json}, 배포 유닛이 {@code PROXY=recommended}일
     *            때만 넣는다). 정하면 보류 화면에 "접속 로그 보전"이 생기고 앱이 살아 있는 보전을 이 파일에 쓴다. 서버 작업({@code kasl-log-preserve sync})이 읽는다.
     *            비우면(개발, 바깥 프록시) 접속 로그 보전을 쓰지 않는다
     * @param tableCheck
     *            개발 환경에서만 끌 수 있다. 웹 앱이 시작할 때 실제 DB의 테이블과 테이블의 보관 성격 선언({@code RetentionTables})을 맞춰 볼지. 기본은 참이다
     *            ({@code kasl-test}가 여러 테스트 앱이 한 DB를 함께 쓰는 테스트에서 끈다. 사이트는 시작 계약 테스트가 같은 검사를 따로 돈다)
     */
    public record Retention(@Nullable Path accessLogRequestFile, @DefaultValue("true") boolean tableCheck) {
    }

    /**
     * DB 설정.
     *
     * @param rolePrefix
     *            DB 역할 이름의 접두어. 비우면(기본) {@code migrator}·{@code app}·{@code backup}·{@code ops}이고, {@code demo_}면
     *            {@code demo_migrator}·{@code demo_app}·…다. 한 PostgreSQL 인스턴스에 KASL 사이트를 여럿 둘 때 사이트마다 다르게 정한다. 서버 도구의
     *            {@code DB_ROLE_PREFIX}(site.conf)와 같은 값이어야 하고, 배포 유닛이 그 값을 넣는다. 앱의 DB
     *            계정({@code spring.datasource.username})은 따로 정한다
     */
    public record Db(@Pattern(regexp = "([a-z][a-z0-9_]{0,38}_)?") @Nullable String rolePrefix) {

        /** 역할 이름. */
        public DbRoles roles() {
            return rolePrefix == null ? DbRoles.defaults() : new DbRoles(rolePrefix);
        }
    }

    /**
     * 점검 모드 설정 ({@code docs/environment/roles/maintenance.md}).
     *
     * @param marker
     *            점검 표시 파일({@code maint on}이 만드는 파일, 운영: {@code /data/maint/on}). 앱은 이 파일로 점검 중인지와 점검 회차를 안다: 확인 링크의 쿠키는
     *            그 회차에서만 통한다. 운영 환경의 웹 앱은 이 설정이 없으면 시작하지 않는다
     * @param noticeLeadTime
     *            시스템 점검 예정 안내를 시작 전 언제부터 보일지. 기본 72시간(3일), 0~30일. 법이 정한 값이 아니라 KASL이 고른 기본값이다
     */
    public record Maintenance(@Nullable Path marker,
            @DefaultValue("72h") @NotNull @DurationMin(millis = 0) @DurationMax(days = 30) Duration noticeLeadTime) {
    }

    /**
     * 이미지 처리 설정({@code docs/environment/roles/imaging.md}).
     *
     * <p>
     * imaging(imgproxy)은 요청 본문으로 원본을 받지 못한다. 앱이 원본을 <b>그것만 내주는 전용 포트</b>의 일회용 주소로 내주고 imaging이 한 번 가져간다. imaging의 허용
     * 출처({@code IMGPROXY_ALLOWED_SOURCES})는 {@code <source-base-url>/src/}로만 둔다. 서버 명령 regenerate-images는 다른 프로세스라 자기
     * 주소를 따로 받고, 그 주소도 허용 출처에 있어야 한다.
     *
     * @param baseUrl
     *            imaging의 주소(예: {@code http://imaging:8080}). 운영 환경에서는 꼭 있어야 한다. 개발 환경에서 비우면 이미지 올리기를 받지 않는다
     * @param sourcePort
     *            원본을 내주는 전용 포트. 본 앱의 포트와 달라야 한다. 0이면 빈 포트를 고른다(테스트)
     * @param sourceBaseUrl
     *            imaging이 원본을 가지러 올 때 쓰는 앱의 주소({@code imaging} 네트워크에서 본 앱 컨테이너, 예: {@code http://app:8081}). 운영 환경에서는 꼭
     *            있어야 한다. 비우면 {@code http://host.containers.internal:<source-port>}다(개발 PC의 Podman 컨테이너가 호스트에 닿는 이름)
     * @param sourceBindAddress
     *            전용 포트를 바인딩할 주소. 비우면 모든 주소다
     * @param timeout
     *            imaging 호출 한 번의 시간 제한(접속부터 결과를 다 받을 때까지). imgproxy의 처리 시간 제한은 실제로 끊지 않으므로 앱이 건다
     * @param queueTimeout
     *            앞의 처리가 끝나기를 기다리는 시간. imaging 호출은 한 번에 한 건만 한다
     * @param async
     *            테스트용이다. 사이트는 바꾸지 않는다. 공유용 대표 이미지({@code og}) 사본을 요청 처리 스레드 밖에서 만들지. 테스트가 끈다(결과가 실행 순서에 흔들리지 않게)
     * @param limits
     *            형식별 원본 화소 한도
     */
    public record Imaging(@Nullable URI baseUrl, @DefaultValue("8081") @Min(0) @Max(65535) int sourcePort,
            @Nullable URI sourceBaseUrl, @Nullable String sourceBindAddress,
            @DefaultValue("30s") @NotNull @DurationMin(seconds = 1) @DurationMax(minutes = 5) Duration timeout,
            @DefaultValue("30s") @NotNull @DurationMin(millis = 1) @DurationMax(minutes = 5) Duration queueTimeout,
            @DefaultValue("true") boolean async, @DefaultValue @Valid ImageLimits limits) {
    }

    /**
     * 형식별 원본 화소 한도({@code docs/environment/roles/imaging.md}). 기본값은 {@code standard}(imaging 256MB) 기준이다. imaging의 메모리
     * 상한을 올린 서버({@code large}, 512MB)만 점진적 JPEG 한도를 3,200만까지 올린다. imgproxy의 {@code IMGPROXY_MAX_SRC_RESOLUTION}은 이 가운데
     * 가장 큰 값 이상으로 둔다.
     *
     * @param jpegPixels
     *            일반 JPEG 원본의 화소 수(가로 × 세로) 한도. 넘으면 받지 않는다
     * @param progressiveJpegPixels
     *            점진적(progressive) JPEG 원본의 화소 수(가로 × 세로) 한도. 넘으면 받지 않는다
     * @param pngPixels
     *            PNG 원본의 화소 수(가로 × 세로) 한도. 넘으면 받지 않는다
     */
    public record ImageLimits(@DefaultValue("50000000") @Min(1) long jpegPixels,
            @DefaultValue("16000000") @Min(1) long progressiveJpegPixels,
            @DefaultValue("16000000") @Min(1) long pngPixels) {
    }

    /**
     * 이미지 슬롯 하나의 변경. 기본 슬롯은 적은 값만 바뀌고, 새 슬롯은 표시 폭과 세로 규칙 하나를 꼭 적는다. 세로 규칙은 {@code aspect}, {@code fit},
     * {@code max-height} 가운데 하나다.
     *
     * @param enabled
     *            {@code false}면 그 슬롯을 끈다. {@code content}와 {@code logo}는 끌 수 없다
     * @param displayWidth
     *            최대 표시 폭(px)
     * @param aspect
     *            비율({@code 3:4})이나 비율 범위({@code 16:9~3:1})
     * @param fit
     *            이 상자 안에 맞춘다({@code 2048x2048})
     * @param maxHeight
     *            세로 상한(px). 넘으면 거부한다
     * @param format
     *            저장 형식({@code jpeg} 기본, {@code png})
     * @param variants
     *            사본 폭. 코어가 정한 단계(480, 960, 1440, 1920, 2560) 가운데 고른다. 비우면 보관 최대 폭 이하인 단계 모두다
     */
    public record ImageSlotSettings(@Nullable Boolean enabled, @Min(1) @Nullable Integer displayWidth,
            @Pattern(regexp = "[0-9]{1,3}:[0-9]{1,3}(~[0-9]{1,3}:[0-9]{1,3})?") @Nullable String aspect,
            @Pattern(regexp = "[0-9]{1,4}x[0-9]{1,4}") @Nullable String fit, @Min(1) @Nullable Integer maxHeight,
            @Pattern(regexp = "jpe?g|png") @Nullable String format, @Nullable List<Integer> variants) {
    }

    /**
     * 언어 설정.
     *
     * @param defaultLocale
     *            기본 언어(BCP 47). 언어별 값이 없을 때 이 언어의 값을 쓴다. 주소에 접두어가 없다
     * @param locales
     *            켠 언어 목록(BCP 47, 예: {@code ko}, {@code en}, {@code zh-Hans}). 기본 언어가 들어 있어야 한다. 다국어를 쓰지 않는 사이트는 기본 언어
     *            하나만 둔다
     * @param messageBasenames
     *            사이트 전체의 문구 사전(클래스패스의 기본 이름). 파일이 있으면 가장 먼저 찾는다. 기능의 문구 사전({@code messages/site/<기능>.properties})은 이 값과
     *            관계없이 저절로 찾아 그 뒤에 둔다
     */
    public record I18n(@DefaultValue("ko") @NotBlank String defaultLocale,
            @DefaultValue("ko") @NotEmpty List<@NotBlank String> locales,
            @DefaultValue("messages/site") List<@NotBlank String> messageBasenames) {
    }

    /**
     * 관리자 화면 설정.
     *
     * @param path
     *            관리자 화면의 주소(예: {@code /mgr-5a7e4235c7fb68124311c385}). 사이트마다 다르게 정한다. 이 주소 아래의 응답에는 관리자용 CSP와
     *            {@code X-Robots-Tag: noindex}가 붙는다. 초대·재설정 링크도 이 주소로 만든다
     * @param bootstrapUsername
     *            첫 관리자의 아이디. 관리자가 하나도 없는 상태로 기동하면 이 이름의 최고관리자를 설정 대기 상태로 만든다. 기본값이 없고 {@code admin} 같은 흔한 이름이면 시작하지 않는다
     * @param dormantDays
     *            관리자 계정이 마지막 로그인 뒤 이 일수가 지나면 장기 미사용으로 안내한다. 권장 값(90일)보다 길면 시작 로그와 점검 알림으로 경고한다
     * @param dormantAutoSuspend
     *            장기 미사용 관리자 계정을 야간 작업이 자동으로 중지하는지. 기본은 끔(안내만)
     */
    public record Admin(@Pattern(regexp = "/[A-Za-z0-9][A-Za-z0-9_-]{2,63}") @Nullable String path,
            @Pattern(regexp = "[a-z0-9][a-z0-9._-]{2,31}") @Nullable String bootstrapUsername,
            @DefaultValue("90") @Min(1) int dormantDays, @DefaultValue("false") boolean dormantAutoSuspend) {
    }

    /**
     * 관리자 인증 설정. 잠금과 세션의 값은 KASL 보안 기준({@code SecurityBaseline})보다 느슨하게 바꾸면 시작하지 않는다.
     *
     * @param rpId
     *            관리자와 회원의 패스키가 함께 쓰는 RP ID. 비워 두면 {@code kasl.site.base-url}의 호스트다. 임시 주소에서 등록한 키를 운영 주소에서도 쓰려면 상위
     *            도메인(예: {@code example.org})을 적는다. 사이트 주소의 호스트와 같거나 그 상위 도메인이어야 한다
     * @param additionalOrigin
     *            관리자와 회원의 패스키가 함께 쓰는, 개설 전에만 쓰는 임시 주소 하나(예: {@code https://new.example.org}). 패스키 서명의 origin으로 사이트 주소와
     *            함께 허용한다. 개설 점검 때 지운다
     * @param sessionIdleTimeout
     *            관리자 세션의 비활동 만료 시간. 활동 신호와 상태를 바꾸는 요청이 이 시간 동안 없으면 세션을 끝낸다. 15분보다 길 수 없다(KASL 보안 기준)
     * @param sessionMaxLifetime
     *            관리자가 로그인한 뒤 세션을 유지하는 최대 시간. 8시간보다 길 수 없다(KASL 보안 기준)
     * @param loginFailureLimit
     *            관리자 계정을 잠그는 연속 로그인 실패 횟수. 5보다 클 수 없다(KASL 보안 기준)
     * @param loginLockDuration
     *            관리자 계정을 잠근 뒤 다시 시도할 수 있을 때까지의 시간. 30분보다 짧을 수 없다(KASL 보안 기준)
     */
    public record Auth(@Pattern(regexp = "[a-z0-9]([a-z0-9.-]{0,251}[a-z0-9])?") @Nullable String rpId,
            @Nullable URI additionalOrigin,
            @DefaultValue("15m") @NotNull @DurationMin(minutes = 1) Duration sessionIdleTimeout,
            @DefaultValue("8h") @NotNull @DurationMin(minutes = 1) Duration sessionMaxLifetime,
            @DefaultValue("5") @Min(1) int loginFailureLimit,
            @DefaultValue("30m") @NotNull @DurationMin(minutes = 1) Duration loginLockDuration) {
    }

    /**
     * 메일 발송 설정({@code docs/environment/roles/mail.md}). SMTP 접속 정보는 표준 {@code spring.mail.*}로 준다(AWS SES는 SES의 SMTP 주소와
     * SMTP 자격 증명). {@code spring.mail.host}가 없으면 시작하지 않는다.
     *
     * @param from
     *            발신 주소. 비워 두면 {@code no-reply@<사이트 도메인>}이다(사이트 주소의 호스트에서 앞의 {@code www.}를 뗀 값)
     * @param outageThreshold
     *            메일 장애 상태로 보는 연속 실패 횟수
     * @param outageProbeInterval
     *            장애 상태에서 마지막 실패 뒤 이 시간이 지나면 다시 보내 보게 허용한다(보낼 메일이 없으면 성공으로 풀릴 기회도 없기 때문이다)
     * @param async
     *            테스트용이다. 사이트는 바꾸지 않는다. 링크가 든 메일을 요청 처리 스레드 밖에서 보낼지. 테스트가 끈다(결과가 실행 순서에 흔들리지 않게)
     */
    public record Mail(@Pattern(regexp = "[^@\\s<>]+@[^@\\s<>]+") @Nullable String from,
            @DefaultValue("3") @Min(1) int outageThreshold,
            @DefaultValue("10m") @NotNull @DurationMin(seconds = 1) Duration outageProbeInterval,
            @DefaultValue("true") boolean async) {
    }

    /**
     * 보안 설정.
     *
     * @param secureCookies
     *            세션 쿠키와 CSRF 쿠키에 {@code __Host-} 접두어와 {@code Secure}를 붙일지. 비워 두면 운영에서는 붙이고 개발에서는 붙이지
     *            않는다(http://localhost에서는 {@code __Host-} 쿠키가 브라우저에 따라 저장되지 않는다). 운영 환경에서 끄면 시작하지 않는다
     * @param csp
     *            본 사이트 CSP에 더할 출처
     * @param rateLimit
     *            횟수 제한
     * @param passwordHashConcurrency
     *            비밀번호 해시(Argon2id)를 동시에 계산하는 수의 상한. 해시 하나가 메모리 19MiB를 쓰므로 힙을 지킨다. 회원 비밀번호와 비회원 댓글 비밀번호가 함께 쓴다
     * @param masterKey
     *            서버의 마스터 키. 암호화·서명·키 있는 해시의 키가 모두 여기서 나온다. 비밀 값 보관소에서 온다({@code kasl.security.master-key}). 운영 환경에서는 꼭
     *            있어야 하고 32자 이상이어야 한다. 개발 환경은 고정된 기본값을 쓴다
     * @param previousMasterKeys
     *            예전 마스터 키({@code kasl.security.previous-master-keys.<라벨>}). 라벨은 구분용 이름일 뿐이고 뜻이 없다(예: 변경한 날짜). 예전 키로 잠근
     *            값을 풀어 지금 키로 다시 잠그는 데 쓴다. 앱이 지워도 된다고 알린 뒤에 지운다
     * @param lostMasterKeyIds
     *            잃어버려 다시 넣을 수 없는 마스터 키의 지문(16진수 8자). 그 키로 잠근 값이 남아 있어도 앱이 시작한다. 값은 지우지 않고, 시작할 때마다 로그와 감사 기록에 남긴다
     * @param cors
     *            다른 출처의 브라우저 스크립트에 읽게 할 공개 조회 API
     */
    public record Security(@Nullable Boolean secureCookies, @DefaultValue @Valid Csp csp,
            @DefaultValue @Valid RateLimit rateLimit, @DefaultValue("4") @Min(1) @Max(64) int passwordHashConcurrency,
            @Nullable String masterKey, @DefaultValue Map<String, String> previousMasterKeys,
            @DefaultValue List<@Pattern(regexp = "[0-9a-f]{8}") String> lostMasterKeyIds,
            @DefaultValue Cors cors) {

        /**
         * 마스터 키가 로그에 찍히지 않게 가린다. 라벨은 비밀이 아니다.
         */
        @Override
        public String toString() {
            return "Security[secureCookies=" + secureCookies + ", csp=" + csp + ", rateLimit=" + rateLimit
                    + ", passwordHashConcurrency=" + passwordHashConcurrency + ", masterKey="
                    + (masterKey == null ? "없음" : "****") + ", previousMasterKeys=" + previousMasterKeys.keySet()
                    + ", lostMasterKeyIds=" + lostMasterKeyIds + ", cors=" + cors + "]";
        }
    }

    /**
     * 다른 출처의 브라우저 스크립트가 읽을 수 있는 공개 조회 API. 쿠키를 담지 않은 GET에만 적용한다. 둘 다 비워 두면(기본) 어느 출처에도 허용하지 않는다.
     *
     * @param allowedOrigins
     *            허용 출처({@code https://partner.example.org}). 별표({@code *})와 경로가 있으면 시작하지 않는다
     * @param paths
     *            허용할 주소({@code /api/public/news}). 그 아래 주소({@code /api/public/news/3})를 포함한다
     */
    public record Cors(@DefaultValue List<String> allowedOrigins, @DefaultValue List<String> paths) {
    }

    /**
     * CSP에 더할 출처. 출처({@code https://map.example.com})만 더할 수 있고 {@code 'unsafe-inline'}, {@code 'unsafe-eval'},
     * 와일드카드({@code *}, {@code https:})가 있으면 시작하지 않는다.
     *
     * @param mode
     *            {@code strict}(기본)는 운영 정책, {@code development}는 Vite 개발 서버용 느슨한 정책. 느슨한 정책은 개발 환경에서만 쓸 수 있다
     * @param scriptSrc
     *            {@code script-src}에 더할 출처
     * @param styleSrc
     *            {@code style-src}에 더할 출처
     * @param imgSrc
     *            {@code img-src}에 더할 출처
     * @param fontSrc
     *            {@code font-src}에 더할 출처
     * @param connectSrc
     *            {@code connect-src}에 더할 출처
     * @param frameSrc
     *            {@code frame-src}에 더할 출처. 동영상 삽입 출처({@code kasl.html.embed-origins})는 자동으로 들어간다
     */
    public record Csp(@DefaultValue("strict") @NotNull CspMode mode, @DefaultValue List<String> scriptSrc,
            @DefaultValue List<String> styleSrc, @DefaultValue List<String> imgSrc, @DefaultValue List<String> fontSrc,
            @DefaultValue List<String> connectSrc, @DefaultValue List<String> frameSrc) {
    }

    /**
     * CSP의 종류.
     */
    public enum CspMode {

        /** 운영 정책. E2E도 이 정책으로 돈다. */
        STRICT,

        /** Vite 개발 서버용(인라인 스크립트와 웹소켓 허용). 개발 환경에서만 쓸 수 있다. */
        DEVELOPMENT
    }

    /**
     * 횟수 제한 설정.
     *
     * @param enabled
     *            개발 환경에서만 끌 수 있다. 공개 API와 예외 목록의 횟수 제한을 켤지
     * @param publicApiLimit
     *            공개 API({@code /api/public/**} GET)에서 IP 하나가 창 안에 부를 수 있는 횟수. 정상 방문과 검색 봇을 막지 않게 넉넉히 둔다
     * @param publicApiWindow
     *            공개 API 한도의 창
     * @param searchLimit
     *            검색 요청(검색어 {@code q}가 있는 공개 API)에서 IP 하나가 창 안에 부를 수 있는 횟수
     * @param searchWindow
     *            검색 한도의 창
     * @param callers
     *            따로 세는 서버 호출자({@code kasl.security.rate-limit.callers.<이름>}). 방문자 여러 명을 대신해 공개 API를 부르는 서버를 IP가 아니라
     *            이름으로 센다. 이름은 소문자와 숫자 30자 이하다. 비워 두면 모든 호출을 IP로 센다
     */
    public record RateLimit(@DefaultValue("true") boolean enabled, @DefaultValue("300") @Min(1) int publicApiLimit,
            @DefaultValue("1m") @NotNull @DurationMin(seconds = 1) @DurationMax(days = 1) Duration publicApiWindow,
            @DefaultValue("30") @Min(1) int searchLimit,
            @DefaultValue("1m") @NotNull @DurationMin(seconds = 1) @DurationMax(days = 1) Duration searchWindow,
            @DefaultValue Map<String, ApiCaller> callers) {
    }

    /**
     * 공개 API를 부르는 서버 호출자 하나. 호출자는 요청 헤더 {@code X-Kasl-Api-Key}에 비밀 값을 담는다. 달라지는 것은 횟수 제한뿐이고 접근 권한은 늘지 않는다.
     *
     * <p>
     * 값의 검사는 Bean Validation이 아니라 {@code ApiCallers}가 한다: Bean Validation의 실패 메시지는 입력값을 담으므로 비밀 값이 로그에 남을 수 있다.
     *
     * @param secret
     *            비밀 값. 비밀 값 보관소에서 온다. 32자 이상이고 공백 없는 영문·숫자·기호여야 한다. 운영 환경에서는 꼭 있어야 하고, 개발 환경에서 없으면 그 호출자는 IP로 센다
     * @param previousSecret
     *            교체하는 동안 함께 받는 이전 비밀 값
     * @param limit
     *            창 안에 부를 수 있는 횟수(필수, 1~6000). 검색 요청도 여기에 함께 센다
     * @param window
     *            한도의 창(1분~하루)
     * @param searchLimit
     *            검색 요청의 한도(1~6000). 비우면 방문자의 {@code search-limit}과 같다
     * @param searchWindow
     *            검색 한도의 창(1분~하루)
     */
    public record ApiCaller(@Nullable String secret, @Nullable String previousSecret, @Nullable Integer limit,
            @DefaultValue("1m") Duration window, @Nullable Integer searchLimit,
            @DefaultValue("1m") Duration searchWindow) {

        /**
         * 비밀 값이 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "ApiCaller[secret=" + (secret == null ? "없음" : "****") + ", previousSecret="
                    + (previousSecret == null ? "없음" : "****") + ", limit=" + limit + ", window=" + window
                    + ", searchLimit=" + searchLimit + ", searchWindow=" + searchWindow + "]";
        }
    }

    /**
     * 앞단 프록시 설정 ({@code docs/environment/roles/proxy.md}).
     *
     * @param trustedAddresses
     *            방문자 IP 헤더를 믿을 앞단 프록시의 주소나 대역(권장 인프라: {@code proxy} 네트워크의 Caddy 고정 주소). 요청의 원격 주소가 여기에 들 때만 방문자 IP
     *            헤더({@code kasl.proxy.client-ip-header})를 믿고, 운영 환경의 웹 포트는 여기서 온 연결만 받는다. 운영 환경의 웹 앱에서는 꼭 있어야 한다
     * @param clientIpHeader
     *            신뢰 프록시가 방문자 IP를 담아 넘기는 헤더의 이름(값은 IP 주소 하나). 기본은 {@code CF-Connecting-IP}(권장 인프라의 Cloudflare). 신뢰 프록시는
     *            방문자가 보낸 같은 이름의 헤더를 지우고 자기 값으로 덮어써야 한다
     */
    public record Proxy(@DefaultValue List<@NotBlank String> trustedAddresses,
            @DefaultValue(ClientIpResolver.DEFAULT_CLIENT_IP_HEADER) @NotBlank @Pattern(regexp = "[A-Za-z0-9!#$%&'*+.^_`|~-]+") String clientIpHeader) {
    }

    /**
     * IP 접근 제어 설정 ({@code docs/environment/roles/kr-ip.md}).
     *
     * @param krIpRangesFile
     *            서버 작업이 쓰는 국내 IP 대역 목록 파일. 앱 컨테이너 안의 경로를 적는다(권장 인프라: {@code /data/site-data/kr-ip-ranges}, 서버의
     *            {@code /srv/<사이트>/data/kr-ip-ranges}를 읽기 전용으로 연결). 운영 환경에서는 꼭 있어야 한다. 파일 자체는 없어도 앱이 뜬다(첫 갱신 전). 비워 둔
     *            개발 환경에서는 "관리자 접속은 국내 IP만" 규칙을 적용하지 않는다
     */
    public record Access(@Nullable Path krIpRangesFile) {
    }

    /**
     * 정기 권한 점검 설정. 날짜는 최고관리자가 관리자 화면에서 바꿀 수 있고(설정 저장소) 여기에는 기본값만 둔다.
     *
     * @param dates
     *            매년 이 날짜(한국 시간, {@code MM-dd})가 되면 점검이 필요하다. 2월 29일은 쓸 수 없다. 비워 두면 최대 간격만으로 알린다
     * @param maxInterval
     *            마지막 점검 뒤 이 기간이 지나면 점검이 필요하다. 0보다 커야 한다. 권장 값(6개월)보다 길면 시작 로그와 점검 알림으로 경고한다
     */
    public record AccountReview(
            @DefaultValue({
                    "03-01",
                    "09-01"}) List<@Pattern(regexp = "(0[1-9]|1[0-2])-(0[1-9]|[12][0-9]|3[01])") String> dates,
            @DefaultValue("6m") @NotNull Period maxInterval) {
    }

    /**
     * 정기 점검의 알림과 이상 징후 기준.
     *
     * @param accessAlertDay
     *            지난달까지의 접속기록을 점검하라고 알리기 시작하는 날(매월 이 날부터, 한국 시간). 달마다 있는 날만 쓴다(1~28)
     * @param anomaly
     *            접속기록 점검의 이상 징후 기준
     */
    public record Review(@DefaultValue("1") @Min(1) @Max(28) int accessAlertDay,
            @DefaultValue @Valid Anomaly anomaly) {
    }

    /**
     * 접속기록 점검의 이상 징후 기준. 법에서 온 값이 아니라 KASL의 기본값이다.
     *
     * @param workStartHour
     *            근무 시간의 시작(한국 시간의 시, 0~23). 이 시각보다 앞의 로그인은 "근무 시간 외"다
     * @param workEndHour
     *            근무 시간의 끝(한국 시간의 시, 1~24). 이 시각부터의 로그인은 "근무 시간 외"다
     * @param weekendOffHours
     *            토요일·일요일의 로그인을 모두 "근무 시간 외"로 보는지
     * @param holidayOffHours
     *            공휴일(KASL이 넣어 둔 관공서 공휴일과 사이트가 더한 휴무일)을 모두 "근무 시간 외"로 보는지
     * @param repeatedFailureCount
     *            같은 IP에서 하루(한국 시간)에 인증 실패가 이 횟수 이상이면 "반복 실패"다
     * @param bulkViewSubjects
     *            한 관리자가 하루(한국 시간)에 열람·내려받은 정보주체 수가 이 값 이상이면 "대량 조회"다
     */
    public record Anomaly(@DefaultValue("9") @Min(0) @Max(23) int workStartHour,
            @DefaultValue("18") @Min(1) @Max(24) int workEndHour, @DefaultValue("true") boolean weekendOffHours,
            @DefaultValue("true") boolean holidayOffHours, @DefaultValue("5") @Min(1) int repeatedFailureCount,
            @DefaultValue("300") @Min(1) int bulkViewSubjects) {
    }

    /**
     * 서버 작업 결과 파일 설정.
     *
     * @param dir
     *            서버 작업이 결과 파일을 쓰는 폴더. 앱 컨테이너 안의 경로를 적는다(권장 인프라: {@code /data/status}, 서버의 {@code /srv/<사이트>/status}를 읽기
     *            전용으로 연결). 운영 환경에서는 꼭 있어야 한다
     * @param externalRoles
     *            권장 인프라에서 자체 구성으로 바꾼 역할({@code site.conf}의 스위치가 {@code external}인 것). 이름은 역할 문서의 이름({@code backup},
     *            {@code audit-upload} 등)이고 권장 인프라의 앱 유닛이 넣는다. 이 역할의 결과 파일이 없는 것은 정상이라 "결과 없음"으로 알리지 않는다
     */
    public record Status(@Nullable Path dir,
            @DefaultValue List<@Pattern(regexp = "edge|proxy|malware-scan|backup|audit-upload|kr-ip") String> externalRoles) {
    }

    /**
     * 프론트 빌드 산출물 설정.
     *
     * @param manifest
     *            테스트용이다. 사이트는 바꾸지 않는다. 빌드 산출물 {@code kasl-manifest.json}의 위치. 기본값은 빌드가 jar 안에 넣는 위치다. 운영 환경에서는 꼭 있어야 한다
     */
    public record Frontend(@DefaultValue("classpath:kasl-frontend/kasl-manifest.json") @NotBlank String manifest) {
    }

    /**
     * media 도메인 설정.
     *
     * @param baseUrl
     *            media 도메인의 주소(예: {@code https://media.example.org}). CSP의 {@code img-src}에 들어가고, 이 호스트로 온 요청에만 파일을
     *            내준다. 비워 두면(개발 환경) 본 사이트의 {@code /uploads/} 아래로 내준다
     * @param signingKey
     *            서명된 임시 주소의 키(HMAC-SHA256). 비밀 값 보관소에서 온다({@code kasl.media.signing-key}, 환경 변수로는
     *            {@code KASL_MEDIA_SIGNING_KEY}). 운영 환경에서는 꼭 있어야 하고 32자 이상이어야 한다. 개발 환경은 고정된 기본값을 쓴다
     * @param browserMaxAge
     *            방문자의 브라우저가 공개 파일을 보관하는 시간. 기본 1일이고 줄이기만 할 수 있다(0~1일). 삭제하거나 비공개로 변경한 파일은 엣지 캐시에서 바로 지우지만 이미 본 사람의
     *            브라우저에서는 지울 수 없어 이 시간까지 남는다. 줄이면 다시 방문한 사람이 같은 파일을 더 자주 받는다
     */
    public record Media(@Nullable URI baseUrl, @Nullable String signingKey,
            @DefaultValue("1d") @NotNull @DurationMin(millis = 0) @DurationMax(days = 1) Duration browserMaxAge) {

        /**
         * 서명 키가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "Media[baseUrl=" + baseUrl + ", signingKey=" + (signingKey == null ? "없음" : "****")
                    + ", browserMaxAge="
                    + browserMaxAge + "]";
        }
    }

    /**
     * 파일 저장과 업로드 검사 설정.
     *
     * @param dir
     *            업로드 폴더(운영: {@code /data/uploads}). 운영 환경에서는 꼭 있어야 한다. 개발 환경에서 비우면 임시 폴더
     *            아래({@code <java.io.tmpdir>/kasl-uploads/<사이트 코드>})를 쓴다
     * @param documentMaxSize
     *            문서 첨부 한 개의 용량 한도
     * @param imageMaxSize
     *            이미지 원본 한 개의 용량 한도
     * @param allowZip
     *            ZIP 첨부를 받을지. 기본은 받지 않는다. 켜면 압축 파일 안의 문서는 앱의 형식·매크로 확인(매크로 전용 확장자, 새 형식 문서의 매크로 부분·엑셀 4.0 매크로 시트)을 거치지
     *            않는다. {@code clamd}의 악성프로그램·VBA 매크로 검사는 압축 안도 보지만 매크로를 모두 걸러 내지는 못한다. 꼭 필요할 때만 켠다
     * @param clamd
     *            악성프로그램 검사기({@code clamd}) 접속 설정
     */
    public record Files(@Nullable Path dir, @DefaultValue("20MB") @NotNull DataSize documentMaxSize,
            @DefaultValue("25MB") @NotNull DataSize imageMaxSize, @DefaultValue("false") boolean allowZip,
            @DefaultValue @Valid Clamd clamd) {
    }

    /**
     * {@code clamd} 접속 설정. 유닉스 소켓과 TCP 가운데 하나만 적는다. 운영은 호스트의 소켓 폴더를 연결한 유닉스 소켓을 쓰고, TCP는 테스트의 컨테이너용이다. 둘 다 비우면 개발 환경은
     * EICAR 테스트 문자열만 잡는 테스트용 검사기를 쓰고, 운영 환경은 시작하지 않는다.
     *
     * @param socket
     *            유닉스 소켓의 경로(예: {@code /run/clamav/clamd.ctl})
     * @param host
     *            {@code clamd}에 TCP로 접속할 때의 호스트. 유닉스 소켓({@code kasl.files.clamd.socket})을 쓰면 적지 않는다
     * @param port
     *            {@code clamd}에 TCP로 접속할 때의 포트. {@code kasl.files.clamd.host}를 적었을 때만 쓴다
     * @param streamMaxLength
     *            서버의 {@code clamd.conf}에 적은 {@code StreamMaxLength}와 같은 값. 업로드 한도가 이 값을 넘으면 시작하지 않는다. 기본값은
     *            {@code clamd} 옛 버전의 기본값(25M)이다
     * @param timeout
     *            검사 한 번의 시간 제한(접속부터 결과까지). 넘으면 검사 불가로 본다
     */
    public record Clamd(@Nullable Path socket, @Nullable String host,
            @DefaultValue("3310") @Min(1) @Max(65535) int port,
            @DefaultValue("25MB") @NotNull DataSize streamMaxLength,
            @DefaultValue("60s") @NotNull @DurationMin(seconds = 1) @DurationMax(minutes = 10) Duration timeout) {
    }

    /**
     * 캐시 퍼지 설정.
     *
     * @param provider
     *            퍼지 방법. 운영 환경은 꼭 적는다(빠지면 시작하지 않는다): 앞단 CDN이 Cloudflare면 {@code cloudflare}, 앞단에 캐시가 없으면 {@code none}.
     *            다른 CDN은 사이트가 {@code CachePurger} 빈을 둔다(그때는 이 값을 보지 않는다). 비워 두면 개발 환경은 {@code none}이다
     * @param cloudflare
     *            Cloudflare 설정
     */
    public record CachePurge(@Nullable CachePurgeProvider provider, @DefaultValue @Valid Cloudflare cloudflare) {
    }

    /**
     * 캐시를 지우는 방법.
     */
    public enum CachePurgeProvider {

        /** 지우지 않는다(앞단에 캐시가 없다). */
        NONE,

        /** Cloudflare의 URL 단위 퍼지 API. */
        CLOUDFLARE
    }

    /**
     * Cloudflare 캐시 퍼지 설정.
     *
     * @param zoneId
     *            media 도메인이 속한 zone의 id
     * @param apiToken
     *            캐시 퍼지 권한만 가진 API 토큰. 비밀 값 보관소에서 온다({@code kasl.cache-purge.cloudflare.api-token})
     * @param batchSize
     *            한 번의 호출에 보내는 주소 수. 요금제마다 한도가 달라 가장 낮은 값(30)을 기본으로 둔다
     * @param timeout
     *            캐시 퍼지 API 호출 한 번의 시간 제한
     * @param apiBaseUrl
     *            테스트용이다. 사이트는 바꾸지 않는다. Cloudflare API의 주소
     */
    public record Cloudflare(@Pattern(regexp = "[A-Za-z0-9]{1,64}") @Nullable String zoneId, @Nullable String apiToken,
            @DefaultValue("30") @Min(1) @Max(500) int batchSize,
            @DefaultValue("10s") @NotNull @DurationMin(seconds = 1) @DurationMax(minutes = 2) Duration timeout,
            @DefaultValue("https://api.cloudflare.com/client/v4") @NotNull URI apiBaseUrl) {

        /**
         * 토큰이 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "Cloudflare[zoneId=" + zoneId + ", apiToken=" + (apiToken == null ? "없음" : "****") + ", batchSize="
                    + batchSize + ", timeout=" + timeout + ", apiBaseUrl=" + apiBaseUrl + "]";
        }
    }

    /**
     * 운영 알림 메일 설정({@code docs/environment/roles/monitoring.md}).
     *
     * @param recipients
     *            받는 사람의 주소. 운영자 주소와 고객사 담당자 주소(선택). 비어 있으면 알림 메일을 만들지 않는다
     */
    public record OpsAlert(
            @DefaultValue List<@Pattern(regexp = "[^@\\s<>]+@[^@\\s<>]+") @NotBlank String> recipients) {
    }

    /**
     * 본문 HTML 설정.
     *
     * @param embedOrigins
     *            에디터가 삽입을 허용하는 동영상 출처. CSP의 {@code frame-src}가 같은 목록을 쓴다
     * @param lightBackground
     *            밝은 테마의 본문 배경({@code #rrggbb}). 글자 색의 대비를 이 값과 비교한다
     * @param darkBackground
     *            어두운 테마의 본문 배경. 어두운 테마용 글자 색을 이 값에 맞춰 보정한다(공개 다크 모드 {@code kasl.theme.dark}를 켠 사이트에서만 쓴다)
     */
    public record Html(@DefaultValue("https://www.youtube-nocookie.com") List<@NotBlank String> embedOrigins,
            @DefaultValue("#ffffff") @Pattern(regexp = "#[0-9a-fA-F]{6}") String lightBackground,
            @DefaultValue("#1b1c1f") @Pattern(regexp = "#[0-9a-fA-F]{6}") String darkBackground) {
    }

    /**
     * 공개 화면의 테마 설정.
     *
     * @param dark
     *            공개 화면의 다크 모드: {@code off}(기본), {@code system}, {@code system-with-toggle}. 켜면 본문 출력이 어두운 테마용 글자 색도 낸다.
     *            프론트 빌드가 같은 값을 쓰므로 환경별 설정으로 바꾸지 않는다: 빌드 산출물의 값과 다르면 앱이 시작하지 않는다
     */
    public record Theme(@DefaultValue("off") @NotNull PublicDarkMode dark) {
    }

    /**
     * 휴지통 설정.
     *
     * @param retention
     *            휴지통에 두는 기간. 지나면 예약 작업이 영구 삭제한다. 1일 이상. 날은 {@code 30d}처럼 적는다: {@code m}은 분이다(달이 아니다)
     */
    public record Trash(@DefaultValue("30d") @NotNull @DurationMin(days = 1) Duration retention) {
    }

    /**
     * 팝업존 설정.
     *
     * @param placements
     *            사이트 화면이 그리는 팝업존 위치({@code TOP}, {@code LEFT}, {@code RIGHT}, {@code CONTENT}). 관리자는 이 위치만 고를 수 있고 다른
     *            위치로는 저장할 수 없다. 화면에 자리를 더하면 여기에도 적는다
     */
    public record PopupZone(@DefaultValue("CONTENT") @NotEmpty List<@NotNull PopupZonePlacement> placements) {
    }

    /**
     * 검색엔진 설정.
     *
     * @param indexing
     *            검색엔진 색인을 받을지. 끄면 사이트 전체에 {@code noindex}를 내고 robots.txt가 모두 막는다(운영 전 임시 도메인). 적지 않으면 운영 환경은 켜고 개발 환경은
     *            끈다
     * @param aiCrawlers
     *            AI 크롤러의 기본값. 관리자가 설정 저장소에서 바꾼 값이 있으면 그것을 따른다
     * @param sitemapCacheTtl
     *            만든 sitemap을 메모리에 두는 시간. 공개 상태가 바뀌면 그 전에도 다시 만든다
     * @param aiCrawlersEdgeSync
     *            AI 크롤러 설정이 바뀌면 운영자에게 앞단(CDN·WAF)의 AI 봇 설정을 맞추라고 알리고 [반영 완료]까지 점검 알림에 띄울지. 앞단에 그런 설정이 없는 사이트는 끈다. 꺼도
     *            robots.txt는 바로 바뀐다
     * @param shareImage
     *            메신저와 SNS에 공유한 주소의 미리 보기에 보일 사이트의 기본 그림({@code og:image}). 자기 이미지가 없는 화면(고정 페이지, 목록, 이미지 없는 글)에 쓴다. 적지
     *            않으면 그런 화면에는 그림이 없다
     */
    public record Seo(@Nullable Boolean indexing, @DefaultValue("block") @NotNull AiCrawlerPolicy aiCrawlers,
            @DefaultValue("10m") @NotNull @DurationMin(seconds = 1) Duration sitemapCacheTtl,
            @DefaultValue("true") boolean aiCrawlersEdgeSync, @Nullable @Valid ShareImage shareImage) {
    }

    /**
     * 사이트의 기본 공유 그림. 앱이 시작할 때 파일이 있는지와 켠 언어마다 대체 텍스트가 있는지 확인한다.
     *
     * @param path
     *            그림의 주소. 프론트의 {@code public/}에 둔 PNG나 JPEG 파일이다(예: {@code public/share.png} → {@code /share.png}).
     *            1200×630을 권한다
     * @param alt
     *            언어마다의 대체 텍스트(언어 표기 → 글). 켠 언어마다 적는다
     */
    public record ShareImage(@NotBlank String path, @DefaultValue Map<String, String> alt) {
    }

    /**
     * 공개 폼 설정({@code docs/recipes/public-screen.md} "공개 폼").
     *
     * @param submitLimit
     *            방문자 IP 하나가 창 안에서 낼 수 있는 제출 수
     * @param submitWindow
     *            제출 횟수를 세는 창의 길이
     * @param replyLinkPerAddressDay
     *            1:1 문의의 "링크 다시 받기"를 한 주소로 하루에 받는 수(시간당 3번은 따로 있다). 법에서 온 값이 아니다
     */
    public record Forms(@DefaultValue("5") @Min(1) int submitLimit,
            @DefaultValue("10m") @NotNull @DurationMin(seconds = 1) @DurationMax(days = 1) Duration submitWindow,
            @DefaultValue("5") @Min(1) @Max(100) int replyLinkPerAddressDay) {
    }

    /**
     * 방문 분석 설정.
     *
     * @param cloudflareWebAnalytics
     *            Cloudflare Web Analytics를 쓰는지. 켜면 그 스크립트와 전송 출처가 CSP에 자동으로 들어간다
     */
    public record Analytics(@DefaultValue("false") boolean cloudflareWebAnalytics) {
    }

    /**
     * 비밀 값 설정({@code docs/environment/roles/app-runtime.md}).
     *
     * @param dir
     *            Podman secret이 파일로 연결되는 폴더. 파일 이름이 설정 이름이고 내용이 값이다. 폴더가 없으면 건너뛴다(외부 비밀 저장소를 다른 설정 출처로 붙인 사이트)
     */
    public record Secrets(@DefaultValue("/run/kasl/secrets") @NotNull Path dir) {
    }

    /**
     * 감사 로그 설정.
     *
     * @param exportDir
     *            봉인한 감사 기록과 목록 파일을 쓰는 폴더. 앱 컨테이너 안의 경로를 적는다(권장 인프라: {@code /data/export/audit}, 서버의
     *            {@code /srv/<사이트>/export/audit}). 권장 인프라의 서버 작업이 여기서 R2 감사 버킷으로 올린다. 운영 환경에서는 꼭 있어야 한다
     * @param sealLockTimeout
     *            봉인이 감사 테이블 잠금을 기다리는 한도(시도 한 번마다). 못 얻으면 다시 시도한다
     */
    public record Audit(@Nullable Path exportDir,
            @DefaultValue("5s") @NotNull @DurationMin(millis = 100) @DurationMax(seconds = 60) Duration sealLockTimeout) {
    }

    /**
     * 다시 적용 기록 설정.
     *
     * @param dir
     *            다시 적용 기록 파일을 쓰는 폴더. 앱 컨테이너 안의 경로를 적는다(권장 인프라: {@code /data/replay}, 서버의 {@code /srv/<사이트>/replay}). 운영
     *            환경에서는 꼭 있어야 한다
     * @param keepDays
     *            기록 파일을 서버에 두는 날수(60~3650). 처리방침 초안의 파기 항목에도 이 날수가 적힌다. DB를 되돌릴 수 있는 가장 오래된 시점까지의 날수보다 짧으면, 그때 지운 개인정보가
     *            복원 뒤에 되살아난다. 외부 PostgreSQL이면 DBA의 백업이 남는 날수와 60 가운데 큰 값을 준다(권장 인프라의 서버가 {@code site.conf}의
     *            {@code DB_BACKUP_KEEP_DAYS}로 넣는다)
     */
    public record Replay(@Nullable Path dir,
            @DefaultValue(""
                    + ComplianceDefaults.BACKUP_RETENTION_MAX_DAYS) @Min(ComplianceDefaults.BACKUP_RETENTION_MAX_DAYS) @Max(RetentionChoices.MAX_BACKUP_DAYS) int keepDays) {
    }

    /**
     * 설정 저장소 설정.
     *
     * @param cacheTtl
     *            설정 저장소에서 읽은 값을 메모리에 두고 다시 쓰는 시간. 다른 인스턴스나 서버 명령이 바꾼 값이 늦어도 이 시간 뒤에 보인다. 0이면 매번 DB에서 읽는다
     */
    public record Settings(
            @DefaultValue("5s") @NotNull @DurationMin(millis = 0) @DurationMax(minutes = 1) Duration cacheTtl) {
    }

    /**
     * 예약 작업 설정.
     *
     * @param enabled
     *            예약 작업(보관 기간이 지난 자료의 삭제, 감사 기록 봉인, 예약 공개 등)을 이 인스턴스가 실행하는지. 끄면 이 인스턴스에서는 모두 멈춘다. 여러 인스턴스를 띄워도 작업은 잠금으로
     *            한 번만 실행되므로 끌 필요가 없다. 테스트가 끈다(실제 시각에 따라 작업이 끼어들지 않게). {@code migrate}와 서버 명령 모드에서는 이 값과 관계없이 꺼진다
     */
    public record Scheduling(@DefaultValue("true") boolean enabled) {
    }

    /**
     * 사이트 정보.
     *
     * @param code
     *            사이트 코드. DB 이름과 같다(예: {@code demo}). 소문자로 시작하는 소문자·숫자 31자까지다. 밑줄은 받지 않는다: 컨테이너의 호스트 이름에도 들어가는데
     *            {@link URI}가 밑줄이 든 호스트를 읽지 못한다. 백업 파일 이름에도 들어가 다른 사이트의 백업을 잘못 복원하는 실수를 막는다
     * @param baseUrl
     *            사이트의 주소(예: {@code https://example.org}). 패스키 서명의 origin이 이 주소와 정확히 같아야 하고, 초대·재설정 링크도 이 주소로 만든다. 운영
     *            환경에서는 꼭 있어야 한다
     */
    public record Site(@NotBlank @Pattern(regexp = "[a-z][a-z0-9]{0,30}") @Nullable String code,
            @Nullable URI baseUrl) {

        /**
         * 검증을 통과한 사이트 코드.
         */
        public String requiredCode() {
            if (code == null) {
                throw new IllegalStateException("kasl.site.code가 없습니다");
            }
            return code;
        }
    }

    /**
     * 스키마 변경({@code migrate} 모드) 설정. DB 주소는 앱과 같은 {@code spring.datasource.url}을 쓴다.
     *
     * @param username
     *            스키마 소유 계정. 비우면 역할 이름의 접두어({@code kasl.db.role-prefix})를 붙인 {@code migrator}다
     * @param password
     *            그 계정의 비밀번호. {@code migrate} 모드에서만 넣는다. 운영 중인 앱은 이 값을 갖지 않는다
     * @param lockTimeout
     *            잠금 대기 한도. 못 얻으면 사이트를 멈춰 세우지 않고 실패한다
     * @param statementTimeout
     *            문장 하나의 실행 한도. 넘으면 그 변경이 실패한다(큰 테이블의 색인 만들기처럼 오래 걸리는 변경은 그 배포에서만 값을 올리거나 변경 파일에
     *            {@code -- kasl:maintenance-required} 표시를 붙인다)
     * @param concurrentStatementTimeout
     *            {@code CONCURRENTLY}가 든 파일(트랜잭션 밖에서 실행되는 색인 만들기·지우기)의 문장 실행 한도. 읽기·쓰기를 막지 않는 문장이고 취소되면 쓸 수 없는 색인이 남으므로
     *            따로, 길게 둔다
     * @param allowMaintenance
     *            {@code -- kasl:maintenance-required} 표시가 있는 변경의 실행을 허용하고 잠금 대기 한도와 문장 실행 한도를 푼다. 배포 스크립트가 점검 모드에서만 켠다
     * @param requireCompatibilityMark
     *            적용할 파일마다 {@code -- kasl:compatible-with-previous-app: <이유>} 표시를 요구한다. 표시가 없는 파일이 있으면 아무것도 적용하지 않고
     *            거부한다. 이전 앱을 중지하지 않는 무중단 배포에서 배포 스크립트만 활성화한다
     */
    public record Migrate(@Nullable String username, @Nullable String password,
            @DefaultValue("5s") @NotNull @DurationMin(millis = 1) Duration lockTimeout,
            @DefaultValue("60s") @NotNull @DurationMin(millis = 1) Duration statementTimeout,
            @DefaultValue("30m") @NotNull @DurationMin(millis = 1) Duration concurrentStatementTimeout,
            @DefaultValue("false") boolean allowMaintenance,
            @DefaultValue("false") boolean requireCompatibilityMark) {

        /**
         * 접속할 계정: 정한 값, 없으면 사이트의 {@code migrator} 역할.
         *
         * @param roles
         *            사이트의 역할 이름({@code kasl.db.role-prefix})
         */
        public String resolvedUsername(DbRoles roles) {
            return username == null || username.isBlank() ? roles.migrator() : username;
        }

        /**
         * 비밀번호가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "Migrate[username=" + username + ", password=" + (password == null ? "없음" : "****")
                    + ", lockTimeout="
                    + lockTimeout + ", statementTimeout=" + statementTimeout + ", concurrentStatementTimeout="
                    + concurrentStatementTimeout + ", allowMaintenance=" + allowMaintenance
                    + ", requireCompatibilityMark=" + requireCompatibilityMark
                    + "]";
        }
    }
}
