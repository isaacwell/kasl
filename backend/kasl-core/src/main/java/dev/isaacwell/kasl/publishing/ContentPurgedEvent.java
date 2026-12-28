package dev.isaacwell.kasl.publishing;

/**
 * 글이 영구 삭제됐다는 알림(Spring 이벤트, 지운 트랜잭션 안에서 낸다). 글에 딸린 것을 글 테이블 밖에 두는 선택 모듈(댓글의 묶음 등)이 듣고 함께 지운다. 휴지통의 영구 삭제(관리자, 보관 기간
 * 만료, 복원 뒤 다시 적용)가 내고, 휴지통 없이 지우는 기능은 {@link ContentPurges#purged}로 낸다.
 *
 * <p>
 * 듣는 쪽은 같은 트랜잭션 안에서 지운다({@code @EventListener}): 지우기가 실패하면 글의 삭제도 되돌아간다.
 *
 * @param type
 *            콘텐츠 종류({@code Owner.type}과 같은 표기)
 * @param id
 *            글의 id
 */
public record ContentPurgedEvent(String type, long id) {
}
