package dev.isaacwell.kasl.replay;

/**
 * 다시 적용 실행에서 기록 하나가 어떻게 됐는지.
 */
public enum ReplayStatus {

    /** 기록대로 적용했다. */
    APPLIED,

    /** 기록대로 적용할 수 없어 더 닫힌 쪽으로 처리했다. */
    APPLIED_CLOSED,

    /** 대상이 이미 그 상태이거나 없어서 건너뛰었다. */
    SKIPPED,

    /** 처리기가 실패했다. 그 기록의 변경은 되돌렸다. */
    FAILED,

    /** 그 종류의 처리기가 없다(모듈을 뺐거나 사이트가 등록하지 않았다). */
    NO_HANDLER,

    /**
     * 이 DB에서 다시 적용을 끝낸 시각보다 앞선 기록이라 적용하지 않았다. 그 뒤로 앱이 돌았다면 기록의 id가 새로 만든 다른 대상을 가리킬 수 있다. {@code --reapply}를 주면 적용한다.
     */
    STALE,

    /**
     * 이 DB로 앱이 가동을 시작한 시각보다 앞선 기록이라 적용하지 않았다. 다시 적용을 끝내지 않고 앱을 띄웠어도 이렇게 막는다: 앱이 돈 뒤에는 기록의 id가 새로 만든 다른 대상을 가리킬 수 있다.
     * 기록을 하나씩 확인했으면 {@code --after-app-start}로 적용한다.
     */
    APP_STARTED,

    /** {@code --exclude}로 뺐다. */
    EXCLUDED,

    /** 미리 보기({@code --dry-run})라 적용하지 않았다. 처리기는 있다. */
    PLANNED
}
