package dev.isaacwell.kasl.publishing;

/**
 * 글의 공개 상태.
 *
 * <p>
 * 방문자에게 보이는 것은 {@link #PUBLISHED}뿐이다. 나머지 셋은 공개 API와 첫 HTML에 나오지 않고 연결된 파일도 비공개다.
 */
public enum PublishStatus {

    /** 임시: 아직 공개한 적 없는 글. */
    DRAFT,

    /** 예약: 정한 시각에 예약 작업이 공개로 바꾼다. 그 전에는 파일도 비공개다. */
    SCHEDULED,

    /** 공개. */
    PUBLISHED,

    /** 숨김: 공개했다가 내린 글. */
    HIDDEN
}
