package dev.isaacwell.kasl.files;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 저장된 파일 한 개 ({@code kasl.file}).
 *
 * @param id
 *            밖으로 내보내는 파일 id. 추측할 수 없는 값이고(저장 경로의 uuid) 에디터의 {@code data-kasl-file}에도 이 값이 들어간다
 * @param kind
 *            종류
 * @param storageKey
 *            저장 경로({@code yyyy/mm/{uuid}/이름}). 도메인이 없다. 주소는 {@link MediaUrls}가 만든다
 * @param originalName
 *            올릴 때의 파일 이름. 문서를 내려받을 때의 이름으로만 쓰고 경로에는 쓰지 않는다
 * @param contentType
 *            서버가 형식 검사로 정한 내용 형식. 올린 쪽이 보낸 값이 아니다
 * @param sizeBytes
 *            크기(바이트)
 * @param sha256
 *            내용의 SHA-256(16진수)
 * @param width
 *            이미지의 가로(px). 문서는 {@code null}
 * @param height
 *            이미지의 세로(px). 문서는 {@code null}
 * @param defaultAlt
 *            올릴 때 적은 기본 설명. 새 연결의 초깃값으로만 쓴다
 * @param visibility
 *            공개 상태. 연결에서 계산한 값이다
 * @param quarantinedAt
 *            악성프로그램 탐지로 격리한 시각. 격리 중이 아니면 {@code null}
 * @param uploadedBy
 *            올린 관리자의 id. 회원이 올렸으면 {@code null}
 * @param createdAt
 *            올린 시각
 */
public record StoredFile(String id, FileKind kind, String storageKey, String originalName, String contentType,
        long sizeBytes, String sha256, @Nullable Integer width, @Nullable Integer height, @Nullable String defaultAlt,
        FileVisibility visibility, @Nullable Instant quarantinedAt, @Nullable Long uploadedBy, Instant createdAt) {

    /**
     * 격리 중인지.
     */
    public boolean quarantined() {
        return quarantinedAt != null;
    }
}
