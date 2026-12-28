package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.compliance.internal.InternalPlanItem;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.policy.PolicyViews.PolicyNumberedSection;
import dev.isaacwell.kasl.policy.internal.PolicySections;
import dev.isaacwell.kasl.review.ReviewViews.PlanCheckLast;
import dev.isaacwell.kasl.review.ReviewViews.PlanCheckView;
import dev.isaacwell.kasl.review.ReviewViews.PlanGroupView;
import dev.isaacwell.kasl.review.ReviewViews.PlanSectionView;
import dev.isaacwell.kasl.review.ReviewViews.PlanValueView;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/**
 * 이행 점검 화면의 묶음: 지금 값, 확인할 것의 문장, 알릴 사실, 계획에 적은 글. 문장은 계획의 답과 지금 값에 따라 달라지므로 화면과 저장이 이 한 곳에서 만든다.
 */
public final class PlanReviewSheet {

    private static final String CHECK = "kasl.review.plan.check.";

    private static final String VALUE = "kasl.review.plan.value.";

    private static final String NOTICE = "kasl.review.plan.notice.";

    /**
     * 문장과 값을 만드는 재료.
     *
     * @param planVersion
     *            시행 중인 계획의 버전
     * @param planEffectiveOn
     *            그 버전을 시행한 날
     * @param planChanges
     *            계획과 지금 설정이 다른 곳의 수
     * @param baseOn
     *            기준일: 지난 이행 점검일. 처음이면 계획을 시행한 날
     * @param first
     *            처음 하는 이행 점검인지
     * @param lastTrainedOn
     *            마지막 개인정보 보호 교육
     * @param lastAccountReviewOn
     *            마지막 정기 권한 점검
     * @param accessReviews
     *            기준일 뒤 접속기록 점검 수
     * @param lastAccessReviewOn
     *            기준일 뒤 마지막 접속기록 점검
     * @param site
     *            이 사이트의 지금 값
     * @param sections
     *            계획의 호 번호 → 그 절
     * @param last
     *            확인할 것의 키 → 지난 점검의 답(사실이 아니었던 것만)
     */
    record Material(int planVersion, @Nullable LocalDate planEffectiveOn, int planChanges, LocalDate baseOn,
            boolean first, @Nullable LocalDate lastTrainedOn, @Nullable LocalDate lastAccountReviewOn,
            long accessReviews, @Nullable LocalDate lastAccessReviewOn,
            PlanReviewSite site, Map<Integer, PolicyNumberedSection> sections,
            Map<String, PlanCheckLast> last) {
    }

    private final Material material;

    private final PlanReviewSite site;

    private final MessageSource messages;

    private final Locale locale;

    /** 문장에 넣는 기준일: "지난 이행 점검(2025. 12. 1.)" 또는 "내부 관리계획을 시행한 날(2026. 1. 5.)". */
    private final String base;

    PlanReviewSheet(Material material, MessageSource messages, Locale locale) {
        this.material = material;
        this.site = material.site();
        this.messages = messages;
        this.locale = locale;
        this.base = text(VALUE + (material.first() ? "base.first" : "base.last"), day(material.baseOn()));
    }

    /** 화면의 묶음. */
    List<PlanGroupView> groups() {
        List<PlanGroupView> groups = new ArrayList<>();
        for (PlanReviewGroup group : PlanReviewGroup.values()) {
            groups.add(new PlanGroupView(group.key(), text(group.titleKey()), values(group), notices(group), group
                    .checks()
                    .stream()
                    .map(this::view)
                    .toList()));
        }
        return groups;
    }

    private PlanCheckView view(PlanReviewCheck check) {
        List<PlanSectionView> sections = new ArrayList<>();
        for (InternalPlanItem item : check.items()) {
            PolicyNumberedSection section = material.sections()
                    .get(item.number());
            if (section != null) {
                sections.add(new PlanSectionView(item.number(), section.title(), section.renderedHtml()));
            }
        }
        return new PlanCheckView(check.key(), text(check.titleKey()), check.items()
                .stream()
                .map(InternalPlanItem::number)
                .toList(), shown(check), sections, check.planTextShown(),
                material.last()
                        .get(check.key()));
    }

    /** 모든 문장의 요약값. 화면이 받은 문장과 저장할 때의 문장이 같은지 본다. */
    String fingerprint() {
        List<String> all = new ArrayList<>();
        all.add(String.valueOf(material.planVersion()));
        for (PlanReviewCheck check : PlanReviewCheck.values()) {
            all.add(recorded(check));
        }
        return PolicySections.hash(String.join("\n", all));
    }

    /** 맡긴 업체가 없어서 16호가 "해당 없음"인지. */
    boolean noTrustees() {
        return site.trustees() != null && site.trustees()
                .isEmpty();
    }

    /** 맡긴 업체가 없을 때 16호의 기록에 적는 사유. */
    String noTrusteesReason() {
        return text(CHECK + "trustees.none.reason");
    }

    /** 화면에 보이는 문장. */
    String shown(PlanReviewCheck check) {
        return sentence(check, false);
    }

    /** 점검 기록에 남기는 문장: 나중에 그 문장만 읽어도 뜻이 통하고, 사람의 이름은 없다. */
    String recorded(PlanReviewCheck check) {
        return sentence(check, true);
    }

    private String sentence(PlanReviewCheck check, boolean record) {
        String key = check.textKey();
        String suffix = record ? ".record" : ".text";
        return switch (check) {
            case OFFICER -> site.officerName()
                    .isBlank()
                            ? text(key + ".unset.text")
                            : record ? text(key + suffix) : text(key + suffix, site.officerName());
            case ACCOUNTS -> site.solo()
                    ? text(key + ".solo.text")
                    : record
                            ? text(key + suffix, site.accounts()
                                    .size())
                            : text(key + suffix);
            case RIGHTS -> site.solo() ? text(key + ".solo.text") : text(key + ".text", base);
            case TRAINING -> text(key + (site.solo() ? ".solo" : "") + suffix);
            case DEVICES -> site.allowedIps() > 0
                    ? text(key + ".text") + " " + text(key + ".ips")
                    : text(key + ".text");
            case LOGS, ENCRYPTION, PRINTING, VULNERABILITY, OTHERS -> text(key + ".text");
            case PAPER -> (site.ownServerRoom() ? text(key + ".room") + " " : "") + text(key + ".text") + (site
                    .purgeHolds() > 0 ? " " + text(key + ".holds") : "");
            case MALWARE -> text(key + ".text") + (site.serverRecords() ? "" : " " + text(key + ".server"));
            case BREACH -> text(key + suffix, base);
            case CHANGES -> text(key + ".text", base);
            case TRUSTEES -> trustees(key, suffix);
        };
    }

    private String trustees(String key, String suffix) {
        List<String> names = site.trustees();
        if (names == null) {
            return text(key + ".unknown.text");
        }
        return names.isEmpty()
                ? text(key + ".none.text")
                : ".record".equals(suffix) ? text(key + suffix, names.size()) : text(key + suffix);
    }

    // ---- 지금 값 ----

    private List<PlanValueView> values(PlanReviewGroup group) {
        return switch (group) {
            case PEOPLE -> List.of(value("officer", officer(), "policy-contacts"),
                    value("accounts", text(VALUE + "accounts.text", site.accounts()
                            .size()), "accounts"),
                    value("account-review", dateOrNone(material.lastAccountReviewOn()), "account-review"),
                    value("account-changes", text(VALUE + "account-changes.text", base, site.roleChanges(), site
                            .suspensions(), site.dormant()), "dormant-accounts"),
                    value("training", dateOrNone(material.lastTrainedOn()), "privacy-training"));
            case ACCESS -> List.of(value("limits", text(VALUE + "limits.text", text(VALUE + (site.domesticOnly()
                    ? "on"
                    : "off")), site.allowedIps(), site.blockedIps(), site.idleMinutes()), "access-rules"),
                    value("access-review", material.lastAccessReviewOn() == null
                            ? text(VALUE + "access-review.none", base)
                            : text(VALUE + "access-review.text", base, material.accessReviews(), day(material
                                    .lastAccessReviewOn())),
                            "access-review"),
                    value("server-review", serverReview(), null));
            case FILES -> List.of(value("downloads", text(VALUE + "downloads.text", base, site.downloads()), "audit"),
                    value("backup", backup(), null),
                    value("holds", text(VALUE + "holds.text", site.purgeHolds()), "retention-holds"));
            case SECURITY -> List.of(value("scan", scan(), null),
                    value("vulnerability", text(VALUE + "vulnerability.text"), null));
            case PLAN -> List.of(value("contact", contact(), "policy-contacts"),
                    value("incidents", text(VALUE + "incidents.text", base, site.incidents(), site.openIncidents()),
                            "privacy-incidents"),
                    value("plan", text(VALUE + "plan.text", material.planVersion(), dateOrNone(material
                            .planEffectiveOn()), material.planChanges()), "internal-plan"),
                    value("trustees", trusteeNames(), "policy-questions"));
        };
    }

    private String officer() {
        if (site.officerName()
                .isBlank()) {
            return text(VALUE + "unset");
        }
        return site.officerTitle()
                .isBlank()
                        ? site.officerName()
                        : text(VALUE + "officer.text", site.officerName(), site.officerTitle());
    }

    private String contact() {
        String contact = List.of(site.officerName(), site.officerPhone(), site.officerEmail())
                .stream()
                .filter(part -> !part.isBlank())
                .collect(Collectors.joining(", "));
        return contact.isEmpty() ? text(VALUE + "unset") : contact;
    }

    private String serverReview() {
        if (!site.serverRecords()) {
            return text(VALUE + "server-review.unrecorded");
        }
        return result(site.serverReviewedOn(), site.serverReviewOk(), "server-review");
    }

    private String backup() {
        if (!site.serverRecords()) {
            return text(VALUE + "backup.unrecorded");
        }
        return result(site.backedUpOn(), site.backupOk(), "backup");
    }

    private String result(@Nullable LocalDate date, boolean ok, String name) {
        return date == null
                ? text(VALUE + "none")
                : text(VALUE + name + (ok ? ".ok" : ".failed"), day(date));
    }

    private String scan() {
        if (!site.serverRecords()) {
            return text(VALUE + "scan.unrecorded");
        }
        return site.scannedOn() == null
                ? text(VALUE + "none")
                : text(VALUE + "scan.text", day(site.scannedOn()), base, site.detections());
    }

    private String trusteeNames() {
        List<String> names = site.trustees();
        if (names == null) {
            return text(VALUE + "trustees.unknown");
        }
        return names.isEmpty() ? text(VALUE + "trustees.none") : String.join(", ", names);
    }

    private PlanValueView value(String key, String text, @Nullable String link) {
        return new PlanValueView(key, text(VALUE + key + ".label"), text, link);
    }

    // ---- 답과 어긋나 보이는 사실 ----

    private List<String> notices(PlanReviewGroup group) {
        List<String> notices = new ArrayList<>();
        switch (group) {
            case PEOPLE -> {
                if (site.officerName()
                        .isBlank()) {
                    notices.add(text(NOTICE + "officer"));
                }
                if (site.solo() && site.accounts()
                        .size() > 1) {
                    notices.add(text(NOTICE + "solo", site.accounts()
                            .size()));
                }
                if (site.accounts()
                        .size() > 1
                        && (material.lastAccountReviewOn() == null || material.lastAccountReviewOn()
                                .isBefore(material.baseOn()))) {
                    notices.add(text(NOTICE + "account-review", base));
                }
                if (site.untrained() > 0) {
                    notices.add(text(NOTICE + "training", site.untrained()));
                }
            }
            case ACCESS -> {
                if (site.unreviewedMonths() > 0) {
                    notices.add(text(NOTICE + "access-review", site.unreviewedMonths()));
                }
            }
            case FILES -> {
                if (site.serverRecords() && site.backedUpOn() != null && !site.backupOk()) {
                    notices.add(text(NOTICE + "backup", day(site.backedUpOn())));
                }
            }
            case SECURITY -> {
                if (site.scanStale()) {
                    notices.add(text(NOTICE + "scan"));
                }
            }
            case PLAN -> {
                if (site.openIncidents() > 0) {
                    notices.add(text(NOTICE + "incidents", site.openIncidents()));
                }
                if (material.planChanges() > 0) {
                    notices.add(text(NOTICE + "plan", material.planChanges()));
                }
            }
        }
        return notices;
    }

    private String dateOrNone(@Nullable LocalDate date) {
        return date == null ? text(VALUE + "none") : day(date);
    }

    private String day(LocalDate date) {
        return KstTime.formatDate(date, locale);
    }

    private String text(String key, Object... args) {
        return Objects.requireNonNullElse(messages.getMessage(key, args, key, locale), key);
    }
}
