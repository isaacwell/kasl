package dev.isaacwell.kasl.web.internal;

import org.jspecify.annotations.Nullable;

/**
 * 프론트 빌드의 라우트 목록 한 줄(언어마다 한 줄). 모양은 프론트의 {@code ManifestRoute}와 같다.
 *
 * @param pattern
 *            언어 접두어를 붙인 주소 패턴(예: {@code /en/notices/:id})
 * @param locale
 *            언어(BCP 47). {@code <html lang>}에 그대로 쓴다
 * @param prerender
 *            고정 페이지인지({@code render: "prerender"}). 아니면 데이터 페이지({@code "server"})다
 * @param title
 *            페이지 제목(사이트 이름 제외). 데이터에서 만드는 제목이면 {@code null}
 * @param description
 *            고정 페이지의 설명. 데이터 페이지는 {@code null}
 * @param file
 *            고정 페이지의 프리렌더 파일(프리렌더 폴더 기준). 데이터 페이지는 {@code null}
 * @param noindex
 *            검색에서 빼는 고정 페이지인지(로그인, 메일의 링크로 여는 화면 등). 첫 HTML에 {@code noindex}를 넣고 sitemap에서 뺀다
 */
public record FrontendRoute(String pattern, String locale, boolean prerender, @Nullable String title,
        @Nullable String description, @Nullable String file, boolean noindex) {

    /**
     * 주소 패턴의 모양을 검증한다.
     */
    public FrontendRoute {
        if (!pattern.startsWith("/")) {
            throw new IllegalArgumentException("라우트의 주소 패턴은 /로 시작해야 합니다: " + pattern);
        }
        if (prerender && (file == null || file.contains("..") || file.startsWith("/"))) {
            throw new IllegalArgumentException("고정 페이지의 프리렌더 파일 이름이 맞지 않습니다: " + pattern);
        }
    }
}
