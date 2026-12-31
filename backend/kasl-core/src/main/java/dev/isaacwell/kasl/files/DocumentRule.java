package dev.isaacwell.kasl.files;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.util.unit.DataSize;

/**
 * 문서 첨부를 받는 자리 하나의 규칙: 받을 형식과 크기 한도. 기능이 빈으로 등록한다. 등록하지 않은 자리는 사이트 전체의 설정({@code kasl.files.allow-zip},
 * {@code kasl.files.document-max-size})을 따른다.
 *
 * <pre>
 * &#64;Bean
 * DocumentRule sampleBundles() {
 *     return DocumentRule.of("club-room", "bundle", Set.of(DocumentType.ZIP))
 *             .withMaxSize(DataSize.ofMegabytes(10));
 * }
 * </pre>
 *
 * <p>
 * 규칙은 두 번 본다. 올릴 때는 화면이 보낸 자리의 규칙과 그 메뉴의 권한을 확인하고, 글에 연결할 때({@link StoredFiles#link})는 연결하는 자리의 규칙을 다시 확인한다. 그래서 이 자리에
 * 올린 ZIP을 ZIP을 받지 않는 다른 자리에 연결할 수 없다. 같은 종류의 글이 이미 이 자리에 사용하는 파일은 다시 보지 않는다: 규칙을 나중에 좁혀도 글을 저장하고 번역 글을 만들 수 있다.
 *
 * @param ownerType
 *            글의 종류({@link FileOwnerType#type()})
 * @param role
 *            글 안에서의 자리({@link StoredFiles#link}의 {@code role})
 * @param types
 *            받을 형식. ZIP은 사이트 전체에서 받지 않아도 여기에 넣을 수 있다
 * @param maxSize
 *            크기 한도. {@code kasl.files.document-max-size}를 넘을 수 없다(넘으면 앱이 시작하지 않는다). {@code null}이면 그 값과 같다
 */
public record DocumentRule(String ownerType, String role, Set<DocumentType> types, @Nullable DataSize maxSize) {

    private static final Pattern ROLE = Pattern.compile("[a-z][a-z0-9-]{0,49}");

    /**
     * 값을 검증한다.
     *
     * @throws IllegalArgumentException
     *             이름의 형식이 맞지 않거나, 받을 형식이 없거나, 크기 한도가 0 이하일 때. 앱이 시작하지 않는다
     */
    public DocumentRule {
        // 종류 이름의 형식은 Owner가 검사한다.
        Owner.of(ownerType, 0);
        if (!ROLE.matcher(role)
                .matches()) {
            throw new IllegalArgumentException(
                    "문서 규칙(DocumentRule)의 자리 이름은 소문자로 시작하고 소문자, 숫자, 붙임표만 사용할 수 있습니다: " + role);
        }
        if (types.isEmpty()) {
            throw new IllegalArgumentException(
                    "문서 규칙(DocumentRule)에는 받을 형식이 하나 이상 있어야 합니다: " + ownerType + ", " + role);
        }
        // 안내 문구에 늘 같은 순서로 나오게 한다
        types = Collections.unmodifiableSet(EnumSet.copyOf(types));
        if (maxSize != null && maxSize.toBytes() <= 0) {
            throw new IllegalArgumentException(
                    "문서 규칙(DocumentRule)의 크기 한도는 0보다 커야 합니다: " + ownerType + ", " + role);
        }
    }

    /**
     * 받을 형식을 정한 규칙. 형식은 그대로 두고 크기만 줄이려면 {@link DocumentType#DEFAULTS}를 넣는다.
     */
    public static DocumentRule of(String ownerType, String role, Set<DocumentType> types) {
        return new DocumentRule(ownerType, role, types, null);
    }

    /**
     * 크기 한도를 정한다.
     */
    public DocumentRule withMaxSize(DataSize maxSize) {
        return new DocumentRule(ownerType, role, types, maxSize);
    }
}
