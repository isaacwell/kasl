package dev.isaacwell.kasl.trash;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 휴지통 화면의 종류 필터에 넣는 항목 하나.
 *
 * @param type
 *            콘텐츠 종류({@code GET /api/admin/trash?type=}에 넣는 값)
 * @param typeLabel
 *            종류의 이름(화면에 보일 글)
 * @param count
 *            휴지통에 든 그 종류의 글 수
 */
@ModuleApi
public record TrashedType(String type, String typeLabel, long count) {
}
