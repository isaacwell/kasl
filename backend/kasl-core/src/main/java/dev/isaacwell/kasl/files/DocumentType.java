package dev.isaacwell.kasl.files;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * 문서 첨부로 받을 수 있는 형식. 확장자와 내용을 모두 검사해 정한다.
 */
public enum DocumentType {

    PDF("application/pdf"),

    HWP("application/x-hwp"),

    HWPX("application/hwp+zip"),

    DOC("application/msword"),

    DOCX("application/vnd.openxmlformats-officedocument.wordprocessingml.document"),

    XLS("application/vnd.ms-excel"),

    XLSX("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),

    PPT("application/vnd.ms-powerpoint"),

    PPTX("application/vnd.openxmlformats-officedocument.presentationml.presentation"),

    TXT("text/plain"),

    /**
     * 압축 파일. 압축 안의 문서는 앱의 매크로 확인을 거치지 않으므로 기본으로 받지 않는다. 사이트 전체에서 허용하거나({@code kasl.files.allow-zip}) 한 자리에서만
     * 허용한다({@link DocumentRule}).
     */
    ZIP("application/zip");

    /** 설정하지 않아도 받는 형식: ZIP을 뺀 전부. */
    public static final Set<DocumentType> DEFAULTS = Collections.unmodifiableSet(EnumSet.complementOf(EnumSet.of(ZIP)));

    private final String contentType;

    DocumentType(String contentType) {
        this.contentType = contentType;
    }

    /** 확장자(소문자, 점 없음). */
    public String extension() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** 내려줄 때의 내용 형식. 저장한 파일의 {@link StoredFile#contentType()}과 같다. */
    public String contentType() {
        return contentType;
    }

    /** 확장자(소문자)의 형식. */
    public static Optional<DocumentType> ofExtension(String extension) {
        return Arrays.stream(values())
                .filter(type -> type.extension()
                        .equals(extension))
                .findFirst();
    }
}
