package dev.isaacwell.kasl.publishing;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 등록된 콘텐츠 종류({@link ContentType} 빈) 전부.
 */
public final class ContentTypes {

    private final Map<String, ContentType<?>> byType = new LinkedHashMap<>();

    /**
     * @throws IllegalStateException
     *             같은 이름이나 같은 엔티티가 두 번 등록됐을 때
     */
    public ContentTypes(List<ContentType<?>> registered) {
        for (ContentType<?> type : registered) {
            if (byType.putIfAbsent(type.type(), type) != null) {
                throw new IllegalStateException("콘텐츠 종류가 두 번 등록됐습니다: " + type.type());
            }
        }
        long classes = registered.stream()
                .map(ContentType::entityClass)
                .distinct()
                .count();
        if (classes != registered.size()) {
            throw new IllegalStateException("한 엔티티가 콘텐츠 종류 둘에 등록됐습니다");
        }
    }

    /**
     * 등록된 종류 전부(등록한 순서).
     */
    public List<ContentType<?>> all() {
        return List.copyOf(byType.values());
    }

    /**
     * 이름으로 찾는다.
     */
    public Optional<ContentType<?>> find(String type) {
        return Optional.ofNullable(byType.get(type));
    }

    /**
     * 엔티티의 종류를 찾는다.
     *
     * @throws IllegalArgumentException
     *             등록하지 않은 엔티티일 때
     */
    public ContentType<?> require(Object entity) {
        for (ContentType<?> type : byType.values()) {
            if (type.entityClass()
                    .isInstance(entity)) {
                return type;
            }
        }
        throw new IllegalArgumentException("등록하지 않은 콘텐츠 종류입니다(ContentType 빈을 등록하세요): " + entity.getClass()
                .getName());
    }
}
