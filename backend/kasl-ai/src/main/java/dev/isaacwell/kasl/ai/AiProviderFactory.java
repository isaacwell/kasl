package dev.isaacwell.kasl.ai;

import dev.isaacwell.kasl.core.ModuleApi;
import java.net.URI;
import org.jspecify.annotations.Nullable;

/**
 * 공급자 모듈({@code kasl-ai-anthropic}, {@code kasl-ai-openai})이 내놓는 연결 지점. 모듈을 의존성에 넣으면 이 빈이 생기고, {@code kasl.ai.enabled}를
 * 켠 앱에서만 {@link #create}로 공급자를 만든다(꺼진 앱에는 바깥으로 나가는 클라이언트가 없다).
 *
 * <p>
 * 서버 설정의 공급자({@code kasl.ai.provider}, {@code site.conf}의 {@code AI_PROVIDER})와 들어 있는 모듈이 다르면 앱이 시작하지 않는다. 사이트는 쓰는 공급자의
 * 모듈 하나만 넣는다.
 */
@ModuleApi
public interface AiProviderFactory {

    /** 설정({@code kasl.ai.provider})에 적는 이름. */
    String key();

    /**
     * 처리방침의 이전받는 자(수탁자) 이름의 기본값. KASL의 공급자 모듈은 값을 주지 않는다: 계약 상대 법인이 고객의 지역에 따라 다르다. 사이트가
     * {@code kasl.ai.transfer.recipient}를 적으면 그 값이 앞선다. 국가·보존 기간·학습 사용은 계약에 달려 있어 기본값을 두지 않는다.
     *
     * @return 기본 이름. 모르면 {@code null}(사이트가 꼭 적는다)
     */
    default @Nullable String defaultRecipient() {
        return null;
    }

    /**
     * 공식 API 주소. 사이트가 {@code kasl.ai.<공급자>.base-url}을 적지 않으면 이 주소로 나간다. 앱 시작 점검이 이 주소에 이어 본다.
     *
     * @return 기본 주소. 모르면 {@code null}(이어 보지 않는다)
     */
    default @Nullable URI defaultBaseUrl() {
        return null;
    }

    /**
     * 공급자를 만든다.
     *
     * @param settings
     *            검사를 마친 주소와 키
     */
    AiProvider create(AiProviderSettings settings);
}
