package dev.isaacwell.kasl.files;

import java.util.regex.Pattern;

/**
 * 파일을 쓰는 쪽(글 한 건). 사이트 테이블은 파일을 직접 참조하지 않고 이 값으로 연결한다.
 *
 * <pre>
 * files.link(Owner.of("notice", notice.getId()), "attachment", fileIds);
 * </pre>
 *
 * @param type
 *            소유자의 종류(예: {@code notice}). {@link FileOwnerType} 빈으로 등록한 값이어야 한다
 * @param id
 *            그 종류 안의 id
 */
public record Owner(String type, long id) {

    private static final Pattern TYPE = Pattern.compile("[a-z][a-z0-9-]{0,49}");

    /**
     * 종류의 모양을 검증한다.
     */
    public Owner {
        if (!TYPE.matcher(type)
                .matches()) {
            throw new IllegalArgumentException("소유자 종류는 소문자로 시작하고 소문자, 숫자, 붙임표만 사용할 수 있습니다: " + type);
        }
    }

    /**
     * 소유자 값을 만든다.
     */
    public static Owner of(String type, long id) {
        return new Owner(type, id);
    }

    /**
     * {@code notice#12} 모양의 글자.
     */
    @Override
    public String toString() {
        return type + "#" + id;
    }
}
