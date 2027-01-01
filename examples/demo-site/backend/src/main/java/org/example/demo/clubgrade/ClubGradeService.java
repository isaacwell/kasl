package org.example.demo.clubgrade;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.member.MemberFeature;
import dev.isaacwell.kasl.member.MemberLookup;
import java.util.List;
import org.example.demo.clubgrade.ClubGradeDtos.ClubGradeRequest;
import org.example.demo.clubgrade.ClubGradeDtos.ClubGradeView;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 동호회 등급의 조회와 변경.
 *
 * <p>
 * 회원 본인이 적는 부가 정보({@code MemberExtension})가 아니라 따로 둔 테이블에 저장한다. 부가 정보는 회원이 내 정보에서 언제든 수정하므로 관리자가 정하는 값을 둘 수 없다.
 */
@Service
public class ClubGradeService {

    /** 등급을 저장하는 테이블. */
    static final String TABLE = "site.club_grade";

    private final JdbcClient jdbcClient;

    private final MemberLookup members;

    private final AuditLog auditLog;

    ClubGradeService(JdbcClient jdbcClient, MemberLookup members, AuditLog auditLog) {
        this.jdbcClient = jdbcClient;
        this.members = members;
        this.auditLog = auditLog;
    }

    /**
     * 회원의 등급.
     *
     * @throws NotFoundException
     *             없거나 탈퇴한 회원
     */
    @Transactional(readOnly = true)
    public ClubGradeView get(long memberId) {
        requireMember(memberId);
        return jdbcClient.sql("SELECT grade, version FROM site.club_grade WHERE member_id = :member")
                .param("member", memberId)
                .query((result, rowNumber) -> {
                    String grade = result.getString("grade");
                    return new ClubGradeView(memberId, grade == null ? null : ClubGrade.valueOf(grade), result.getLong(
                            "version"));
                })
                .optional()
                .orElseGet(() -> new ClubGradeView(memberId, null, 0));
    }

    /**
     * 등급을 정한다.
     *
     * @throws ConflictException
     *             화면이 읽은 뒤에 다른 관리자가 먼저 정했을 때
     */
    @Transactional
    public ClubGradeView update(long memberId, ClubGradeRequest request) {
        ClubGradeView before = get(memberId);
        // 정한 적이 없는 회원은 두 관리자가 함께 저장해도 뒤의 것이 버전 0과 맞지 않아 저장되지 않는다
        int saved = jdbcClient.sql("""
                INSERT INTO site.club_grade (member_id, grade, version) VALUES (:member, :grade, 1)
                ON CONFLICT (member_id) DO UPDATE
                   SET grade = EXCLUDED.grade, version = club_grade.version + 1
                 WHERE club_grade.version = :version
                """)
                .param("member", memberId)
                .param("grade", nameOf(request.grade()))
                .param("version", request.version())
                .update();
        if (saved == 0) {
            throw new ConflictException();
        }
        auditLog.record(AuditEntry.builder(ClubGradeAction.UPDATE)
                .target(MemberFeature.MEMBER_TYPE, memberId)
                .subjectRef(MemberFeature.subjectRef(memberId))
                .detail("before", nameOf(before.grade()))
                .detail("after", nameOf(request.grade()))
                .build());
        return get(memberId);
    }

    private void requireMember(long memberId) {
        if (members.nicknames(List.of(memberId))
                .isEmpty()) {
            throw new NotFoundException();
        }
    }

    private static @Nullable String nameOf(@Nullable ClubGrade grade) {
        return grade == null ? null : grade.name();
    }
}
