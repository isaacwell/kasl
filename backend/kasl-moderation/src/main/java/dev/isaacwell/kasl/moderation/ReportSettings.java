package dev.isaacwell.kasl.moderation;

import dev.isaacwell.kasl.moderation.internal.ReportObjections;
import dev.isaacwell.kasl.moderation.internal.ReportObjectionChannel;
import dev.isaacwell.kasl.moderation.internal.Reports.AutoBlockLimits;
import dev.isaacwell.kasl.settings.SettingAccess;
import dev.isaacwell.kasl.settings.SettingForm;
import dev.isaacwell.kasl.settings.SettingGroup;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.SettingTypes;
import dev.isaacwell.kasl.settings.Settings;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 신고 기능의 사이트 설정.
 */
final class ReportSettings {

    /** 설정 화면의 그룹: 신고 처리. 저작권·기관 요청 옆에 둔다. */
    public static final SettingGroup GROUP = new SettingGroup("report", "kasl.settings.group.report", 349);

    /**
     * 신고 목록에 막은(임시조치·차단한) 글의 제목을 보일지. 기본은 숨긴다: 막은 까닭이 권리침해라면 제목 자체가 피해(명예훼손, 사생활)일 수 있고, 신고 처리 메뉴를 볼 수 있는 사람이 모두 그 글을 볼
     * 필요는 없다. 보이면 목록에서 어떤 글인지 바로 알아 처리가 빨라진다. 불법촬영물 등으로 신고된 글의 제목은 이 설정과 관계없이 언제나 숨긴다. 최고관리자가 사유와 함께 바꾼다.
     */
    public static final SettingKey<Boolean> SHOW_BLOCKED_TITLES = SettingKey
            .builder("kasl.report.show-blocked-titles", SettingTypes.BOOLEAN, false)
            .group(GROUP)
            .access(SettingAccess.superAdmin())
            .requiresReason()
            .build();

    /** 불법촬영물 등 신고로 접수하는 즉시 막는 글의 수의 상한을 한 번에 바꾸는 폼. 법에서 온 값이 아니다({@link AutoBlockLimits}). */
    public static final SettingForm AUTO_BLOCK_FORM = SettingForm.of("report-auto-block",
            "kasl.settings.form.report-auto-block.title")
            .withHelp("kasl.settings.form.report-auto-block.help");

    /** 회원 한 명의 신고로 하루에 막는 글의 수. 정식 신고서를 받아 막는 수는 같은 값으로 따로 센다. */
    public static final SettingKey<Long> MEMBER_AUTO_BLOCK_PER_DAY = limit("kasl.report.auto-block.member-per-day",
            10, 100);

    /** 비회원 신고인 하나(IPv4 주소, IPv6 /64)의 신고로 하루에 막는 글의 수. 정식 신고서를 받아 막는 수는 같은 값으로 따로 센다. */
    public static final SettingKey<Long> GUEST_AUTO_BLOCK_PER_REPORTER_DAY = limit(
            "kasl.report.auto-block.guest-per-reporter-day", 3, 100);

    /** 사이트 전체에서 비회원의 신고(정식 신고서를 받아 막는 것 포함)로 한 시간에 막는 글의 수. */
    public static final SettingKey<Long> GUEST_AUTO_BLOCK_PER_SITE_HOUR = limit(
            "kasl.report.auto-block.guest-per-site-hour", 10, 1_000);

    /**
     * 신고 대상이 정한 묶음({@link ReportTarget#autoBlockGroup}) 하나에서 비회원의 신고로 한 시간에 막는 글의 수. 묶음을 정하지 않은 종류에는 적용하지 않는다. 사이트 전체의
     * 상한보다 작아야 한 묶음에 대한 신고가 전체의 상한을 소진하지 못한다.
     */
    public static final SettingKey<Long> GUEST_AUTO_BLOCK_PER_GROUP_HOUR = limit(
            "kasl.report.auto-block.guest-per-group-hour", 3, 1_000);

    /**
     * 조치에 대한 게시자의 의견을 받는 방법. 기본은 문의처다: 의견 제출 화면은 사이트가 라우트를 추가해야 생긴다. 날수와 함께 검사해야 해서 전용 폼에서만 변경한다.
     */
    public static final SettingKey<ReportObjectionChannel> OBJECTION_CHANNEL = SettingKey
            .builder("kasl.report.objection.channel", SettingTypes.enumOf(ReportObjectionChannel.class),
                    ReportObjectionChannel.CONTACT)
            .group(GROUP)
            .access(SettingAccess.superAdmin())
            .requiresReason()
            .readOnly()
            .build();

    /** 삭제를 알린 날부터 의견을 받는 날수. 0은 아직 정하지 않은 것이다: 법이 기간을 정하지 않아 기본값을 두지 않고 의견 제출 화면을 선택할 때 정하게 한다. */
    public static final SettingKey<Long> OBJECTION_REMOVAL_DAYS = SettingKey
            .builder("kasl.report.objection.removal-days", SettingTypes.LONG, 0L)
            .group(GROUP)
            .access(SettingAccess.superAdmin())
            .requiresReason()
            .readOnly()
            .build();

    private ReportSettings() {
    }

    /**
     * 등록하는 키 전부.
     */
    public static List<SettingKey<?>> all() {
        return List.of(SHOW_BLOCKED_TITLES, MEMBER_AUTO_BLOCK_PER_DAY, GUEST_AUTO_BLOCK_PER_REPORTER_DAY,
                GUEST_AUTO_BLOCK_PER_GROUP_HOUR, GUEST_AUTO_BLOCK_PER_SITE_HOUR, OBJECTION_CHANNEL,
                OBJECTION_REMOVAL_DAYS);
    }

    /**
     * 지금 적용할 상한.
     *
     * @param settings
     *            설정 저장소. 없는 실행 모드면 {@code null}이고 기본값을 쓴다
     */
    static AutoBlockLimits autoBlockLimits(@Nullable Settings settings) {
        return new AutoBlockLimits(value(settings, GUEST_AUTO_BLOCK_PER_REPORTER_DAY),
                value(settings, GUEST_AUTO_BLOCK_PER_SITE_HOUR), value(settings, MEMBER_AUTO_BLOCK_PER_DAY),
                value(settings, GUEST_AUTO_BLOCK_PER_GROUP_HOUR));
    }

    /**
     * 지금 의견을 받는 방법.
     *
     * @param settings
     *            설정 저장소. 없는 실행 모드면 {@code null}이고 기본값을 사용한다
     * @param pagePath
     *            의견 제출 화면의 경로. 설정하지 않았으면 {@code null}
     */
    static ReportObjections.Rules objectionRules(@Nullable Settings settings, @Nullable String pagePath) {
        return new ReportObjections.Rules(settings == null
                ? OBJECTION_CHANNEL.defaultValue()
                : settings.get(OBJECTION_CHANNEL), value(settings, OBJECTION_REMOVAL_DAYS), pagePath);
    }

    private static int value(@Nullable Settings settings, SettingKey<Long> key) {
        return Math.toIntExact(settings == null ? key.defaultValue() : settings.get(key));
    }

    private static SettingKey<Long> limit(String name, long initial, long max) {
        return SettingKey.builder(name, SettingTypes.LONG, initial)
                .group(GROUP)
                .form(AUTO_BLOCK_FORM)
                .access(SettingAccess.superAdmin())
                .requiresReason()
                .range(1, max)
                .validator(value -> value < 1 || value > max ? "kasl.report.error.auto-block-limit.1-" + max : null)
                .build();
    }
}
