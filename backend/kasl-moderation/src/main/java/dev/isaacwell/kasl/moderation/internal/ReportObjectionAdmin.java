package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.Settings;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.Period;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.annotation.Transactional;

/**
 * 조치에 대한 게시자의 의견을 받는 방법의 폼. 방법과 날수를 함께 검사해 한 트랜잭션에서 변경한다: 의견 제출 화면을 선택하면 삭제한 글에 대한 의견을 며칠 동안 받을지 정해야 한다. 법이 기간을 정하지 않아
 * 기본값을 두지 않는다.
 */
public class ReportObjectionAdmin {

    private final Supplier<@Nullable Settings> settings;

    private final SettingKey<ReportObjectionChannel> channelKey;

    private final SettingKey<Long> removalDaysKey;

    private final @Nullable String pagePath;

    private final Period recordRetention;

    /**
     * @param settings
     *            설정 저장소. 없으면 이 폼을 사용할 수 없다
     * @param channelKey
     *            의견을 받는 방법의 키
     * @param removalDaysKey
     *            삭제한 글에 대한 의견을 받는 날수의 키(정하지 않았으면 0)
     * @param pagePath
     *            의견 제출 화면의 경로. 설정하지 않았으면 {@code null}
     * @param recordRetention
     *            처리가 끝난 신고 기록의 보관 기간. 의견은 신고 기록에 연결되므로 받는 기간이 이보다 길 수 없다
     */
    public ReportObjectionAdmin(Supplier<@Nullable Settings> settings, SettingKey<ReportObjectionChannel> channelKey,
            SettingKey<Long> removalDaysKey, @Nullable String pagePath, Period recordRetention) {
        this.settings = settings;
        this.channelKey = channelKey;
        this.removalDaysKey = removalDaysKey;
        this.pagePath = pagePath;
        this.recordRetention = recordRetention;
    }

    /** 지금 값. */
    @Transactional(readOnly = true)
    public ReportObjectionSettingsView view() {
        Settings stored = require();
        long days = stored.get(removalDaysKey);
        return new ReportObjectionSettingsView(stored.get(channelKey), days == 0 ? null : Math.toIntExact(days),
                pagePath, maxDays(), (int) recordRetention.toTotalMonths(), version(stored));
    }

    /**
     * 값을 변경한다. 방법과 날수 가운데 달라진 것만 저장하고 감사 기록을 남긴다. 문의처로 받기로 하면 날수는 그대로 둔다.
     *
     * @throws InvalidInputException
     *             화면의 경로를 설정하지 않았는데 의견 제출 화면을 선택했거나, 날수가 없거나 범위를 벗어났을 때
     * @throws ConflictException
     *             화면이 읽은 뒤 다른 사람이 먼저 변경했을 때
     */
    @Transactional
    public ReportObjectionSettingsView update(ReportObjectionSettingsRequest request) {
        Settings stored = require();
        Integer days = request.removalDays();
        if (request.channel() == ReportObjectionChannel.FORM) {
            if (pagePath == null) {
                throw InvalidInputException.of("channel", "kasl.report.error.objection-page");
            }
            if (days == null) {
                throw InvalidInputException.of("removalDays", "kasl.report.error.objection-days", maxDays());
            }
        }
        if (days != null && (days < 1 || days > maxDays())) {
            throw InvalidInputException.of("removalDays", "kasl.report.error.objection-days", maxDays());
        }
        if (!version(stored).equals(request.version())) {
            throw new ConflictException();
        }
        String reason = request.reason()
                .strip();
        put(stored, channelKey, request.channel(), reason);
        if (days != null) {
            put(stored, removalDaysKey, days.longValue(), reason);
        }
        return view();
    }

    /** 신고 기록이 남아 있는 동안을 넘지 않는 상한. */
    private int maxDays() {
        LocalDate from = LocalDate.EPOCH;
        long records = from.plus(recordRetention)
                .toEpochDay() - from.toEpochDay();
        return (int) Math.min(ReportObjections.MAX_REMOVAL_DAYS, records);
    }

    private static <T> void put(Settings stored, SettingKey<T> key, T value, String reason) {
        if (!stored.get(key)
                .equals(value)) {
            stored.set(key, null, value, SettingChange.because(reason)
                    .expectingVersion(stored.find(key, null)
                            .version()));
        }
    }

    private Settings require() {
        Settings stored = settings.get();
        if (stored == null) {
            throw new NotFoundException();
        }
        return stored;
    }

    private String version(Settings stored) {
        return stored.find(channelKey, null)
                .version() + "."
                + stored.find(removalDaysKey, null)
                        .version();
    }

    /**
     * 의견을 받는 방법의 지금 값.
     *
     * @param channel
     *            방법
     * @param removalDays
     *            삭제를 알린 날부터 의견을 받는 날수. 정하지 않았으면 {@code null}
     * @param pagePath
     *            의견 제출 화면의 경로. {@code null}이면 의견 제출 화면을 선택할 수 없다
     * @param maxDays
     *            정할 수 있는 날수의 상한
     * @param recordMonths
     *            신고 처리 기록의 보관 기간(달)
     * @param version
     *            읽은 값의 표시. 변경할 때 그대로 돌려준다
     */
    public record ReportObjectionSettingsView(ReportObjectionChannel channel, @Nullable Integer removalDays,
            @Nullable String pagePath, int maxDays, int recordMonths, String version) {
    }

    /**
     * 의견을 받는 방법을 변경하는 요청.
     *
     * @param channel
     *            방법
     * @param removalDays
     *            삭제를 알린 날부터 의견을 받는 날수. 의견 제출 화면이면 꼭 있다
     * @param reason
     *            변경하는 이유
     * @param version
     *            화면이 읽은 값의 표시
     */
    public record ReportObjectionSettingsRequest(@NotNull ReportObjectionChannel channel,
            @Nullable Integer removalDays, @NotBlank @Size(max = 500) String reason, @NotNull String version) {
    }
}
