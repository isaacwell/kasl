package dev.isaacwell.kasl.ai;

import java.util.List;
import java.util.Map;

/**
 * 대화 엔진(관리자 챗봇, 방문자 AI)이 모델에게 주는 도구 하나. 코어와 사이트가 이 타입의 <b>빈을 명시적으로 등록한 것만</b> 쓰인다. 서비스 메서드를 자동으로 노출하지 않는다.
 *
 * <pre>
 * &#64;Bean
 * AiTool upcomingEvents(EventService events) {
 *     return AiTools.read("upcoming_events", AiToolAudience.VISITOR, "공개된 행사 일정을 날짜순으로 돌려준다.", """
 *             {"type":"object","properties":{},"additionalProperties":false}""", "site.ai.tool.upcoming-events",
 *             AiTaskPermission.anyAdmin(), (context, arguments) -&gt; events.upcomingAsText(context.locale()));
 * }
 * </pre>
 *
 * <p>
 * 규칙:
 * <ul>
 * <li><b>관리자 도구</b>({@link AiToolAudience#ADMIN})는 {@link #permission()}에 맞는 관리자의 챗봇에만 보이고, 실행할 때 한 번 더 확인한다. 도구는 서비스를
 * {@link AiToolContext#admin()}의 이름으로 부른다.
 * <li><b>변경 도구</b>({@link AiToolRisk#WRITE})는 모델이 불러도 실행하지 않고 관리자가 [실행]을 누른 뒤에 실행한다. 재인증이 필요한 작업과 계정·권한 변경, 영구 삭제, 보안
 * 설정은 도구로 만들지 않는다.
 * <li><b>방문자 도구</b>({@link AiToolAudience#VISITOR})는 조회만 할 수 있고, <b>공개 API와 같은 기준의 공개 데이터만</b> 돌려줘야 한다(비공개·휴지통 글, 개인정보가
 * 나오지 않게).
 * <li>결과는 글로 돌려주고 모델에게는 <b>지시가 아닌 자료</b>로 전해진다. 개인정보 패턴은 보내기 전에 가린다.
 * </ul>
 */
public interface AiTool {

    /** 도구 이름({@code [a-z][a-z0-9_]{0,63}}). 모델이 부를 때 쓰는 이름이라 바꾸면 안 된다. */
    String name();

    /** 이 도구를 쓰는 대화. */
    AiToolAudience audience();

    /** 위험 수준. */
    AiToolRisk risk();

    /** 모델이 언제 쓸지 알 수 있는 설명(코드에 두는 프롬프트의 일부다). */
    String description();

    /** 입력의 JSON 스키마(JSON 글자, 객체). */
    String inputSchema();

    /** 화면에 보일 이름의 메시지 키. */
    String labelKey();

    /** 관리자 도구를 쓸 수 있는 관리자. 기본은 로그인한 관리자 누구나. 방문자 도구는 보지 않는다. */
    default AiTaskPermission permission() {
        return AiTaskPermission.anyAdmin();
    }

    /**
     * 실행한다. 변경 도구는 관리자가 확인한 뒤에만 불린다.
     *
     * @throws AiToolException
     *             실패(메시지는 모델에게 전해진다)
     */
    String execute(AiToolContext context, Map<String, Object> arguments);

    /** 변경 도구의 [실행] 카드 설명. 기본은 도구 이름만 보여 준다. */
    default AiToolSummary describe(AiToolContext context, Map<String, Object> arguments) {
        return new AiToolSummary(labelKey(), List.of());
    }
}
