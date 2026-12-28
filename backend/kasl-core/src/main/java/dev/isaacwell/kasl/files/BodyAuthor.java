package dev.isaacwell.kasl.files;

import java.util.Optional;

/**
 * 관리자가 아닌 사람이 쓰는 본문의 작성자: 어느 파일을 본문에 붙여도 되는지 답한다. 회원 모듈이 구현해 {@link HtmlBodies#saveByMember}에 넘긴다. 사이트 코드는 이것을 구현하지 않고
 * 회원 모듈의 {@code MemberBodies}를 쓴다.
 */
@FunctionalInterface
public interface BodyAuthor {

    /**
     * 이 작성자가 본문에 새로 붙여도 되는 파일이면 돌려준다. 없는 파일과 남의 파일은 똑같이 빈 값이다(파일 id가 맞는지 드러나지 않게).
     */
    Optional<StoredFile> findLinkable(String fileId);
}
