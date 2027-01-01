package dev.isaacwell.kasl.commerce.mock.internal;

import dev.isaacwell.kasl.security.ResponseContentSecurityPolicy;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.Locale;
import org.springframework.context.MessageSource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.util.HtmlUtils;

/** 모의 결제창과 결제 수단의 등록 창이 함께 사용하는 화면의 틀. 실제 결제가 아님을 항상 표시한다. */
public class MockWindowPages {

    private static final String KEY = "kasl.commerce-mock.";

    private static final String STYLE = "body{font-family:system-ui,sans-serif;line-height:1.6;margin:0;"
            + "word-break:keep-all;overflow-wrap:anywhere;color:#1a1a1a;background:#fff}"
            + "main{max-width:36rem;margin:auto;padding:1.5rem}"
            + ".notice{border:2px solid #8a4b00;padding:.75rem;font-weight:700}"
            + "fieldset{margin:1.5rem 0;padding:1rem;border:1px solid #767676}label{display:block;padding:.25rem 0}"
            + "select,input[type=number],button{font:inherit;min-height:2.75rem;padding:.25rem .75rem}"
            + "button{padding:.5rem 1.5rem}:focus-visible{outline:3px solid #0b57d0;outline-offset:2px}";

    private final MessageSource messages;

    /**
     * @param messages
     *            문구 사전
     */
    public MockWindowPages(MessageSource messages) {
        this.messages = messages;
    }

    /**
     * 화면을 만든다.
     *
     * @param request
     *            요청
     * @param returnUrl
     *            결과를 선택한 뒤 이동할 주소. 폼을 보낸 뒤 이 주소로 이동하는 것만 허용한다
     * @param content
     *            본문의 HTML
     */
    public ResponseEntity<String> page(HttpServletRequest request, URI returnUrl, String content) {
        ResponseContentSecurityPolicy.apply(request, "default-src 'none'; base-uri 'none'; frame-ancestors 'none'; "
                + "img-src 'self'; style-src " + styleHash() + "; form-action 'self' " + returnUrl.getScheme() + "://"
                + returnUrl
                        .getRawAuthority());
        String title = text("title");
        String html = "<!doctype html><html lang=\"ko\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
                + "<meta name=\"robots\" content=\"noindex\">"
                + "<link rel=\"icon\" href=\"/favicon.svg\" type=\"image/svg+xml\"><title>" + title + "</title><style>"
                + STYLE
                + "</style></head><body><main><h1>" + title + "</h1><p class=\"notice\">" + text("notice") + "</p>"
                + content + "</main></body></html>";
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8))
                .body(html);
    }

    private static String styleHash() {
        try {
            return "'sha256-" + Base64.getEncoder()
                    .encodeToString(MessageDigest.getInstance("SHA-256")
                            .digest(STYLE.getBytes(StandardCharsets.UTF_8)))
                    + "'";
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** HTML에 넣을 수 있게 변환한 문구. */
    public String text(String name, Object... arguments) {
        return HtmlUtils.htmlEscape(messages.getMessage(KEY + name, arguments, Locale.KOREAN));
    }
}
