package dev.isaacwell.kasl.repotools.checkpins;

import java.time.Instant;
import java.util.List;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.repotools.checkpins.Judge.Release;
import dev.isaacwell.kasl.repotools.checkpins.PinList.Pin;

/** 고정 값 하나의 새 버전과 같은 태그의 새 빌드를 묻는다. 닿지 못하면 {@link Http.Unreachable}. 테스트는 가짜를 넣는다. */
public interface Lookup {

    /**
     * 같은 태그의 지금 빌드.
     *
     * @param digest
     *            레지스트리가 지금 그 태그에 준 다이제스트
     * @param pushed
     *            그 빌드를 올린 시각. 모르면 null
     */
    record Build(String digest, @Nullable Instant pushed) {
    }

    /** 지금보다 높을 수 있는 버전과 배포일. 판정({@link Judge})이 거른다. */
    List<Release> releases(Pin pin);

    /** 이미지의 태그가 지금 가리키는 빌드. 이미지가 아니면 null. */
    @Nullable
    Build build(Pin pin);
}
