package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.member.MemberConsentCheck;
import dev.isaacwell.kasl.member.MemberConsentItem;
import dev.isaacwell.kasl.policy.PolicyFact;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberConsentOption;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberConsentState;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberProvisionNotice;
import dev.isaacwell.kasl.member.internal.MemberGuardians.GuardianProof;
import dev.isaacwell.kasl.privacy.ProvisionRecipient;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 선택 수집 항목의 동의 기록 ({@code kasl.member_consent}).
 *
 * <p>
 * 항목은 사이트가 {@link MemberConsentItem} 빈으로 등록한다. 항목마다 따로 동의받고, 동의한 시각과 문구의 버전을 남기며, 언제든 철회할 수 있다. 철회한 행은 지우지 않고 철회 시각을
 * 적는다(회원이 탈퇴하면 함께 사라진다). 부른 쪽의 트랜잭션 안에서 쓴다.
 *
 * <p>
 * 문구의 버전이 바뀌면 그 항목만 새 버전에 다시 동의받는다. 이전 버전에만 동의한 회원의 그 항목은 처리를 멈춘다({@link #agreedToCurrent}가 거짓).
 */
public class MemberConsents implements MemberConsentCheck {

    /**
     * 회원이라는 사실만으로 민감정보가 드러나는 사이트(운영 주체의 법적 성격 질문 3)의 별도 동의 항목. 그런 사이트에서는 가입할 때 꼭 받고, 철회하려면 탈퇴한다(개인정보 보호법 제23조 ① 1호).
     */
    public static final String SENSITIVE_MEMBERSHIP = "sensitive-membership";

    /** 별도 동의 문구의 메시지 키. */
    static final String SENSITIVE_MEMBERSHIP_LABEL = "kasl.member.consent.sensitive-membership";

    /** 별도 동의 항목의 짧은 이름의 메시지 키. */
    static final String SENSITIVE_MEMBERSHIP_NAME = "kasl.member.consent.sensitive-membership.name";

    /**
     * 별도 동의 문구의 버전. 동의하는 내용이나 알리는 사항(목적, 항목, 보유 기간, 거부할 권리와 불이익)을 바꾸면 올린다(개인정보 보호법 제15조 ②). 필수·선택 표시는 문구가 아니라 화면이 붙인다.
     */
    static final String SENSITIVE_MEMBERSHIP_VERSION = "2026-12-05";

    /** 제공받는 자 목록에서 만든 동의 항목의 이름 앞부분. 사이트가 등록하는 항목은 이 이름을 쓸 수 없다. */
    static final String PROVISION_PREFIX = "provision-";

    /** 제공 동의 문구의 메시지 키. {0}은 제공받는 자다. */
    static final String PROVISION_LABEL = "kasl.member.consent.provision";

    /** 제공 동의 항목의 짧은 이름의 메시지 키. {0}은 제공받는 자다. */
    static final String PROVISION_NAME = "kasl.member.consent.provision.name";

    /** 처리방침의 사실 이름: 사이트가 등록한 선택 동의 ({@code <이름의 문구 키>:<처리하는 항목의 문구 키>}). */
    static final String FACT_ITEMS = "member.consent.items";

    private static final MemberConsentItem MEMBERSHIP_ITEM = new MemberConsentItem(SENSITIVE_MEMBERSHIP,
            SENSITIVE_MEMBERSHIP_NAME, SENSITIVE_MEMBERSHIP_LABEL, null, SENSITIVE_MEMBERSHIP_VERSION);

    private final JdbcClient jdbcClient;

    private final BooleanSupplier membershipSensitive;

    private final Map<String, MemberConsentItem> items;

    private final MessageSource messages;

    private final Map<String, List<String>> labelArguments;

    private final Clock clock;

    private final Supplier<List<ProvisionRecipient>> provisionTerms;

    /**
     * 처리방침에 적히는 사실: 사이트가 등록한 선택 동의의 이름과 처리하는 항목(문구 키). 등록한 것이 없으면 비어 있다.
     *
     * @param siteItems
     *            사이트가 빈으로 등록한 항목
     * @throws IllegalStateException
     *             처리하는 항목을 적지 않은 것이 있을 때
     */
    public static List<PolicyFact> policyFacts(List<MemberConsentItem> siteItems) {
        List<String> values = new ArrayList<>();
        for (MemberConsentItem item : siteItems) {
            if (item.dataKey() == null || item.dataKey()
                    .isBlank()) {
                throw new IllegalStateException("동의 항목이 처리하는 개인정보 항목의 문구 키(dataKey)가 없습니다. 개인정보 처리방침에 기재할 수 있게 정해 주세요: "
                        + item.key());
            }
            values.add(item.nameKey() + ":" + item.dataKey());
        }
        return values.isEmpty() ? List.of() : List.of(PolicyFact.of(FACT_ITEMS, String.join(",", values)));
    }

    /**
     * @param jdbcClient
     *            DB 연결
     * @param items
     *            등록된 동의 항목
     * @param messages
     *            문구 사전
     * @param clock
     *            현재 시각의 출처
     */
    public MemberConsents(JdbcClient jdbcClient, List<MemberConsentItem> items, MessageSource messages, Clock clock) {
        this(jdbcClient, items, Map.of(), messages, clock, () -> false, List::of);
    }

    /**
     * @param jdbcClient
     *            DB 연결
     * @param items
     *            동의 항목(사이트가 등록한 것과 모듈이 민감정보 칸 때문에 만든 것)
     * @param labelArguments
     *            이름과 문구의 {0}에 넣을 글의 메시지 키(항목 이름 → 키들). 민감정보 동의 문구의 칸 이름에 쓴다
     * @param messages
     *            문구
     * @param clock
     *            현재 시각의 출처
     * @param membershipSensitive
     *            회원이라는 사실만으로 민감정보가 드러나는 사이트인지. 참이면 {@link #SENSITIVE_MEMBERSHIP} 동의를 가입 때 꼭 받는다. 관리자가 답을 바꿀 수 있어 물을 때마다
     *            본다
     * @param provisionTerms
     *            회원에게 동의를 받아 제공하는 제공받는 자 목록의 쓰는 중인 항목(제17조 ① 1호). 항목마다 동의 항목 {@code provision-<id>}(버전 {@code r<버전>})이
     *            생긴다. 관리자가 목록을 고치므로 물을 때마다 본다
     */
    public MemberConsents(JdbcClient jdbcClient, List<MemberConsentItem> items,
            Map<String, List<String>> labelArguments, MessageSource messages, Clock clock,
            BooleanSupplier membershipSensitive, Supplier<List<ProvisionRecipient>> provisionTerms) {
        this.jdbcClient = jdbcClient;
        this.membershipSensitive = membershipSensitive;
        this.labelArguments = Map.copyOf(labelArguments);
        Map<String, MemberConsentItem> byKey = new LinkedHashMap<>();
        for (MemberConsentItem item : items) {
            if (item.key()
                    .equals(SENSITIVE_MEMBERSHIP)
                    || item.key()
                            .startsWith(PROVISION_PREFIX)) {
                throw new IllegalStateException("회원 모듈이 사용하는 이름이라 동의 항목으로 등록할 수 없습니다: " + item.key()
                        + " (" + SENSITIVE_MEMBERSHIP + "와 " + PROVISION_PREFIX + "로 시작하는 이름은 모듈이 만듭니다)");
            }
            if (byKey.put(item.key(), item) != null) {
                throw new IllegalStateException("같은 이름의 동의 항목이 두 번 등록됐습니다: " + item.key());
            }
        }
        this.items = byKey;
        this.messages = messages;
        this.clock = clock;
        this.provisionTerms = provisionTerms;
    }

    /**
     * 가입 화면에 보일 항목.
     */
    public List<MemberConsentOption> options(Locale locale) {
        List<MemberConsentOption> options = new ArrayList<>();
        Map<String, ProvisionRecipient> terms = provisionTerms();
        for (MemberConsentItem item : active(terms)) {
            options.add(new MemberConsentOption(item.key(), text(item, item.labelKey(), terms, locale), item.version(),
                    notice(item,
                            terms, locale)));
        }
        return options;
    }

    /**
     * 요청이 보낸 항목 이름이 모두 등록된 항목인지 본다.
     *
     * @throws InvalidInputException
     *             모르는 항목이 있을 때(필드 {@code consents})
     */
    public List<String> requireKnown(@Nullable List<String> requested) {
        if (requested == null) {
            return List.of();
        }
        List<String> known = new ArrayList<>();
        for (String key : requested) {
            if (key == null || item(key) == null) {
                throw InvalidInputException.of("consents", "kasl.member.error.unknown-consent");
            }
            if (!known.contains(key)) {
                known.add(key);
            }
        }
        return known;
    }

    /**
     * 항목에 동의한다. 이미 같은 버전에 동의했으면 그대로 둔다. 이전 버전에 동의한 상태면 그 행을 닫고 새 버전으로 남긴다.
     *
     * @throws NotFoundException
     *             등록되지 않은 항목일 때
     */
    public void agree(long memberId, String key) {
        agree(memberId, key, null);
    }

    /**
     * 항목에 동의한다. 만 14세가 되기 전의 아동 회원이면 보호자가 그 자리에서 본인인증으로 동의한 결과를 그 행에 함께 둔다.
     *
     * @param guardian
     *            보호자 확인 결과. 본인의 동의면 {@code null}
     * @throws NotFoundException
     *             등록되지 않은 항목일 때
     */
    public void agree(long memberId, String key, @Nullable GuardianProof guardian) {
        MemberConsentItem item = item(key);
        if (item == null) {
            throw new NotFoundException();
        }
        Timestamp now = Timestamp.from(clock.instant());
        int same = jdbcClient.sql("""
                SELECT count(*) FROM kasl.member_consent
                 WHERE member_id = :memberId AND item = :item AND withdrawn_at IS NULL AND version = :version
                """)
                .param("memberId", memberId)
                .param("item", key)
                .param("version", item.version())
                .query(Integer.class)
                .single();
        if (same > 0) {
            return;
        }
        close(memberId, key, now);
        jdbcClient.sql("""
                INSERT INTO kasl.member_consent (member_id, item, version, agreed_at, guardian_provider,
                        guardian_di_hmac, guardian_statement_version)
                VALUES (:memberId, :item, :version, :now, :provider, :diHmac, :statementVersion)
                """)
                .param("memberId", memberId)
                .param("item", key)
                .param("version", item.version())
                .param("now", now)
                .param("provider", guardian == null ? null : guardian.provider())
                .param("diHmac", guardian == null ? null : guardian.diHmac())
                .param("statementVersion", guardian == null ? null : guardian.statementVersion())
                .update();
    }

    /**
     * 회원이라는 사실만으로 민감정보가 드러나는 사이트인지.
     */
    public boolean membershipSensitive() {
        return membershipSensitive.getAsBoolean();
    }

    /**
     * 회원 사실이 민감정보인 사이트인데 별도 동의({@value #SENSITIVE_MEMBERSHIP})가 없는 회원의 수. 운영 주체의 법적 성격이 "예"로 바뀌기 전에 가입한 회원이 여기에 든다. 점검
     * 알림이 이 수를 알리기만 하고 회원의 상태는 바꾸지 않는다. 이런 회원은 내 정보에서 동의할 수 있다. 그런 사이트이 아니면 0이다.
     */
    public long missingMembershipConsentCount() {
        if (!membershipSensitive()) {
            return 0;
        }
        return jdbcClient.sql("""
                SELECT count(*) FROM kasl.member m
                WHERE NOT EXISTS (SELECT 1 FROM kasl.member_consent c
                                  WHERE c.member_id = m.id AND c.item = :item AND c.withdrawn_at IS NULL)
                """)
                .param("item", SENSITIVE_MEMBERSHIP)
                .query(Long.class)
                .single();
    }

    /**
     * 가입할 때 민감정보 별도 동의를 받았는지 본다. 그런 사이트이 아니면 보지 않는다.
     *
     * @throws InvalidInputException
     *             그런 사이트인데 동의하지 않았을 때(필드 {@code consents})
     */
    public void requireMembershipConsent(List<String> agreed) {
        if (membershipSensitive() && !agreed.contains(SENSITIVE_MEMBERSHIP)) {
            throw InvalidInputException.of("consents", "kasl.member.error.sensitive-membership-consent-required");
        }
    }

    /**
     * 철회하면 탈퇴해야 하는 동의인지. 회원이라는 사실 자체가 민감정보인 사이트에서 그 동의를 철회하면 회원으로 남을 근거가 없다.
     */
    public boolean withdrawalRequiresLeaving(String key) {
        return key.equals(SENSITIVE_MEMBERSHIP) && membershipSensitive();
    }

    private List<MemberConsentItem> active(Map<String, ProvisionRecipient> terms) {
        List<MemberConsentItem> active = new ArrayList<>();
        if (membershipSensitive()) {
            active.add(MEMBERSHIP_ITEM);
        }
        active.addAll(items.values());
        for (ProvisionRecipient recipient : terms.values()) {
            active.add(provisionItem(recipient));
        }
        return active;
    }

    private @Nullable MemberConsentItem item(String key) {
        if (key.equals(SENSITIVE_MEMBERSHIP)) {
            return membershipSensitive() ? MEMBERSHIP_ITEM : null;
        }
        if (key.startsWith(PROVISION_PREFIX)) {
            ProvisionRecipient recipient = provisionTerms().get(key);
            return recipient == null ? null : provisionItem(recipient);
        }
        return items.get(key);
    }

    /** 동의 항목 이름 → 제공받는 자 목록 항목(쓰는 중이고 회원에게 동의를 받는 것, 번호 순서). */
    private Map<String, ProvisionRecipient> provisionTerms() {
        Map<String, ProvisionRecipient> terms = new LinkedHashMap<>();
        for (ProvisionRecipient recipient : provisionTerms.get()) {
            terms.put(recipient.consentItem(), recipient);
        }
        return terms;
    }

    private static MemberConsentItem provisionItem(ProvisionRecipient recipient) {
        return new MemberConsentItem(recipient.consentItem(), PROVISION_NAME, PROVISION_LABEL, null,
                recipient.consentVersion());
    }

    /**
     * 제공 동의를 받을 때 알릴 다섯 사항(개인정보 보호법 제17조 ② 1~5호, 표준지침 제7조 ③의 연락처). 제공 동의 항목이 아니면 {@code null}.
     */
    private @Nullable MemberProvisionNotice notice(MemberConsentItem item, Map<String, ProvisionRecipient> terms,
            Locale locale) {
        ProvisionRecipient recipient = terms.get(item.key());
        if (recipient == null) {
            return null;
        }
        String disadvantage = recipient.refusalDisadvantage();
        return new MemberProvisionNotice(recipient.name(), recipient.contact(), recipient.purpose(),
                recipient.items(), recipient.recipientRetention(), disadvantage == null
                        ? text("kasl.member.consent.provision-no-disadvantage", locale)
                        : text("kasl.member.consent.provision-disadvantage", locale, disadvantage));
    }

    private String text(String key, Locale locale, Object... arguments) {
        String value = messages.getMessage(key, arguments, key, locale);
        return value == null ? key : value;
    }

    /**
     * 등록된 항목인지.
     */
    public boolean known(String key) {
        return item(key) != null;
    }

    /**
     * 동의를 철회한다.
     *
     * @return 철회한 동의가 있었으면 참
     */
    public boolean withdraw(long memberId, String key) {
        return close(memberId, key, Timestamp.from(clock.instant())) > 0;
    }

    /**
     * 그 항목에 지금 동의한 상태인지.
     */
    public boolean agreed(long memberId, String key) {
        Integer active = jdbcClient.sql("""
                SELECT count(*) FROM kasl.member_consent
                 WHERE member_id = :memberId AND item = :item AND withdrawn_at IS NULL
                """)
                .param("memberId", memberId)
                .param("item", key)
                .query(Integer.class)
                .single();
        return active > 0;
    }

    /**
     * 그 항목의 지금 버전에 동의한 상태인지. 등록되지 않은 항목이면 거짓이다.
     */
    @Override
    public boolean agreedToCurrent(long memberId, String key) {
        MemberConsentItem item = item(key);
        if (item == null) {
            return false;
        }
        Integer active = jdbcClient.sql("""
                SELECT count(*) FROM kasl.member_consent
                 WHERE member_id = :memberId AND item = :item AND withdrawn_at IS NULL AND version = :version
                """)
                .param("memberId", memberId)
                .param("item", key)
                .param("version", item.version())
                .query(Integer.class)
                .single();
        return active > 0;
    }

    /**
     * 동의 항목과 그 회원의 동의 상태. 이전 버전에 동의한 항목은 {@code reconsentRequired}가 참이다.
     */
    public List<MemberConsentState> states(long memberId, Locale locale) {
        Map<String, Active> active = new HashMap<>();
        jdbcClient.sql("""
                SELECT item, version, agreed_at FROM kasl.member_consent
                 WHERE member_id = :memberId AND withdrawn_at IS NULL
                """)
                .param("memberId", memberId)
                .query((result, rowNumber) -> active.put(result.getString(1), new Active(result.getString(2),
                        result.getTimestamp(3)
                                .toInstant())))
                .list();
        List<MemberConsentState> states = new ArrayList<>();
        Map<String, ProvisionRecipient> terms = provisionTerms();
        for (MemberConsentItem item : active(terms)) {
            Active agreed = active.get(item.key());
            states.add(new MemberConsentState(item.key(), text(item, item.nameKey(), terms, locale),
                    text(item, item.labelKey(), terms, locale), item.version(), agreed != null,
                    agreed == null ? null : agreed.agreedAt(), agreed == null ? null : agreed.version(),
                    agreed != null && !agreed.version()
                            .equals(item.version()),
                    notice(item, terms, locale)));
        }
        return states;
    }

    private int close(long memberId, String key, Timestamp now) {
        return jdbcClient.sql("""
                UPDATE kasl.member_consent SET withdrawn_at = :now
                 WHERE member_id = :memberId AND item = :item AND withdrawn_at IS NULL
                """)
                .param("memberId", memberId)
                .param("item", key)
                .param("now", now)
                .update();
    }

    /** 항목의 이름이나 동의 문구. 제공 동의는 제공받는 자, 민감정보 동의는 칸 이름을 {0}에 넣는다. */
    private String text(MemberConsentItem item, String messageKey, Map<String, ProvisionRecipient> terms,
            Locale locale) {
        List<String> argumentKeys = labelArguments.get(item.key());
        Object[] arguments = null;
        ProvisionRecipient recipient = terms.get(item.key());
        if (recipient != null) {
            arguments = new Object[]{recipient.name()};
        } else if (argumentKeys != null) {
            List<String> names = new ArrayList<>();
            for (String key : argumentKeys) {
                String name = messages.getMessage(key, null, key, locale);
                names.add(name == null ? key : name);
            }
            arguments = new Object[]{String.join(", ", names)};
        }
        String text = messages.getMessage(messageKey, arguments, messageKey, locale);
        return text == null ? messageKey : text;
    }

    private record Active(String version, Instant agreedAt) {
    }
}
