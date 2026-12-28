package dev.isaacwell.kasl.maintenance.internal;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.ops.OpsCommand;
import dev.isaacwell.kasl.ops.OpsExitCode;
import dev.isaacwell.kasl.ops.OpsInvocation;
import dev.isaacwell.kasl.ops.OpsOption;
import java.time.Duration;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * {@code issue-preview-link --reason=<사유> [--valid-for=2h] [--label=<표시>]}: 점검 중 확인 링크를 발급한다
 * ({@code docs/manual/operator/05-server-commands.md}).
 *
 * <p>
 * 점검 중(점검 표시 파일이 있을 때)에만 발급한다. 링크를 연 브라우저는 점검 중에도 평소 주소로 공개 화면과 관리자 화면을 쓸 수 있다(로그인과 권한은 평소와 같다). 기한은 기본 2시간, 상한 24시간이고
 * 점검을 끄면(maint off) 모든 링크와 쿠키가 무효가 된다. 링크는 <b>표준 출력에만</b> 쓴다. {@code --label}은 받는 사람을 가리키는 짧은 표시(예: "고객 담당 확인")이고 개인정보를
 * 넣지 않는다.
 */
public class IssuePreviewLinkOpsCommand implements OpsCommand {

    /** 명령 이름. */
    public static final String NAME = "issue-preview-link";

    private static final String VALID_FOR = "valid-for";

    private static final String LABEL = "label";

    private static final Pattern SHORT_DURATION = Pattern.compile("([1-9][0-9]{0,4})([mh])");

    private final PreviewLinks links;

    /**
     * @param links
     *            확인 링크
     */
    public IssuePreviewLinkOpsCommand(PreviewLinks links) {
        this.links = links;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String descriptionKey() {
        return "kasl.ops.issue-preview-link.description";
    }

    @Override
    public boolean mutating() {
        return true;
    }

    @Override
    public List<OpsOption> options() {
        return List.of(OpsOption.optional(VALID_FOR, "kasl.ops.issue-preview-link.option.valid-for"),
                OpsOption.optional(LABEL, "kasl.ops.issue-preview-link.option.label"));
    }

    @Override
    public int run(OpsInvocation invocation) {
        String reason = invocation.reason();
        Duration validFor = parseDuration(invocation.option(VALID_FOR));
        String label = invocation.option(LABEL);
        if (label != null) {
            label = label.strip();
            if (label.isEmpty()) {
                label = null;
            }
        }
        if (reason == null || validFor == null || validFor.compareTo(PreviewLinks.MAX_VALIDITY) > 0) {
            invocation.println("kasl.ops.issue-preview-link.bad-valid-for");
            return OpsExitCode.USAGE;
        }
        if (label != null && (label.length() > PreviewLinks.MAX_LABEL_LENGTH || label.chars()
                .anyMatch(Character::isISOControl))) {
            invocation.println("kasl.ops.issue-preview-link.bad-label", PreviewLinks.MAX_LABEL_LENGTH);
            return OpsExitCode.USAGE;
        }
        PreviewLinks.IssuedLink link;
        try {
            link = links.issue(reason, label, validFor);
        } catch (PreviewLinks.NotInMaintenanceException e) {
            invocation.println("kasl.ops.issue-preview-link.not-in-maintenance");
            return OpsExitCode.FAILED;
        }
        invocation.println("kasl.ops.issue-preview-link.issued",
                KstTime.formatWithZone(link.expiresAt(), Locale.KOREAN));
        invocation.out()
                .println(link.url());
        invocation.println("kasl.ops.issue-preview-link.notice");
        return OpsExitCode.OK;
    }

    /** {@code 90m}·{@code 2h} 또는 ISO-8601({@code PT2H}). 없으면 기본값, 읽을 수 없거나 0 이하면 {@code null}. */
    static @Nullable Duration parseDuration(@Nullable String value) {
        if (value == null || value.isBlank()) {
            return PreviewLinks.DEFAULT_VALIDITY;
        }
        String text = value.strip()
                .toLowerCase(Locale.ROOT);
        Matcher matcher = SHORT_DURATION.matcher(text);
        if (matcher.matches()) {
            long amount = Long.parseLong(matcher.group(1));
            return matcher.group(2)
                    .equals("h") ? Duration.ofHours(amount) : Duration.ofMinutes(amount);
        }
        try {
            Duration parsed = Duration.parse(text.toUpperCase(Locale.ROOT));
            return parsed.isNegative() || parsed.isZero() ? null : parsed;
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
