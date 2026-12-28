package dev.isaacwell.kasl.ai.internal;

import dev.isaacwell.kasl.ai.AiProperties;
import dev.isaacwell.kasl.ai.AiProperties.VisitorAssistant;
import dev.isaacwell.kasl.ai.internal.AiChatDtos.VisitorReply;
import dev.isaacwell.kasl.ai.internal.AiChatDtos.VisitorRequest;
import dev.isaacwell.kasl.ai.internal.AiChatDtos.VisitorStatus;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.security.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 방문자 AI의 공개 API. 로그인 없이 부르고, 공개된 정보만 답하며, 대화는 저장하지 않는다(서명된 대화를 돌려준다). {@code /api/public}의 "GET만" 규칙의 예외로 등록한
 * POST다(CSRF와 IP별 횟수 제한이 걸린다).
 */
@RestController
public class AiVisitorController {

    /** 상태 주소. */
    public static final String STATUS = "/api/public/ai/status";

    /** 질문 주소. */
    public static final String CHAT = "/api/public/ai/chat";

    private final AiChatEngine engine;

    private final AiProperties properties;

    private final KaslLocales locales;

    private final ClientIpResolver ipResolver;

    private final MessageSource messages;

    public AiVisitorController(AiChatEngine engine, AiProperties properties, KaslLocales locales,
            ClientIpResolver ipResolver, MessageSource messages) {
        this.engine = engine;
        this.properties = properties;
        this.locales = locales;
        this.ipResolver = ipResolver;
        this.messages = messages;
    }

    /**
     * 방문자 AI의 상태와 고지·안내 문구. 꺼져 있거나 끄기 스위치로 멈춰 있으면 {@code available}이 거짓이고 화면은 버튼을 그리지 않는다. 처리방침을 시행하기 전이면
     * {@code privacyPolicyPending}이 참이고 화면은 질문을 입력하는 칸 대신 안내를 그린다.
     */
    @GetMapping(STATUS)
    VisitorStatus status(@RequestParam(name = "locale", required = false) @Nullable String locale) {
        return statusFor(resolve(locale));
    }

    /**
     * 그 언어의 상태. 공개 API와 첫 HTML의 초기 데이터({@link AiVisitorLayoutData})가 같은 값을 낸다.
     */
    public VisitorStatus statusFor(Locale resolved) {
        VisitorAssistant config = properties.visitorAssistant();
        String name = config.name() == null
                ? messages.getMessage("kasl.ai.chat.visitor.default-name", null, resolved)
                : config.name();
        // 사이트가 정한 이름은 언어마다 나뉘지 않는다: 기본 언어의 글로 본다
        Locale nameLocale = config.name() == null ? resolved : locales.defaultLocale();
        Intro intro = intro(config, resolved);
        return new VisitorStatus(engine.visitorAvailable(), name, nameLocale.toLanguageTag(),
                intro == null ? null : intro.text(), intro == null ? null : intro.locale(),
                messages.getMessage("kasl.ai.chat.visitor.ai-notice", null, resolved),
                messages.getMessage("kasl.ai.chat.visitor.privacy-notice", null, resolved),
                config.contactPath(), config.maxInputChars(),
                engine.visitorMaxQuestions(), config.pages(), engine.privacyPolicyPending());
    }

    /**
     * 질문 하나. 대화가 없으면 새로 시작한다.
     */
    @PostMapping(CHAT)
    VisitorReply chat(HttpServletRequest request, @Valid @RequestBody VisitorRequest body) {
        return engine.visitorTurn(ipResolver.resolve(request), body.sessionId(), resolve(body.locale()), body
                .state(), body.message());
    }

    private Locale resolve(@Nullable String tag) {
        return locales.find(tag)
                .orElse(locales.defaultLocale());
    }

    /** 소개 문구를 찾은 언어와 글. 그 언어의 글이 없으면 기본 언어의 글이다 */
    private @Nullable Intro intro(VisitorAssistant config, Locale locale) {
        Map<String, String> intro = config.intro();
        if (intro == null) {
            return null;
        }
        for (Locale candidate : List.of(locale, locales.defaultLocale())) {
            String text = intro.get(candidate.toLanguageTag());
            if (text != null) {
                return new Intro(text, candidate.toLanguageTag());
            }
        }
        return null;
    }

    private record Intro(String text, String locale) {
    }
}
