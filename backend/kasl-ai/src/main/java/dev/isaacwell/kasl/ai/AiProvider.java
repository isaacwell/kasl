package dev.isaacwell.kasl.ai;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * AI 공급자의 연결 지점. 구현은 내부 형식({@link AiProviderRequest})을 그 공급자의 API 모양으로 바꿔 부르고 응답을 돌려준다.
 *
 * <p>
 * 구현은 공급자 모듈에 있다: Anthropic({@code kasl-ai-anthropic}, 이름 {@code anthropic})과 OpenAI({@code kasl-ai-openai},
 * {@code openai}). 모듈은 {@link AiProviderFactory} 빈을 내놓고 {@code kasl.ai.provider}로 고른다. 기능 코드는 이 인터페이스를 직접 부르지 않는다: 허용
 * 확인, 개인정보 처리, 한도, 기록은 {@link AiGateway}가 한다. 구현은 요청의 {@link AiProviderRequest#keyScope()} 키를 쓰고, 시간 제한과
 * 재시도({@link AiProviderRetries})를 지키며, 본문과 키를 로그에 남기지 않는다.
 */
@ModuleApi
public interface AiProvider {

    /** 설정({@code kasl.ai.provider})에 적는 이름. 소문자와 붙임표만 쓴다. */
    String key();

    /**
     * 요청 하나를 보내고 응답을 기다린다.
     *
     * @throws AiProviderException
     *             호출이 실패했을 때
     */
    AiProviderResponse generate(AiProviderRequest request);
}
