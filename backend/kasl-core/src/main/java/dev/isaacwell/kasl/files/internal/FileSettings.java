package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.autoconfigure.KaslEnvironment;
import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import dev.isaacwell.kasl.autoconfigure.internal.ServerDirectories;
import dev.isaacwell.kasl.security.DevelopmentSecrets;
import dev.isaacwell.kasl.security.internal.ContentSecurityPolicy;
import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import org.jspecify.annotations.Nullable;
import org.springframework.core.env.Environment;
import org.springframework.util.unit.DataSize;

/**
 * 파일 영역이 쓰는 설정을 {@code kasl.*} 속성에서 풀어 검증한 값.
 *
 * @param root
 *            업로드 폴더
 * @param documentMaxBytes
 *            문서 첨부의 용량 한도
 * @param imageMaxBytes
 *            이미지 원본의 용량 한도
 * @param allowZip
 *            ZIP 첨부를 받을지
 * @param mediaBaseUrl
 *            media 도메인의 주소(끝의 빗금 없음). 없으면 {@code null}
 * @param mediaHost
 *            media 도메인의 호스트(기본 포트가 아니면 {@code host:port}). 없으면 {@code null}
 * @param siteOrigin
 *            본 사이트의 출처. media 응답의 CORS 헤더에 쓴다. 없으면 {@code null}
 * @param signingKey
 *            서명된 임시 주소의 키
 * @param temporaryRetention
 *            연결되지 않은 임시 파일을 두는 시간
 */
public record FileSettings(Path root, long documentMaxBytes, long imageMaxBytes, boolean allowZip,
        @Nullable String mediaBaseUrl, @Nullable String mediaHost, @Nullable String siteOrigin, String signingKey,
        Duration temporaryRetention) {

    /** 임시 상태로 둘 수 있는 시간. */
    public static final Duration TEMPORARY_RETENTION = Duration.ofHours(24);

    /** 서명 키의 설정 이름. 환경 변수로는 {@code KASL_MEDIA_SIGNING_KEY}다. */
    public static final String SIGNING_KEY_PROPERTY = "kasl.media.signing-key";

    /** 개발 환경에서 서명 키를 적지 않았을 때 쓰는 값. 운영 환경에서는 쓰지 않는다. */
    static final String DEVELOPMENT_SIGNING_KEY = "kasl-development-media-signing-key-not-for-production";

    /** 개발 환경에서 업로드 폴더를 적지 않았을 때 임시 폴더({@code java.io.tmpdir}) 아래에 만드는 폴더의 이름. */
    static final String DEVELOPMENT_ROOT = "kasl-uploads";

    private static final int MIN_SIGNING_KEY_LENGTH = 32;

    private static final String MULTIPART_MAX_FILE_SIZE = "spring.servlet.multipart.max-file-size";

    /**
     * 설정에서 값을 푼다.
     *
     * @throws IllegalStateException
     *             운영 환경에 꼭 있어야 하는 값이 없거나 값이 서로 맞지 않을 때. 앱이 시작하지 않는다
     */
    public static FileSettings from(KaslProperties properties, Environment environment) {
        boolean production = properties.environment() == KaslEnvironment.PRODUCTION;
        KaslProperties.Files files = properties.files();
        Path configuredDir = files.dir();
        Path root = ServerDirectories.resolve("kasl.files.dir",
                configuredDir == null && !production ? developmentRoot(properties) : configuredDir,
                properties.environment());
        if (root == null) {
            throw new IllegalStateException("kasl.files.dir가 없습니다");
        }
        long documentMax = files.documentMaxSize()
                .toBytes();
        long imageMax = files.imageMaxSize()
                .toBytes();
        long largest = Math.max(documentMax, imageMax);
        if (documentMax <= 0 || imageMax <= 0) {
            throw new IllegalStateException("kasl.files.document-max-size와 kasl.files.image-max-size는 0보다 커야 합니다");
        }
        long streamMax = files.clamd()
                .streamMaxLength()
                .toBytes();
        if (largest > streamMax) {
            throw new IllegalStateException("업로드 한도(" + DataSize.ofBytes(largest)
                    .toMegabytes() + "MB)가 clamd의 StreamMaxLength(kasl.files.clamd.stream-max-length, "
                    + DataSize.ofBytes(streamMax)
                            .toMegabytes()
                    + "MB)보다 큽니다. 이를 넘는 파일은 검사할 수 없어 받을 수 없습니다. clamd.conf의 StreamMaxLength와 이 설정을 함께 늘리세요");
        }
        DataSize multipartMax = environment.getProperty(MULTIPART_MAX_FILE_SIZE, DataSize.class);
        if (multipartMax != null && multipartMax.toBytes() >= 0 && largest > multipartMax.toBytes()) {
            throw new IllegalStateException("업로드 한도(" + DataSize.ofBytes(largest)
                    .toMegabytes() + "MB)가 " + MULTIPART_MAX_FILE_SIZE + "(" + multipartMax.toMegabytes()
                    + "MB)보다 큽니다. 요청이 서비스에 이르기 전에 잘립니다. 두 설정을 함께 늘리세요");
        }

        URI mediaBase = properties.media()
                .baseUrl();
        String mediaBaseUrl = null;
        String mediaHost = null;
        if (mediaBase != null) {
            mediaBaseUrl = ContentSecurityPolicy.originOf(mediaBase);
            String path = mediaBase.getRawPath();
            if (mediaBase.getHost() == null || (path != null && !path.isEmpty() && !path.equals("/"))
                    || mediaBase.getRawQuery() != null) {
                throw new IllegalStateException(
                        "kasl.media.base-url은 경로 없는 주소여야 합니다(예: https://media.example.org): " + mediaBase);
            }
            if (production && !"https".equalsIgnoreCase(mediaBase.getScheme())) {
                throw new IllegalStateException("운영 환경의 kasl.media.base-url은 https여야 합니다: " + mediaBase);
            }
            mediaHost = mediaBase.getPort() == -1
                    ? mediaBase.getHost()
                    : mediaBase.getHost() + ":" + mediaBase.getPort();
        } else if (production) {
            throw new IllegalStateException("kasl.media.base-url이 없습니다. 운영 환경에서는 업로드한 파일을 본 사이트와 다른 호스트(media 도메인)에서만 "
                    + "내줍니다");
        }
        URI siteBase = properties.site()
                .baseUrl();
        String siteOrigin = siteBase == null ? null : ContentSecurityPolicy.originOf(siteBase);
        if (mediaBaseUrl != null && mediaBaseUrl.equals(siteOrigin)) {
            throw new IllegalStateException(
                    "kasl.media.base-url이 사이트 주소(kasl.site.base-url)와 같습니다. media 도메인은 본 사이트와 다른 호스트여야 합니다");
        }
        // 회원 업로드를 켠 사이트는 등록 도메인(eTLD+1)까지 달라야 한다. 그 검사는 회원 모듈(MemberUploadDomains)이 한다.

        String configuredKey = properties.media()
                .signingKey();
        DevelopmentSecrets.rejectInProduction(properties.environment(), SIGNING_KEY_PROPERTY, configuredKey,
                DEVELOPMENT_SIGNING_KEY);
        if (production && (configuredKey == null || configuredKey.length() < MIN_SIGNING_KEY_LENGTH)) {
            throw new IllegalStateException(SIGNING_KEY_PROPERTY + "가 없거나 " + MIN_SIGNING_KEY_LENGTH
                    + "자보다 짧습니다. 서명된 임시 주소의 키입니다(비밀 값 보관소)");
        }
        String key = configuredKey == null || configuredKey.isBlank() ? DEVELOPMENT_SIGNING_KEY : configuredKey;
        return new FileSettings(root, documentMax, imageMax, files.allowZip(), mediaBaseUrl, mediaHost, siteOrigin,
                key, TEMPORARY_RETENTION);
    }

    /** 개발 환경의 기본 업로드 폴더: 임시 폴더 아래 사이트 코드별 폴더. 재부팅하면 사라질 수 있어 개발 PC의 설정 파일에는 폴더를 적어 둔다. */
    private static Path developmentRoot(KaslProperties properties) {
        String code = properties.site()
                .code();
        return Path.of(System.getProperty("java.io.tmpdir"), DEVELOPMENT_ROOT, code == null ? "site" : code);
    }

    /**
     * 서명 키가 로그에 찍히지 않게 가린다.
     */
    @Override
    public String toString() {
        return "FileSettings[root=" + root + ", documentMaxBytes=" + documentMaxBytes + ", imageMaxBytes="
                + imageMaxBytes + ", allowZip=" + allowZip + ", mediaBaseUrl=" + mediaBaseUrl + ", signingKey=****]";
    }
}
