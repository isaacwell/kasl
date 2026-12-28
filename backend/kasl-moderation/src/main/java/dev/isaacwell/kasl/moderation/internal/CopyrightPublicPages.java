package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.moderation.internal.LegalRequests.CopyrightAgentView;
import dev.isaacwell.kasl.web.PageBody;
import dev.isaacwell.kasl.web.PageMeta;
import dev.isaacwell.kasl.web.PublicPage;
import dev.isaacwell.kasl.web.PublicPageProvider;
import dev.isaacwell.kasl.web.PublicPageRequest;
import dev.isaacwell.kasl.web.SitemapEntry;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/**
 * 공개 페이지 "저작권 보호 안내"의 첫 HTML: {@code /copyright} (저작권법 제103조 ④, 시행령 제44조).
 *
 * <p>
 * 복제·전송의 중단과 재개 요구를 받을 수령인(성명·소속 부서, 전화번호·팩스번호·이메일, 우편물을 받을 주소)과 중단·재개 요청의 방법(서식, 소명 자료, 기한), 정당한 권리 없이 요청하면 손해를 배상해야
 * 한다는 것(제103조 ⑥)을 보인다. 수령인을 다 적지 않았으면 "준비 중"을 보이고 색인하지 않는다. 신고 모듈을 켠 사이트의 바닥글이 이 주소로 링크한다. 프런트의 라우트 목록에 이 주소가 없어도 앱이
 * 시작한다({@link #routeRequired()}).
 */
public class CopyrightPublicPages implements PublicPageProvider {

    /** "저작권 보호 안내"의 주소. */
    public static final String PATH = "/copyright";

    private static final String KEY = "kasl.copyright.public.";

    private final LegalRequests requests;

    private final MessageSource messages;

    /**
     * @param requests
     *            수령인 정보
     * @param messages
     *            문구 사전
     */
    public CopyrightPublicPages(LegalRequests requests, MessageSource messages) {
        this.requests = requests;
        this.messages = messages;
    }

    @Override
    public List<String> patterns() {
        return List.of(PATH);
    }

    @Override
    public boolean routeRequired() {
        return false;
    }

    @Override
    public Optional<PublicPage> page(PublicPageRequest request) {
        Locale locale = request.locale();
        String title = text("title", locale);
        CopyrightAgentView agent = requests.agent();
        PageBody body = PageBody.titled(title)
                .withText(text("intro", locale));
        PageMeta meta = PageMeta.titled(title);
        if (agent.configured()) {
            body = body.withText(text("agent", locale))
                    .withText(line("agent-name", agent.name(), agent.department(), locale))
                    .withText(line("agent-phone", agent.phone(), null, locale))
                    .withText(agent.fax() == null
                            ? line("agent-fax-none", agent.faxNoneReason(), null, locale)
                            : line("agent-fax", agent.fax(), null, locale))
                    .withText(line("agent-email", agent.email(), null, locale))
                    .withText(line("agent-address", agent.address(), null, locale));
        } else {
            body = body.withText(text("agent-preparing", locale));
            meta = meta.withNoindex();
        }
        body = body.withText(text("takedown", locale))
                .withText(text("resume", locale, ComplianceDefaults.COPYRIGHT_RESUME_REQUEST_DAYS))
                .withText(text("warning", locale));
        return Optional.of(PublicPage.of(meta, body)
                .withData(request.apiUrl(LegalRequestController.PUBLIC_AGENT), agent));
    }

    @Override
    public List<SitemapEntry> sitemapEntries(Locale locale) {
        return requests.agent()
                .configured() ? List.of(SitemapEntry.of(PATH, null)) : List.of();
    }

    private String line(String key, @Nullable String value, @Nullable String extra, Locale locale) {
        String shown = value == null ? "" : value;
        if (extra != null) {
            shown = shown + " (" + extra + ")";
        }
        return text(key, locale, shown);
    }

    private String text(String key, Locale locale, Object... arguments) {
        return messages.getMessage(KEY + key, arguments, locale);
    }
}
