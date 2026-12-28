package dev.isaacwell.kasl.files;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.files.internal.ImageCopies;
import java.util.Collection;

/**
 * 다른 글의 이미지로 사본을 만들어도 되는지 코어 밖의 모듈이 함께 판단하는 확장점 ({@link ImageCopies}).
 *
 * <p>
 * 신고 모듈이 구현한다: 그 이미지가 연결된 글 가운데 처리 중인 신고(접수·차단)나 불법촬영물등 표시가 있는 글이 하나라도 있으면 막는다. 신고 모듈이 없는 사이트에는 구현이 없고 이 확인은 통과다. 사본을
 * 만드는 트랜잭션(원본 파일 행을 잠근 상태)에서 부른다.
 */
@FunctionalInterface
@ModuleApi
public interface FileCopyGuard {

    /**
     * 이 글들 가운데 하나라도 사본 만들기를 막아야 하는 상태인지.
     *
     * @param owners
     *            원본 이미지가 연결된 글들. 비어 있을 수 있다
     * @return 막아야 하면 {@code true}
     */
    boolean blocksCopy(Collection<Owner> owners);
}
