package dev.isaacwell.kasl.devtools.site.samples;

import java.util.List;
import java.util.Locale;

import org.jspecify.annotations.Nullable;

/**
 * 기능의 유형과 그 견본(데모 사이트의 기능). 레시피는 {@code .claude/kasl/docs/recipes/}의
 * {@code post.md}·{@code ordered.md}·{@code page.md}다.
 */
public enum FeatureType {

    /** 게시물형: 목록 + 상세, 공개 상태. */
    POST("post", "example-post"),
    /** 정렬 목록형: 개수가 적고 순서를 관리자가 정한다. */
    ORDERED("ordered", "example-ordered"),
    /** 단일 페이지형: 언어마다 레코드 하나. */
    PAGE("page", "example-page");

    private final String option;
    private final String sample;

    FeatureType(String option, String sample) {
        this.option = option;
        this.sample = sample;
    }

    /** {@code --type}의 값. */
    public String option() {
        return option;
    }

    /** 견본 기능의 이름. */
    public FeatureNames sample() {
        return FeatureNames.derive(sample);
    }

    /** 견본의 문구가 기능을 부르는 말(메뉴 이름 등). 새 기능의 이름을 모르고 조사도 달라져 명령이 바꾸지 못하므로, 남은 파일을 알린다. */
    public List<String> sampleTexts() {
        return switch (this) {
            case POST -> List.of("행사 안내", "Events");
            case ORDERED -> List.of("사업", "Business area");
            case PAGE -> List.of("인사말", "Greeting");
        };
    }

    /** 견본에만 있는 항목(유형의 공통이 아닌 필드)의 알림. 그대로 복사하면 컴파일과 테스트는 통과하므로, 지우거나 바꾸는 자리를 알린다. 없으면 빈 값. */
    public @Nullable String sampleFieldsNote() {
        return switch (this) {
            case POST -> "샘플에만 있는 항목인 행사 날짜와 장소(startsOn, endsOn, venue)를 함께 복사했습니다. "
                    + "필요 없으면 삭제하고, 다른 항목이 필요하면 같은 자리에서 변경하세요: .claude/kasl/docs/recipes/post.md \"샘플에만 있는 항목\"";
            case ORDERED, PAGE -> null;
        };
    }

    /** 견본의 백엔드 {@code PublicPageProvider}가 맡는 주소의 패턴(프론트 {@code test/kasl.test.ts}의 {@code sitePatterns}에 적는다). */
    public List<String> sitePatterns() {
        return switch (this) {
            case POST -> List.of("/example-posts", "/example-posts/:id", "/example-posts/tags",
                    "/example-posts/tags/:tag");
            case ORDERED -> List.of("/example-ordered");
            case PAGE -> List.of("/example-page");
        };
    }

    /** 댓글 모듈({@code kasl-comment})이 있어야 하는 견본 파일의 이름. 사이트에 그 모듈이 없으면 복사하지 않는다. */
    public List<String> commentFiles() {
        return switch (this) {
            case POST -> List.of("ExamplePostComments.java", "ExamplePostCommentTest.java");
            case ORDERED, PAGE -> List.of();
        };
    }

    /** {@code --type}의 값으로 찾는다. 없으면 null. */
    public static @Nullable FeatureType of(String option) {
        for (FeatureType type : values()) {
            if (type.option.equals(option.toLowerCase(Locale.ROOT))) {
                return type;
            }
        }
        return null;
    }
}
