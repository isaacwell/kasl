package dev.isaacwell.kasl.files;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 등록된 파일 소유자 종류({@link FileOwnerType} 빈)를 모은 것.
 */
@ModuleApi
public final class FileOwnerTypes {

    private final Map<String, FileOwnerType> types = new LinkedHashMap<>();

    /**
     * @param registered
     *            등록된 소유자 종류
     * @throws IllegalStateException
     *             같은 종류가 두 번 등록됐을 때. 앱이 시작하지 않는다
     */
    public FileOwnerTypes(List<FileOwnerType> registered) {
        for (FileOwnerType type : registered) {
            // 종류 이름의 형식은 Owner가 검사한다.
            Owner.of(type.type(), 0);
            if (types.putIfAbsent(type.type(), type) != null) {
                throw new IllegalStateException("파일 소유자 종류가 두 번 등록됐습니다: " + type.type());
            }
        }
    }

    /** 등록된 종류 전부(등록한 순서). */
    public List<FileOwnerType> all() {
        return List.copyOf(types.values());
    }

    /**
     * 등록된 종류를 찾는다.
     */
    public Optional<FileOwnerType> find(String type) {
        return Optional.ofNullable(types.get(type));
    }

    /**
     * 등록된 종류인지 확인한다.
     *
     * @throws IllegalArgumentException
     *             등록하지 않은 종류일 때. 기능이 {@link FileOwnerType} 빈을 빠뜨린 것이다
     */
    public FileOwnerType require(String type) {
        FileOwnerType found = types.get(type);
        if (found == null) {
            throw new IllegalArgumentException("등록하지 않은 파일 소유자 종류입니다(FileOwnerType 빈을 등록하세요): " + type);
        }
        return found;
    }
}
