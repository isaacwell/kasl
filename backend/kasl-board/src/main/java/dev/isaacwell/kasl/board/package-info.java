/**
 * KASL 기본 게시판(선택 모듈). 평범한 게시판(공지, 자료실 등)을 사이트 설정({@code kasl.board.boards})에 적어 여러 개 둔다: 제목, 본문, 첨부, 분류, 상단 고정, 공개 상태
 * ({@code docs/recipes/modules.md} "기본 게시판").
 *
 * <p>
 * 의존성에 넣으면 {@link dev.isaacwell.kasl.board.KaslBoardAutoConfiguration}이 켜지고, 스키마 변경({@code db/kasl-board})은
 * {@code migrate} 모드가 코어 다음에 적용한다.
 */
@NullMarked
package dev.isaacwell.kasl.board;

import org.jspecify.annotations.NullMarked;
