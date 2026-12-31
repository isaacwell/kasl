package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.files.FileKind;
import dev.isaacwell.kasl.files.FileStore;
import dev.isaacwell.kasl.files.FileVariant;
import dev.isaacwell.kasl.files.FileVisibility;
import dev.isaacwell.kasl.files.MediaUrls;
import dev.isaacwell.kasl.files.MediaUrls.MediaRequest;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.files.internal.FileRepository.FileRow;
import dev.isaacwell.kasl.security.RequestPaths;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.NoSuchFileException;
import java.time.Duration;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 업로드한 파일을 내준다.
 *
 * <p>
 * 컨트롤러가 아니라 필터 체인의 맨 앞(보안 헤더 필터보다 앞)에 둔 필터다. media 도메인으로 온 요청은 <b>경로가 무엇이든 여기서 끝나고</b> 본 사이트의 API·화면·세션·CSRF·본 사이트용 보안
 * 헤더에 닿지 않는다. media 응답에는 쿠키를 읽지도 쓰지도 않는다(세션을 만들지 않는다). {@code kasl.media.base-url}을 비운 개발 환경에서는 본 사이트의
 * {@code /uploads/} 아래 요청만 맡는다.
 *
 * <ul>
 * <li>요청마다 DB의 {@code file.visibility}와 {@code quarantined_at}으로 판단한다. 파일 위치는 공개 여부와 무관하다.
 * <li>공개 파일: 200, {@code Cache-Control: public, max-age=86400, s-maxage=31536000}. 방문자 브라우저는
 * 1일({@code kasl.media.browser-max-age}로 줄일 수 있다), Cloudflare(공유 캐시)는 1년이다. 브라우저 캐시는 원격으로 지울 수 없어 짧게 두고, 엣지는 삭제·비공개 때
 * 주소 단위로 퍼지한다.
 * <li>주소 단위 퍼지가 지우지 못하는 변형을 만들지 않는다: 서명 없는 요청에 쿼리가 있으면 쿼리를 뗀 주소로 보내는 302({@code private, no-store}), {@code Origin}이 실린
 * 요청은 내용을 내주되 {@code private, no-store}다.
 * <li>비공개·격리·없는 파일·모양이 틀린 경로: <b>404와 {@code Cache-Control: private, no-store}</b>. 사유를 구분하지 않는다.
 * <li>서명된 임시 주소({@code ?exp=…&sig=…}): 서명이 맞고 만료 전이면 비공개 파일도 내주되 {@code Cache-Control: private, no-store}다. 쿼리에
 * {@code exp}나 {@code sig}가 있으면 공개 파일이어도 서명이 맞아야 하고 응답은 캐시하지 않는다. 격리된 파일은 서명이 있어도 404다.
 * <li>모든 응답: {@code Content-Security-Policy: default-src 'none'; sandbox}, {@code X-Content-Type-Options: nosniff}. 내용
 * 형식은 서버가 형식 검사로 정한 값이다. 문서는 원래 파일명(RFC 5987)으로 다운로드를 강제한다.
 * <li>CORS: 본 사이트 출처만 허용한다(관리자 화면이 canvas로 읽는 경우).
 * <li>{@code Range} 요청은 받지 않는다({@code Accept-Ranges: none}). 공개 파일은 엣지가 통째로 캐시한 뒤 범위 요청을 스스로 처리하고, 서명된 주소의 미리보기는 작다.
 * </ul>
 */
public final class MediaServingFilter extends OncePerRequestFilter {

    /** 공유 캐시(Cloudflare)의 보관 시간: 1년. 삭제·비공개 때 주소 단위로 지운다. */
    private static final long EDGE_MAX_AGE_SECONDS = 31_536_000;

    /** 비공개·격리·없는 파일과 서명된 주소의 캐시 헤더. */
    public static final String PRIVATE_CACHE_CONTROL = "private, no-store";

    /** media 응답의 CSP: 아무것도 불러오지 못하고 스크립트도 실행되지 않는다. */
    public static final String CONTENT_SECURITY_POLICY = "default-src 'none'; sandbox";

    private static final Logger log = LoggerFactory.getLogger(MediaServingFilter.class);

    private static final String HSTS = "max-age=31536000";

    private final MediaUrls mediaUrls;

    private final FileRepository repository;

    private final FileStore store;

    private final @Nullable String siteOrigin;

    private final boolean hsts;

    private final String publicCacheControl;

    /**
     * @param mediaUrls
     *            media 요청 판정과 서명 검증
     * @param repository
     *            파일 테이블
     * @param store
     *            저장소
     * @param siteOrigin
     *            본 사이트의 출처(CORS). 없으면 {@code null}
     * @param hsts
     *            HSTS를 붙일지(운영)
     * @param browserMaxAge
     *            방문자 브라우저가 공개 파일을 보관하는 시간
     */
    public MediaServingFilter(MediaUrls mediaUrls, FileRepository repository, FileStore store,
            @Nullable String siteOrigin, boolean hsts, Duration browserMaxAge) {
        this.mediaUrls = mediaUrls;
        this.repository = repository;
        this.store = store;
        this.siteOrigin = siteOrigin;
        this.hsts = hsts;
        this.publicCacheControl = "public, max-age=" + browserMaxAge.toSeconds() + ", s-maxage=" + EDGE_MAX_AGE_SECONDS;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // 저장 경로는 글자 그대로 비교한다(인코딩한 경로는 저장 경로의 모양이 아니라 404).
        String path = RequestPaths.raw(request);
        Optional<MediaRequest> matched = mediaUrls.match(request.getServerName(), request.getServerPort(), path);
        if (matched.isEmpty()) {
            chain.doFilter(request, response);
            return;
        }
        writeCommonHeaders(response);
        String method = request.getMethod();
        boolean head = "HEAD".equals(method);
        if (!"GET".equals(method) && !head) {
            response.setHeader(HttpHeaders.ALLOW, "GET, HEAD");
            response.setHeader(HttpHeaders.CACHE_CONTROL, PRIVATE_CACHE_CONTROL);
            response.setStatus("OPTIONS".equals(method)
                    ? HttpServletResponse.SC_NO_CONTENT
                    : HttpServletResponse.SC_METHOD_NOT_ALLOWED);
            return;
        }
        String storageKey = matched.get()
                .storageKey();
        Optional<FileRow> found = storageKey == null ? Optional.empty() : repository.findByStorageKey(storageKey);
        if (storageKey == null || found.isEmpty()) {
            notFound(response);
            return;
        }
        FileRow row = found.get();
        StoredFile file = row.file();
        String expires = request.getParameter(MediaUrls.EXPIRES_PARAM);
        String signature = request.getParameter(MediaUrls.SIGNATURE_PARAM);
        boolean signed = expires != null || signature != null;
        boolean allowed = signed
                ? mediaUrls.verify(storageKey, expires, signature)
                : file.visibility() == FileVisibility.PUBLIC;
        if (file.quarantined() || !allowed) {
            notFound(response);
            return;
        }
        if (!signed && request.getQueryString() != null) {
            // 서명 없는 요청의 쿼리는 쓰지 않는다. 그 주소로 내용을 주면 엣지가 쿼리마다 따로 캐시하고, 삭제·비공개·격리 때의 주소 단위 퍼지가 그 사본을
            // 지우지 못한다. SNS가 공유한 링크에 붙인 쿼리(?fbclid=…)로 온 사람이 파일을 열 수 있게 쿼리를 뗀 주소로 보낸다. 저장 경로의 모양이 맞는
            // 경로만 여기까지 오므로 다른 곳으로 보낼 수 없다.
            response.setStatus(HttpServletResponse.SC_FOUND);
            response.setHeader(HttpHeaders.LOCATION, path);
            response.setHeader(HttpHeaders.CACHE_CONTROL, PRIVATE_CACHE_CONTROL);
            response.setContentLength(0);
            return;
        }
        Served served = describe(row, storageKey);
        if (served == null) {
            notFound(response);
            return;
        }
        // Origin이 실린 요청(CORS)의 응답은 공유 캐시에 남기지 않는다: 엣지가 그 헤더를 캐시 키에 넣으면 퍼지가 지우지 못하는 사본이 된다.
        boolean cacheable = !signed && request.getHeader(HttpHeaders.ORIGIN) == null;
        try (InputStream content = store.open(storageKey)) {
            response.setStatus(HttpServletResponse.SC_OK);
            response.setHeader(HttpHeaders.CACHE_CONTROL, cacheable ? publicCacheControl : PRIVATE_CACHE_CONTROL);
            // 관리자가 올리지 않은 문서(회원의 첨부)는 검색 결과에 나오지 않게 한다: 광고나 개인정보가 담긴 문서가 사이트의 이름으로 퍼진다
            if (signed || (file.kind() == FileKind.DOCUMENT && file.uploadedBy() == null)) {
                response.setHeader("X-Robots-Tag", "noindex");
            }
            response.setContentType(served.contentType());
            response.setContentLengthLong(served.sizeBytes());
            response.setHeader(HttpHeaders.ACCEPT_RANGES, "none");
            response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                    file.kind() == FileKind.DOCUMENT
                            ? ContentDisposition.attachment()
                                    .filename(file.originalName(), StandardCharsets.UTF_8)
                                    .build()
                                    .toString()
                            : "inline");
            if (!head) {
                content.transferTo(response.getOutputStream());
            }
        } catch (NoSuchFileException e) {
            // DB에는 있는데 저장소에 없다. 일관성 점검이 보고한다.
            log.warn("DB에 있는 파일이 저장소에 없습니다: file={}", file.id());
            if (!response.isCommitted()) {
                response.reset();
                writeCommonHeaders(response);
                notFound(response);
            }
        }
    }

    private record Served(String contentType, long sizeBytes) {
    }

    /** 요청한 경로가 보관본인지 사본인지에 따라 내용 형식과 크기를 정한다. */
    private @Nullable Served describe(FileRow row, String storageKey) {
        StoredFile file = row.file();
        if (file.storageKey()
                .equals(storageKey)) {
            return new Served(file.contentType(), file.sizeBytes());
        }
        for (FileVariant variant : repository.variants(row.dbId())) {
            if (variant.storageKey()
                    .equals(storageKey)) {
                return new Served(storageKey.endsWith(".png") ? "image/png" : "image/jpeg", variant.sizeBytes());
            }
        }
        return null;
    }

    private void writeCommonHeaders(HttpServletResponse response) {
        response.setHeader("Content-Security-Policy", CONTENT_SECURITY_POLICY);
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("Referrer-Policy", "no-referrer");
        // 본 사이트(다른 출처)의 화면이 이미지로 불러 쓸 수 있어야 한다.
        response.setHeader("Cross-Origin-Resource-Policy", "cross-origin");
        if (siteOrigin != null) {
            response.setHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, siteOrigin);
        }
        if (hsts) {
            response.setHeader("Strict-Transport-Security", HSTS);
        }
    }

    private static void notFound(HttpServletResponse response) {
        response.setStatus(HttpServletResponse.SC_NOT_FOUND);
        response.setHeader(HttpHeaders.CACHE_CONTROL, PRIVATE_CACHE_CONTROL);
        response.setHeader("X-Robots-Tag", "noindex");
        response.setContentLength(0);
    }
}
