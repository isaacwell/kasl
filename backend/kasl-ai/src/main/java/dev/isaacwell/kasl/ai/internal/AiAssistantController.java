package dev.isaacwell.kasl.ai.internal;

import dev.isaacwell.kasl.ai.AiProperties;
import dev.isaacwell.kasl.ai.AiProperties.AdminAssistant;
import dev.isaacwell.kasl.ai.AiTool;
import dev.isaacwell.kasl.ai.internal.AiChatDtos.ActionRequest;
import dev.isaacwell.kasl.ai.internal.AiChatDtos.ActionResult;
import dev.isaacwell.kasl.ai.internal.AiChatDtos.AssistantStatus;
import dev.isaacwell.kasl.ai.internal.AiChatDtos.ChatReply;
import dev.isaacwell.kasl.ai.internal.AiChatDtos.ChatRequest;
import dev.isaacwell.kasl.ai.internal.AiChatDtos.ToolView;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.security.AuthenticatedOnly;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.context.MessageSource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 관리자 챗봇 API. 로그인한 관리자면 부를 수 있고, 도구는 그 관리자의 권한에 맞는 것만 보이고 실행된다. 서버는 대화를 두지 않는다: 답에 실린 서명된 대화({@code state})를 화면이 탭 저장소에
 * 두었다가 다음 질문·카드 결정과 함께 보낸다. 서명에는 로그인 세션 식별자가 들어가 같은 세션에서만 이어 쓴다.
 *
 * <p>
 * 답은 꾸밈 없는 글이다. 화면은 HTML로 해석하지 않고, 흘러나오는 동안 {@code aria-live}로 읽지 않는다(이 API는 한 번에 완성된 답을 돌려준다).
 */
@RestController
public class AiAssistantController {

    /** 챗봇 API의 주소. */
    public static final String BASE = AiAdminController.BASE + "/assistant";

    private final AiChatEngine engine;

    private final AiToolRegistry tools;

    private final AiProperties properties;

    private final MessageSource messages;

    public AiAssistantController(AiChatEngine engine, AiToolRegistry tools, AiProperties properties,
            MessageSource messages) {
        this.engine = engine;
        this.tools = tools;
        this.properties = properties;
        this.messages = messages;
    }

    /**
     * 챗봇의 상태와 이 관리자의 챗봇이 쓸 수 있는 도구. 화면은 {@code available}이 거짓이면 챗봇을 그리지 않는다.
     */
    @GetMapping(BASE + "/status")
    @AuthenticatedOnly
    AssistantStatus status(@CurrentAdmin AdminPrincipal admin) {
        AdminAssistant config = properties.adminAssistant();
        List<ToolView> views = new ArrayList<>();
        boolean available = engine.adminAvailable();
        if (available) {
            for (AiTool tool : tools.forAdmin(admin)) {
                views.add(
                        new ToolView(tool.name(),
                                Objects.requireNonNullElse(messages.getMessage(tool.labelKey(), null, tool
                                        .name(), KaslLocales.ADMIN_LOCALE), tool.name()),
                                tool.risk()));
            }
        }
        return new AssistantStatus(available, config.enabled(), views, config.maxInputChars(), engine
                .adminMaxMessages(), config.maxToolCalls());
    }

    /**
     * 질문 하나. 대화가 없으면 새로 시작한다.
     */
    @PostMapping(BASE + "/chat")
    @AuthenticatedOnly
    ChatReply chat(@CurrentAdmin AdminPrincipal admin, HttpServletRequest request,
            @Valid @RequestBody ChatRequest body) {
        return engine.adminTurn(admin, request.getSession()
                .getId(), body.state(), body.message(), Boolean.TRUE.equals(body.personalDataConfirmed()));
    }

    /**
     * 변경 작업 카드에 대한 결정. {@code CONFIRM}이면 그 관리자의 권한으로 실행한다. 카드는 본문의 서명된 대화에서 찾는다.
     */
    @PostMapping(BASE + "/chat/actions/{actionId}")
    @AuthenticatedOnly
    ActionResult decide(@CurrentAdmin AdminPrincipal admin, HttpServletRequest request, @PathVariable String actionId,
            @Valid @RequestBody ActionRequest body) {
        boolean confirm;
        if ("CONFIRM".equals(body.decision())) {
            confirm = true;
        } else if ("REJECT".equals(body.decision())) {
            confirm = false;
        } else {
            throw InvalidInputException.of("decision", "kasl.error.validation");
        }
        return engine.decide(admin, request.getSession()
                .getId(), body.state(), actionId, confirm);
    }
}
