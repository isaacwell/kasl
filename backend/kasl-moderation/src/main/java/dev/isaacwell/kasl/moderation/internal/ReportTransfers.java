package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.forms.EnforcedPrivacyPolicy;
import dev.isaacwell.kasl.forms.FormViews.PublicFormTransfer;
import dev.isaacwell.kasl.forms.OverseasTransfer;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/**
 * 연락처를 받는 신고 화면에 보일 국외 이전 안내. 시행 중인 처리방침에 적힌 이전 가운데 신고한 사람이 적은 정보에 닿는 것을 공개 폼의 안내와 같은 자료와 모양으로 만든다.
 *
 * <p>
 * 근거는 신고한 사람과의 이용계약의 이행을 위한 처리위탁·보관과 처리방침의 공개다(개인정보 보호법 제28조의8 ① 3호). 그래서 동의를 받지 않고 안내만 한다.
 */
public class ReportTransfers {

    private static final String PREFIX = "kasl.report.overseas.";

    private final Supplier<@Nullable EnforcedPrivacyPolicy> policies;

    private final MessageSource messages;

    /**
     * @param policies
     *            시행 중인 처리방침을 아는 곳. 처리방침 기능이 없으면 {@code null}을 준다
     * @param messages
     *            안내의 문구
     */
    public ReportTransfers(Supplier<@Nullable EnforcedPrivacyPolicy> policies, MessageSource messages) {
        this.policies = policies;
        this.messages = messages;
    }

    /** 신고 화면마다의 국외 이전 안내. */
    public ReportTransfersView view(Locale locale) {
        EnforcedPrivacyPolicy policy = policies.get();
        EnforcedPrivacyPolicy.Current current = policy == null ? null : policy.current();
        List<OverseasTransfer> transfers = current == null
                ? List.of()
                : current.transfers()
                        .stream()
                        .filter(OverseasTransfer::appliesToReports)
                        .toList();
        return transfers.isEmpty()
                ? new ReportTransfersView(null, null)
                : new ReportTransfersView(notice("rights", transfers, locale), notice("formal", transfers, locale));
    }

    private PublicFormTransfer notice(String step, List<OverseasTransfer> transfers, Locale locale) {
        // 이 화면에서 이전을 거부하는 방법을 먼저 알리고, 처리방침에 직접 적은 방법이 있으면 함께 알린다
        String refusal = String.join(" ", Stream.concat(Stream.of(text("refusal." + step, locale)), transfers.stream()
                .map(transfer -> transfer.refusal(locale))
                .filter(Objects::nonNull)
                .distinct())
                .toList());
        return new PublicFormTransfer(false, transfers.stream()
                .map(transfer -> transfer.describe(text("items." + (transfer.purpose() == OverseasTransfer.Purpose.MAIL
                        ? "mail"
                        : step), locale), messages, locale))
                .toList(), refusal);
    }

    private String text(String key, Locale locale) {
        return messages.getMessage(PREFIX + key, null, locale);
    }

    /**
     * 신고 화면마다의 국외 이전 안내. 닿는 이전이 없으면 둘 다 {@code null}이고 화면은 안내하지 않는다.
     *
     * @param rights
     *            회원이 아닌 사람이 처리 결과를 받을 이메일을 적는 권리침해 신고의 안내
     * @param formal
     *            불법촬영물등 정식 신고·삭제요청서의 안내
     */
    public record ReportTransfersView(@Nullable PublicFormTransfer rights, @Nullable PublicFormTransfer formal) {
    }
}
