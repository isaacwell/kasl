package dev.isaacwell.kasl.tags;

/**
 * 공개 태그 목록의 한 줄.
 *
 * @param name
 *            보이는 이름
 * @param count
 *            그 태그가 붙은 공개 글의 수
 */
public record TagCount(String name, long count) {
}
