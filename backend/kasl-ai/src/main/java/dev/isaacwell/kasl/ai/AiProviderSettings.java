package dev.isaacwell.kasl.ai;

import dev.isaacwell.kasl.core.ModuleApi;
import java.net.URI;
import org.jspecify.annotations.Nullable;

/**
 * 공급자 모듈이 클라이언트를 만들 때 받는 값. {@code kasl-ai}가 검사를 마친 값이다: 키는 쓰임별로 있고(관리자 키는 늘, 방문자 키는 방문자 AI를 켰을 때), 주소는 운영 환경에서 https다.
 *
 * @param baseUrl
 *            API 주소({@code kasl.ai.<공급자>.base-url}). 없으면 공급자의 공식 주소
 * @param keys
 *            쓰임별 API 키
 * @param maxRetries
 *            재시도 횟수({@code kasl.ai.max-retries}). 공급자 모듈은 SDK의 재시도를 끄고 {@link AiProviderRetries}의 규칙대로 다시 보낸다
 */
@ModuleApi
public record AiProviderSettings(@Nullable URI baseUrl, AiApiKeys keys, int maxRetries) {
}
