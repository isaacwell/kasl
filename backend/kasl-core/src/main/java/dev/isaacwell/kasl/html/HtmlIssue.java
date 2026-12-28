package dev.isaacwell.kasl.html;

/**
 * 정화한 본문에서 찾은, 저장을 막아야 하는 문제. 정화기는 문제를 조용히 고치지 않고 알린다: 저장하는 쪽({@code HtmlBodies.save})이 이 값이 있으면 거부한다.
 *
 * <p>
 * 에디터도 저장 전에 같은 것을 검사한다. 서버의 검사는 에디터를 거치지 않은 요청을 막는 마지막 확인이다.
 */
public enum HtmlIssue {

    /** 본문 배경과의 대비가 기준에 못 미치는 글자 색. 색은 정화 결과에서 빠진다. */
    LOW_CONTRAST_COLOR("kasl.html.error.low-contrast-color", true),

    /** 제목이 없는 표 (KWCAG 5.3.1). */
    TABLE_WITHOUT_TITLE("kasl.html.error.table-without-title", true),

    /** 제목 칸({@code th})이 하나도 없는 표. */
    TABLE_WITHOUT_HEADER("kasl.html.error.table-without-header", true),

    /**
     * 너무 큰 표: 행·열·칸 수가 상한({@code HtmlCleaner.MAX_TABLE_ROWS}·{@code MAX_TABLE_COLUMNS}·{@code MAX_TABLE_CELLS})을 넘는다.
     * 병합 값이 열 상한을 넘는 표도 여기에 든다.
     */
    TABLE_TOO_LARGE("kasl.html.error.table-too-large", false),

    /** 허용하지 않는 출처의 동영상. 동영상은 정화 결과에서 빠지고 대본만 문단으로 남는다. */
    VIDEO_NOT_ALLOWED("kasl.html.error.video-not-allowed", false),

    /**
     * 표 칸 안의 동영상. 칸에는 동영상을 넣을 수 없다(좁은 칸에서 재생 부품을 쓸 수 없고, 표 낭독이 끊긴다). 에디터는 붙여 넣거나 옮긴 동영상을 표 뒤로 옮기므로 에디터를 거친 저장본에는 없다.
     * 동영상은 정화 결과에서 빠지고 대본만 문단으로 남는다.
     */
    VIDEO_IN_TABLE_CELL("kasl.html.error.video-in-table-cell", false),

    /**
     * 말소리가 있는데 자막을 확인하지 않은 동영상 (WCAG 1.2.2). 대본만으로는 안 된다. 동영상은 정화 결과에 그대로 남는다.
     */
    VIDEO_WITHOUT_CAPTIONS("kasl.html.error.video-without-captions", true),

    /** 제목이 없는 동영상 (KWCAG 6.4.2). 출력할 때는 "YouTube 동영상 1"처럼 순번으로 구별하지만 다시 저장할 때는 제목을 받는다. */
    VIDEO_WITHOUT_TITLE("kasl.html.error.video-without-title", true),

    /** 제목이 너무 긴 동영상({@code HtmlCleaner.MAX_VIDEO_TITLE}자 넘게). */
    VIDEO_TITLE_TOO_LONG("kasl.html.error.video-title-too-long", false),

    /** 소리(말소리, 음악·효과음만, 소리 없음)를 고르지 않은 동영상. */
    VIDEO_WITHOUT_SOUND_CHOICE("kasl.html.error.video-without-sound-choice", true),

    /** 대본(화면 설명)이 있어야 하는데 없는 동영상: 음악·효과음만 있거나 소리가 없거나 한 사람만 말하는 동영상 (WCAG 1.2.1, KWCAG 5.2.1). */
    VIDEO_WITHOUT_TRANSCRIPT("kasl.html.error.video-without-transcript", true),

    /** 화면 해설을 고르지 않았거나 그 소리에 맞지 않는 것을 고른 동영상 (WCAG 1.2.5). */
    VIDEO_WITHOUT_DESCRIPTION_CHOICE("kasl.html.error.video-without-description-choice", true),

    /** 화면 해설판(해설을 넣은 별도의 동영상)을 골랐는데 그 주소가 없거나 허용하지 않는 출처인 동영상. */
    VIDEO_DESCRIBED_VERSION_INVALID("kasl.html.error.video-described-version-invalid", false),

    /** 화면 해설판이 본 동영상과 같은 영상인 동영상. 해설이 본 동영상의 소리에 들어 있으면 별도의 해설판이 아니라 그 선택지({@code in-audio})를 골라야 한다. */
    VIDEO_DESCRIBED_VERSION_SAME("kasl.html.error.video-described-version-same", true),

    /** 화면 해설판의 자막을 확인하지 않은 동영상. */
    VIDEO_DESCRIBED_WITHOUT_CAPTIONS("kasl.html.error.video-described-without-captions", true);

    private final String messageKey;

    private final boolean accessibility;

    HtmlIssue(String messageKey, boolean accessibility) {
        this.messageKey = messageKey;
        this.accessibility = accessibility;
    }

    /**
     * 읽는 사람의 접근성을 위한 문제인지. 관리자의 글은 이런 문제가 있어도 저장을 막고, 회원의 글은 편집기가 안내만 하고 막지 않는다({@code HtmlBodies.saveByMember}). 아니면
     * 크기 한도나 허용하지 않는 출처처럼 누구의 글이든 막는 문제다.
     */
    public boolean accessibility() {
        return accessibility;
    }

    /**
     * 사용자에게 보일 글의 메시지 키. 인자는 건수다.
     */
    public String messageKey() {
        return messageKey;
    }
}
