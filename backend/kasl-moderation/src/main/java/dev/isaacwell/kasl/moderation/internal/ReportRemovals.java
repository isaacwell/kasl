package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.files.StoredFileOperations;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.moderation.ReportTarget;
import dev.isaacwell.kasl.retention.RetentionHoldOperations;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 신고 삭제에 딸린 처리. 신고 삭제는 보류가 걸려 있어도 평소대로 지운다(영장·법원 명령, 법령상 보존 의무의 보류는 걸 때 사본을 떠 두었다). 불법촬영물등 신고의 글을 지울 때는 같은 이미지를 함께 격리하고
 * 그 글의 보류 사본에 열람 제한 표시를 켠다. 모든 메소드는 신고 처리의 트랜잭션 안에서, 글을 지우기 <b>전에</b> 불린다(글의 파일이 남아 있어야 같은 이미지를 찾는다).
 */
public final class ReportRemovals {

    private final Supplier<@Nullable RetentionHoldOperations> retentionHolds;

    private final Supplier<@Nullable StoredFileOperations> files;

    private final JdbcClient jdbcClient;

    /**
     * @param retentionHolds
     *            자동 삭제 보류. 없으면 사본 표시를 하지 않는다
     * @param files
     *            파일 서비스(같은 이미지의 함께 격리와 목록). 없으면 하지 않는다
     * @param jdbcClient
     *            DB
     */
    public ReportRemovals(Supplier<@Nullable RetentionHoldOperations> retentionHolds,
            Supplier<@Nullable StoredFileOperations> files,
            JdbcClient jdbcClient) {
        this.retentionHolds = retentionHolds;
        this.files = files;
        this.jdbcClient = jdbcClient;
    }

    /**
     * 신고로 지우기 전의 처리. 불법촬영물등 신고(접수 사유이거나 처리 중에 표시한 것)가 있는 글이면:
     * <ol>
     * <li>그 글의 이미지와 내용(SHA-256)이 같은 다른 글의 이미지를 함께 격리한다 ("사본은 사본"의 예외). 그 밖의 신고 삭제는 격리하지 않는다: 신고 처리 화면이 같은 이미지가 있는 글을
     * 보이고 관리자가 고른다.
     * <li>그 글의 보류 사본과, 같은 내용의 파일을 담은 다른 사본에 열람 제한 표시를 켠다.
     * </ol>
     *
     * @param reportId
     *            삭제를 정한 신고. 다시 적용이면 {@code null}
     * @return 함께 격리한 파일
     */
    public List<StoredFile> beforeRemove(ReportTarget target, long targetId, @Nullable Long reportId) {
        if (!illegal(target.type(), targetId)) {
            return List.of();
        }
        StoredFileOperations found = files.get();
        Owner owner = target.fileOwner(targetId);
        Set<String> sha256s = new LinkedHashSet<>();
        if (found != null) {
            found.links(owner)
                    .forEach(link -> sha256s.add(link.file()
                            .sha256()));
        }
        RetentionHoldOperations holds = retentionHolds.get();
        if (holds != null) {
            holds.restrictSnapshots(target.type(), targetId, sha256s);
        }
        return found == null ? List.of() : found.quarantineSameImages(owner, reportId);
    }

    /**
     * 그 글의 이미지와 내용(SHA-256)이 같은 이미지를 쓰는 다른 글. 신고 처리 화면의 "같은 이미지가 다른 글 N곳"에 쓴다.
     */
    public List<Owner> sameImageOwners(Owner owner) {
        StoredFileOperations found = files.get();
        return found == null ? List.of() : found.ownersOfSameImages(owner);
    }

    private boolean illegal(String targetType, long targetId) {
        return Boolean.TRUE.equals(jdbcClient.sql("""
                SELECT EXISTS (SELECT 1 FROM kasl.report
                                WHERE target_type = :type AND target_id = :targetId AND illegal)
                """)
                .param("type", targetType)
                .param("targetId", targetId)
                .query((result, rowNumber) -> result.getBoolean(1))
                .single());
    }
}
