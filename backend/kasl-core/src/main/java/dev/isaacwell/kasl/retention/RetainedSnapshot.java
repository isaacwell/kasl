package dev.isaacwell.kasl.retention;

import dev.isaacwell.kasl.core.ModuleApi;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 보류를 걸 때 뜬 사본 하나의 요약 ({@code kasl_retained.hold_snapshot}). 내용(칸, 파일)은 담지 않는다: 내용은
 * {@link RetentionHoldOperations#openSnapshot}으로 열고, 열 때마다 감사 로그에 남는다.
 *
 * @param id
 *            사본의 id
 * @param holdId
 *            보류의 id
 * @param targetType
 *            대상의 종류
 * @param targetId
 *            대상의 id
 * @param via
 *            대상에 직접 건 보류로 떴는지, 회원 보류가 함께 떴는지
 * @param memberId
 *            쓴 회원. 회원이 쓴 것이 아니면 {@code null}
 * @param writtenAt
 *            쓴 시각. 모르면 {@code null}
 * @param fieldCount
 *            칸 수
 * @param fileCount
 *            파일 수
 * @param fileBytes
 *            파일 크기의 합
 * @param restricted
 *            열람을 좁힌 사본인지(불법촬영물 등 신고로 지운 대상)
 * @param capturedAt
 *            뜬 시각
 */
@ModuleApi
public record RetainedSnapshot(long id, long holdId, String targetType, long targetId, Via via,
        @Nullable Long memberId, @Nullable Instant writtenAt, int fieldCount, int fileCount, long fileBytes,
        boolean restricted, Instant capturedAt) {

    /** 사본을 뜬 길. */
    public enum Via {
        /** 대상에 직접 건 보류. */
        DIRECT,
        /** 그 대상을 쓴 회원에 건 보류(회원이 보류 기간에 쓴 것). */
        MEMBER
    }

    /**
     * 사본에 복사한 파일 하나(암호문의 이름과 키는 담지 않는다).
     *
     * @param id
     *            사본 파일의 id
     * @param fileId
     *            원본 파일의 공개 id(원본은 이미 지워졌을 수 있다)
     * @param originalName
     *            원래 파일 이름
     * @param contentType
     *            형식
     * @param sizeBytes
     *            크기
     * @param sha256
     *            원본의 SHA-256(16진수)
     */
    public record File(long id, String fileId, String originalName, String contentType, long sizeBytes,
            String sha256) {
    }

    /**
     * 연 사본.
     *
     * @param snapshot
     *            요약
     * @param fields
     *            칸
     * @param files
     *            파일
     */
    public record Content(RetainedSnapshot snapshot, List<RetainedField> fields, List<File> files) {

        /**
         * 목록을 바뀌지 않게 복사한다.
         */
        public Content {
            fields = List.copyOf(fields);
            files = List.copyOf(files);
        }
    }
}
