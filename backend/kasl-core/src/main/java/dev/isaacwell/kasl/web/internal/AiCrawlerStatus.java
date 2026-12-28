package dev.isaacwell.kasl.web.internal;

import dev.isaacwell.kasl.web.AiCrawlerPolicy;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * AI 크롤러 설정의 지금 상태.
 *
 * @param policy
 *            지금 적용되는 값. 저장된 값이 없으면 yaml의 기본값이다
 * @param customized
 *            관리자가 저장한 값이 있는지. 거짓이면 yaml의 기본값을 따르는 중이다
 * @param edgeSync
 *            설정이 바뀌면 운영자에게 앞단(CDN·WAF)의 AI 봇 설정을 맞추라고 알리는지({@code kasl.seo.ai-crawlers-edge-sync}). 거짓이면 robots.txt만
 *            바뀌고 알림·반영 대기가 없다. 화면이 설정 안내를 이 값으로 가른다
 * @param edgePending
 *            앞단(CDN·WAF) 설정 반영을 기다리는 중인지
 * @param pendingPolicy
 *            운영자가 앞단에 맞춰야 할 값. 기다리는 것이 없으면 {@code null}
 * @param changedAt
 *            마지막으로 바뀐 시각. 기다리는 중이면 그 변경의 시각이다. 한 번도 바꾸지 않았으면 {@code null}
 * @param alertRecipients
 *            운영 알림 메일을 받는 사람의 수. 0이면 바꿔도 운영자에게 메일이 가지 않는다
 */
public record AiCrawlerStatus(AiCrawlerPolicy policy, boolean customized, boolean edgeSync, boolean edgePending,
        @Nullable AiCrawlerPolicy pendingPolicy, @Nullable Instant changedAt, int alertRecipients) {
}
