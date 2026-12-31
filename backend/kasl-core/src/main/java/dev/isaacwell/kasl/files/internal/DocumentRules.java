package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.files.DocumentRule;
import dev.isaacwell.kasl.files.DocumentType;
import dev.isaacwell.kasl.files.FileKind;
import dev.isaacwell.kasl.files.FileOwnerTypes;
import dev.isaacwell.kasl.files.StoredFile;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.util.unit.DataSize;

/**
 * 등록된 문서 규칙({@link DocumentRule} 빈)과 사이트 전체의 설정을 합쳐 자리마다 받을 형식과 크기를 정한다.
 */
public final class DocumentRules {

    private final Map<Place, Limits> rules = new LinkedHashMap<>();

    private final Limits defaults;

    /**
     * 자리 하나.
     *
     * @param ownerType
     *            글의 종류
     * @param role
     *            글 안에서의 자리
     */
    public record Place(String ownerType, String role) {
    }

    /**
     * 받을 형식과 크기 한도.
     *
     * @param types
     *            받을 형식
     * @param maxBytes
     *            크기 한도(바이트)
     * @param ruled
     *            자리의 규칙인지. 거짓이면 사이트 전체의 설정이다
     */
    public record Limits(Set<DocumentType> types, long maxBytes, boolean ruled) {

        /** 안내 문구에 넣는 형식의 이름(예: {@code PDF, ZIP}). */
        public String typeNames() {
            return types.stream()
                    .map(DocumentType::name)
                    .collect(Collectors.joining(", "));
        }

        /** 안내 문구에 넣는 크기(예: {@code 10MB}). */
        public String maxSize() {
            DataSize size = DataSize.ofBytes(maxBytes);
            if (DataSize.ofMegabytes(size.toMegabytes())
                    .equals(size)) {
                return size.toMegabytes() + "MB";
            }
            return DataSize.ofKilobytes(size.toKilobytes())
                    .equals(size) ? size.toKilobytes() + "KB" : maxBytes + "B";
        }
    }

    /**
     * @param registered
     *            등록된 규칙
     * @param ownerTypes
     *            등록된 소유자 종류
     * @param documentMaxBytes
     *            사이트 전체의 크기 한도
     * @param allowZip
     *            사이트 전체에서 ZIP을 받는지
     * @throws IllegalStateException
     *             같은 자리의 규칙이 둘이거나, 소유자 종류를 등록하지 않았거나, 크기 한도가 사이트 전체의 한도를 넘을 때. 앱이 시작하지 않는다
     */
    public DocumentRules(List<DocumentRule> registered, FileOwnerTypes ownerTypes, long documentMaxBytes,
            boolean allowZip) {
        this.defaults = new Limits(allowZip ? Set.of(DocumentType.values()) : DocumentType.DEFAULTS, documentMaxBytes,
                false);
        for (DocumentRule rule : registered) {
            String name = rule.ownerType() + ", " + rule.role();
            if (ownerTypes.find(rule.ownerType())
                    .isEmpty()) {
                throw new IllegalStateException(
                        "문서 규칙(DocumentRule)의 글 종류를 등록하지 않았습니다(FileOwnerType 빈을 등록하세요): " + name);
            }
            DataSize maxSize = rule.maxSize();
            if (maxSize != null && maxSize.toBytes() > documentMaxBytes) {
                throw new IllegalStateException("문서 규칙(DocumentRule)의 크기 한도가 kasl.files.document-max-size("
                        + documentMaxBytes + "바이트)를 넘습니다: " + name + ", " + maxSize.toBytes() + "바이트");
            }
            Limits limits = new Limits(rule.types(), maxSize == null ? documentMaxBytes : maxSize.toBytes(), true);
            if (rules.putIfAbsent(new Place(rule.ownerType(), rule.role()), limits) != null) {
                throw new IllegalStateException("같은 자리의 문서 규칙(DocumentRule)이 두 번 등록되었습니다: " + name);
            }
        }
    }

    /** 사이트 전체의 설정. */
    public Limits defaults() {
        return defaults;
    }

    /** 등록된 규칙 전부. */
    public Map<Place, Limits> all() {
        return Map.copyOf(rules);
    }

    /** 자리의 규칙. 등록하지 않은 자리면 빈 값이다. */
    public Optional<Limits> find(String ownerType, String role) {
        return Optional.ofNullable(rules.get(new Place(ownerType, role)));
    }

    /**
     * 새로 연결하는 파일이 그 자리의 규칙에 맞는지 확인한다. 규칙이 없는 자리에는 ZIP만 다시 본다: 다른 자리의 규칙으로 올린 ZIP이 일반 첨부가 되지 않게 한다.
     *
     * @throws InvalidInputException
     *             맞지 않을 때
     */
    public void requireLinkable(String ownerType, String role, StoredFile file) {
        Limits limits = rules.getOrDefault(new Place(ownerType, role), defaults);
        if (!limits.ruled() && (file.kind() != FileKind.DOCUMENT || !DocumentType.ZIP.contentType()
                .equals(file.contentType()))) {
            return;
        }
        if (limits.types()
                .stream()
                .noneMatch(type -> type.contentType()
                        .equals(file.contentType()))) {
            throw InvalidInputException.of("fileIds", "kasl.files.error.type-not-allowed-here", limits.typeNames());
        }
        if (file.sizeBytes() > limits.maxBytes()) {
            throw InvalidInputException.of("fileIds", "kasl.files.error.too-large-here", limits.maxSize());
        }
    }
}
