package dev.isaacwell.kasl.publishing;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 글의 공개 상태가 바뀌었다는 알림(Spring 이벤트, 바꾼 트랜잭션 안에서 낸다). sitemap이나 첫 HTML처럼 공개 글 목록에 기대는 것이 듣는다.
 *
 * @param type
 *            콘텐츠 종류
 * @param id
 *            글의 id
 * @param from
 *            바뀌기 전 상태
 * @param to
 *            바뀐 뒤 상태
 */
@ModuleApi
public record PublishStatusChangedEvent(String type, long id, PublishStatus from, PublishStatus to) {
}
