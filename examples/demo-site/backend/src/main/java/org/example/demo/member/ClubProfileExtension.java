package org.example.demo.member;

import dev.isaacwell.kasl.member.MemberExtension;
import dev.isaacwell.kasl.member.MemberField;
import dev.isaacwell.kasl.member.MemberFieldClass;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * 회원 부가 정보의 견본: 동호회 활동 정보. 가입할 때 적거나 비워 둘 수 있고 내 정보에서 고친다. 입력란의 모양은 항목의 타입이 정한다.
 *
 * <p>
 * 회원 본인이 적는 값이라 동호회의 등급처럼 관리자가 정하는 것은 여기에 두지 않는다.
 */
@Component
public class ClubProfileExtension implements MemberExtension<ClubProfileExtension.ClubProfile> {

    /** 값을 담은 테이블. */
    static final String TABLE = "site.club_profile";

    private final JdbcClient jdbcClient;

    ClubProfileExtension(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 활동 지역. 화면의 이름은 {@code site.member.club.region.<상수>}에 있다. */
    public enum ClubRegion {
        CAPITAL, CENTRAL, SOUTH, ONLINE
    }

    /**
     * 동호회 활동 정보.
     *
     * @param region
     *            활동 지역
     * @param term
     *            가입한 기수
     * @param intro
     *            소개
     */
    public record ClubProfile(
            @MemberField(value = MemberFieldClass.GENERAL, label = "site.member.club.region") @Nullable ClubRegion region,
            @MemberField(value = MemberFieldClass.GENERAL, label = "site.member.club.term") @Nullable @Min(1) @Max(99) Integer term,
            @MemberField(value = MemberFieldClass.GENERAL, label = "site.member.club.intro", multiline = true) @Nullable @Size(max = 300) String intro) {
    }

    @Override
    public String key() {
        return "club";
    }

    @Override
    public Class<ClubProfile> type() {
        return ClubProfile.class;
    }

    @Override
    public @Nullable ClubProfile find(long memberId) {
        return jdbcClient.sql("SELECT region, term, intro FROM site.club_profile WHERE member_id = :member")
                .param("member", memberId)
                .query((result, rowNumber) -> {
                    String region = result.getString("region");
                    // 모르는 이름이면 예외가 난다. null로 바꾸면 회원이 다른 항목을 저장할 때 남아 있던 값이 지워진다
                    return new ClubProfile(region == null ? null : ClubRegion.valueOf(region), result.getObject(
                            "term", Integer.class), result.getString("intro"));
                })
                .optional()
                .orElse(null);
    }

    @Override
    public void save(long memberId, ClubProfile value) {
        ClubRegion region = value.region();
        jdbcClient.sql("""
                INSERT INTO site.club_profile (member_id, region, term, intro)
                VALUES (:member, :region, :term, :intro)
                ON CONFLICT (member_id) DO UPDATE
                   SET region = EXCLUDED.region, term = EXCLUDED.term, intro = EXCLUDED.intro
                """)
                .param("member", memberId)
                .param("region", region == null ? null : region.name())
                .param("term", value.term())
                .param("intro", value.intro())
                .update();
    }

    @Override
    public void delete(long memberId) {
        jdbcClient.sql("DELETE FROM site.club_profile WHERE member_id = :member")
                .param("member", memberId)
                .update();
    }
}
