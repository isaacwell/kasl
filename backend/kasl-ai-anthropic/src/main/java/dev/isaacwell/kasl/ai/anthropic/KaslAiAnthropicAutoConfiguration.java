package dev.isaacwell.kasl.ai.anthropic;

import dev.isaacwell.kasl.ai.AiProvider;
import dev.isaacwell.kasl.ai.AiProviderFactory;
import java.net.URI;
import dev.isaacwell.kasl.ai.AiProviderSettings;
import dev.isaacwell.kasl.ai.KaslAiAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * Anthropic 공급자 모듈의 자동 구성. 모듈을 의존성에 넣으면 {@link AiProviderFactory}가 생긴다. 클라이언트는 {@code kasl.ai.enabled}를 켜고
 * {@code kasl.ai.provider=anthropic}인 앱에서만 {@code kasl-ai}가 만든다.
 */
@AutoConfiguration(before = KaslAiAutoConfiguration.class)
class KaslAiAnthropicAutoConfiguration {

    @Bean
    AiProviderFactory anthropicAiProviderFactory() {
        return new AiProviderFactory() {

            @Override
            public String key() {
                return AnthropicAiProvider.KEY;
            }

            @Override
            public URI defaultBaseUrl() {
                return AnthropicAiProvider.DEFAULT_BASE_URL;
            }

            @Override
            public AiProvider create(AiProviderSettings settings) {
                return new AnthropicAiProvider(settings);
            }
        };
    }
}
