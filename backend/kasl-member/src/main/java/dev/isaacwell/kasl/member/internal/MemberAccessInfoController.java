package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.member.CurrentMember;
import dev.isaacwell.kasl.member.MemberPrincipal;
import dev.isaacwell.kasl.member.MemberFeature;
import dev.isaacwell.kasl.privacy.BasisArticle;
import dev.isaacwell.kasl.privacy.PrivacyProvision;
import dev.isaacwell.kasl.privacy.ProvisionLedger;
import dev.isaacwell.kasl.retention.RetentionAccessResponseNotice;
import dev.isaacwell.kasl.retention.RetentionSettings;
import dev.isaacwell.kasl.settings.Settings;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 내 정보의 "열람 안내" (개인정보 보호법 제35조): 내 개인정보를 제3자에게 제공한 현황과, 사이트가 열람을 요구한 누구에게나 보이기로 고른 안내 문구.
 *
 * <p>
 * 제공 현황은 코어의 제공 기록·대장에서 이 회원이 대상 구역(고른 사람이나 묶음의 고정 명단)에 든 행 가운데 운영자가 "보임"으로 고른 것만 준다. 제3자 제공과 목적 외 이용을 나눠 준다(자동 삭제 보류에서
 * 넘긴 자료도 여기에 있다). 숨김으로 고른 기록은 건수도 주지 않고, 보류가 있다는 사실도 드러내지 않는다(제공 기록이 없으면 빈 목록이다). 다른 회원의 것은 주지 않는다(자기 세션의 회원 번호로만 찾는다).
 */
@RestController
public class MemberAccessInfoController {

    /** 열람 안내의 주소. */
    public static final String ACCESS_INFO_PATH = MemberMeController.ME_PATH + "/access-info";

    private final @Nullable ProvisionLedger ledger;

    private final @Nullable Settings settings;

    private final MessageSource messages;

    /**
     * @param ledger
     *            제공 대장. 없는 구성이면 {@code null}이고 제공 현황은 빈 목록이다
     * @param settings
     *            설정 저장소(안내 문구). 없는 구성이면 {@code null}이고 안내 문구가 없다
     * @param messages
     *            기본 안내 문구
     */
    public MemberAccessInfoController(@Nullable ProvisionLedger ledger, @Nullable Settings settings,
            MessageSource messages) {
        this.ledger = ledger;
        this.settings = settings;
        this.messages = messages;
    }

    /** 내 개인정보의 제3자 제공 현황과 열람 요구에 답변할 때 넣는 안내 문구. */
    @GetMapping(ACCESS_INFO_PATH)
    ResponseEntity<MemberAccessInfo> get(@CurrentMember MemberPrincipal member, Locale locale) {
        ProvisionLedger found = ledger;
        ProvisionLedger.AccessProvisions shown = found == null
                ? ProvisionLedger.AccessProvisions.empty()
                : found.accessProvisionsOf(List.of(MemberFeature.subjectRef(member.id())));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new MemberAccessInfo(shown.thirdParty()
                        .stream()
                        .map(MemberAccessInfoController::toView)
                        .toList(),
                        shown.additionalUses()
                                .stream()
                                .map(MemberAccessInfoController::toView)
                                .toList(),
                        shown.continuous(), noticeText(locale)));
    }

    private @Nullable String noticeText(Locale locale) {
        Settings store = settings;
        if (store == null
                || store.get(RetentionSettings.ACCESS_RESPONSE_NOTICE) != RetentionAccessResponseNotice.INCLUDE) {
            return null;
        }
        String custom = store.get(RetentionSettings.ACCESS_RESPONSE_NOTICE_TEXT, locale.toLanguageTag());
        if (!custom.isBlank()) {
            return custom;
        }
        // 요구에 답하는 글의 기본 문구는 "이 응답"을 말한다. 회원이 보는 이 화면에는 화면에 맞춘 문구를 쓴다
        String key = "kasl.member.access-info.notice.default";
        return messages.getMessage(key, null, key, locale);
    }

    private static MemberProvision toView(PrivacyProvision provision) {
        return new MemberProvision(provision.providedOn(), provision.recipientOrg(), provision.purpose(), provision
                .items(), provision.providedBasis(), provision.basisItem());
    }

    /**
     * 내 정보의 열람 안내.
     *
     * @param provisions
     *            제3자 제공 현황(시행령 제41조 ① 4호, 본인에게 보이기로 고른 것만, 넘긴 날 순서)
     * @param additionalUses
     *            목적 외 이용: "수집·이용의 목적"에 "추가로 이용한 목적"으로 보인다(2호. 보이기로 고른 것만, 이용한 날 순서). {@code recipient}는 이용한 부서다
     * @param continuous
     *            회차를 적지 않고 계속 제공하는 곳(제공받는 자 목록). 동의를 받아 주는 곳은 이 회원이 동의한 기간과 함께
     * @param accessResponseNotice
     *            개인정보 열람 요구에 답변할 때 넣는 안내 문구. 사이트가 넣기로 고르지 않았으면 {@code null}
     */
    public record MemberAccessInfo(List<MemberProvision> provisions, List<MemberProvision> additionalUses,
            List<ProvisionLedger.ContinuousProvision> continuous, @Nullable String accessResponseNotice) {
    }

    /**
     * 제공 기록 하나.
     *
     * @param providedOn
     *            제공한 날(한국 날짜)
     * @param recipient
     *            제공받은 곳
     * @param purpose
     *            제공의 목적
     * @param items
     *            제공한 항목과 범위
     * @param basisArticle
     *            제공의 근거 조문: 영장, 개인정보 보호법 제17조, 제18조 제2항
     * @param basisItem
     *            근거의 호(제17조 ① 2호이면 제15조 ①의 호). 없으면 {@code null}
     */
    public record MemberProvision(@Nullable LocalDate providedOn, String recipient, String purpose, String items,
            BasisArticle basisArticle, @Nullable Integer basisItem) {
    }
}
