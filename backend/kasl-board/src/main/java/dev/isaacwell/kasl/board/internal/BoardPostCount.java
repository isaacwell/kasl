package dev.isaacwell.kasl.board.internal;

/**
 * 게시판 하나의 글 수(휴지통 제외).
 *
 * @param boardId
 *            게시판의 id
 * @param posts
 *            글 수
 */
public record BoardPostCount(long boardId, long posts) {
}
