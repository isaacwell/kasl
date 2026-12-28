package dev.isaacwell.kasl.retention;

import dev.isaacwell.kasl.files.FileLink;
import dev.isaacwell.kasl.files.StoredFile;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 보류를 거는 순간의 대상 내용. {@link HoldSnapshotSource#snapshot}이 돌려주고 코어가 보존 스키마({@code kasl_retained})에 둔다.
 *
 * <p>
 * <b>지금 저장된 그대로</b>를 담는다: 공개 여부와 상관없이(휴지통, 신고로 잠근 내용, 임시조치로 가린 내용도) 저장돼 있으면 넣는다. 그 대상에 붙어 자동으로 지워지던 값(작성자 IP 해시, 비회원
 * 닉네임·통지용 이메일, 신고인 연락처 등)도 넣는다. 로그인에 쓰는 인증 정보(비밀번호 해시, 세션, 토큰, 패스키, 확인 코드)는 넣지 않는다.
 *
 * @param fields
 *            칸(이름의 메시지 키와 글자 값)
 * @param files
 *            함께 뜰 첨부 파일. 코어가 원본을 건드리지 않고 암호화해 복사한다(원본만, 이미지의 크기별 사본은 뜨지 않는다)
 * @param authorMemberId
 *            쓴 회원. 회원이 쓴 것이 아니면 {@code null}
 * @param writtenAt
 *            쓴 시각. 모르면 {@code null}
 */
public record HoldSnapshot(List<RetainedField> fields, List<FileRef> files, @Nullable Long authorMemberId,
        @Nullable Instant writtenAt) {

    /**
     * 목록을 바뀌지 않게 복사한다.
     */
    public HoldSnapshot {
        fields = List.copyOf(fields);
        files = List.copyOf(files);
    }

    /**
     * 파일 없는 사본.
     */
    public static HoldSnapshot of(List<RetainedField> fields, @Nullable Long authorMemberId,
            @Nullable Instant writtenAt) {
        return new HoldSnapshot(fields, List.of(), authorMemberId, writtenAt);
    }

    /**
     * 함께 뜰 코어 파일 하나.
     *
     * @param fileId
     *            파일의 공개 id({@link StoredFile#id()})
     */
    public record FileRef(String fileId) {

        /**
         * 저장된 파일.
         */
        public static FileRef of(StoredFile file) {
            return new FileRef(file.id());
        }

        /**
         * 글에 연결된 파일들({@code StoredFiles.links(owner)}). 같은 파일이 여러 역할로 이어져 있어도 한 번만 넣는다.
         */
        public static List<FileRef> allOf(List<FileLink> links) {
            return links.stream()
                    .map(link -> new FileRef(link.file()
                            .id()))
                    .distinct()
                    .toList();
        }
    }
}
