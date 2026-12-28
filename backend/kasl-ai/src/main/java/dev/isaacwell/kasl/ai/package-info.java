/**
 * KASL AI 연계(선택 모듈). AI 게이트웨이, 공급자 연결 지점, 단발 작업(작성 보조, 대체 텍스트 제안, 콘텐츠 점검), 한도와 사용량, AI 사용 표시
 * ({@code docs/recipes/modules.md} "AI").
 *
 * <p>
 * 의존성에 넣어도 {@code kasl.ai.enabled}가 꺼져 있으면(기본) 공급자를 부르지 않는다. AI 호출은 {@link dev.isaacwell.kasl.ai.AiGateway} 한 곳으로만 나간다.
 * 스키마 변경({@code db/kasl-ai})은 {@code migrate} 모드가 코어 다음에 적용한다.
 */
@NullMarked
package dev.isaacwell.kasl.ai;

import org.jspecify.annotations.NullMarked;
