package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.files.FileCopyGuard;
import dev.isaacwell.kasl.files.Owner;
import java.util.Collection;
import java.util.Set;
import java.util.function.BiFunction;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 신고가 걸린 글의 이미지로는 사본을 만들지 않는다 ({@code ImageCopies}). 이미지가 연결된 글 가운데 처리 중인 신고(접수·차단)나 불법촬영물등 신고(접수 사유이거나 처리 중에 표시한 것)가
 * 있는 글이 하나라도 있으면 막는다. 처리가 끝난 불법촬영물등 신고도 막는다(삭제를 마치기 전에 남은 이미지가 퍼지지 않게).
 *
 * <p>
 * 신고 대상과 파일 소유자는 {@code ReportTarget.fileOwner}로 잇는다(기본은 같은 종류·id). 그래서 해당하는 신고의 대상을 모두 파일 소유자로 바꿔 맞춰 본다.
 */
public final class ReportFileCopyGuard implements FileCopyGuard {

    private final JdbcClient jdbcClient;

    private final BiFunction<String, Long, Owner> fileOwner;

    /**
     * @param jdbcClient
     *            DB
     * @param fileOwner
     *            신고 대상(종류, id)의 파일 소유자({@code Reports.fileOwner})
     */
    public ReportFileCopyGuard(JdbcClient jdbcClient, BiFunction<String, Long, Owner> fileOwner) {
        this.jdbcClient = jdbcClient;
        this.fileOwner = fileOwner;
    }

    @Override
    public boolean blocksCopy(Collection<Owner> owners) {
        if (owners.isEmpty()) {
            return false;
        }
        Set<Owner> wanted = Set.copyOf(owners);
        return jdbcClient.sql("""
                SELECT DISTINCT target_type, target_id FROM kasl.report
                 WHERE status IN ('OPEN', 'BLOCKED') OR illegal
                """)
                .query((result, rowNumber) -> fileOwner.apply(result.getString(1), result.getLong(2)))
                .list()
                .stream()
                .anyMatch(wanted::contains);
    }
}
