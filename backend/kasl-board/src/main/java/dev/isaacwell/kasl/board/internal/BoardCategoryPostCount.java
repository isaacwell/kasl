package dev.isaacwell.kasl.board.internal;

/**
 * 분류 하나의 글 수(휴지통 제외).
 *
 * @param categoryId
 *            분류의 id
 * @param posts
 *            글 수
 */
public record BoardCategoryPostCount(long categoryId, long posts) {
}
