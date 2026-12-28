package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 대시보드의 "이번 주" 숫자 하나.
 *
 * @param key
 *            고정된 이름(예: {@code form-submissions}). 화면이 순서와 구별에 쓴다
 * @param labelKey
 *            표시 이름의 메시지 키(예: "새 폼 접수")
 * @param count
 *            이번 주의 건수
 * @param link
 *            눌러 갈 화면의 키(점검 알림의 {@code link}와 같은 값, 예: {@code forms}). 화면이 주소로 바꾼다
 */
@ModuleApi
public record WeeklyCount(String key, String labelKey, long count, String link) {
}
