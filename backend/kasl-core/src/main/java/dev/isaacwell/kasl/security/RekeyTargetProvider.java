package dev.isaacwell.kasl.security;

import java.util.List;

/**
 * 마스터 키를 변경할 때 다시 잠글 대상을 등록하는 빈. 코어와 선택 모듈이 하나씩 두고, 사이트도 {@link Sealer}로 잠근 값을 자기 테이블에 두면 등록한다.
 *
 * <p>
 * {@link Sealer}를 만들 때 적은 <b>열마다</b> 대상이 있어야 앱이 시작한다. 같은 용도로 열 둘에 잠가 두면 둘 다 등록한다.
 */
@FunctionalInterface
public interface RekeyTargetProvider {

    /**
     * 다시 잠글 대상.
     */
    List<RekeyTarget> rekeyTargets();
}
