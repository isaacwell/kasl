package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.member.MemberContentChoice;
import dev.isaacwell.kasl.member.MemberContentHandler;
import dev.isaacwell.kasl.member.WithdrawalNotice;
import java.time.Clock;
import java.util.List;
import java.util.Set;

/** 회원의 탈퇴: 이용 중인 정기 결제를 바로 종료하고 이용하지 않은 기간의 금액을 환급한다. 탈퇴 화면에서 건수와 환급액을 먼저 안내한다. */
class MemberSubscriptions implements MemberContentHandler {

    private static final String NOTICE = SubscriptionTexts.PREFIX + "withdrawal-notice";

    private final SubscriptionStore store;

    private final SubscriptionEnding ending;

    private final Clock clock;

    MemberSubscriptions(SubscriptionStore store, SubscriptionEnding ending, Clock clock) {
        this.store = store;
        this.ending = ending;
        this.clock = clock;
    }

    @Override
    public String key() {
        return "commerce-subscription";
    }

    @Override
    public void detach(long memberId, MemberContentChoice choice) {
        ending.memberLeft(memberId);
    }

    @Override
    public void hideAuthorContent(long memberId) {
        // 다른 사람에게 보이는 글이 없다
    }

    @Override
    public void showAuthorContent(long memberId) {
        // 다른 사람에게 보이는 글이 없다
    }

    @Override
    public int purgeDetached() {
        return 0;
    }

    @Override
    public String ownContentNameKey() {
        return SubscriptionTexts.PREFIX + "own-content";
    }

    @Override
    public Set<String> withdrawalNoticeKeys() {
        return Set.of(NOTICE);
    }

    @Override
    public List<WithdrawalNotice> withdrawalNotices(long memberId) {
        List<StoredSubscription> active = store.ofMember(memberId)
                .stream()
                .filter(subscription -> !subscription.ended())
                .toList();
        if (active.isEmpty()) {
            return List.of();
        }
        long refund = active.stream()
                .mapToLong(subscription -> ending.refund(subscription, KstTime.today(clock))
                        .refundWon())
                .sum();
        return List.of(WithdrawalNotice.info(NOTICE, active.size(), refund));
    }

    @Override
    public List<OwnContent> ownContent(long memberId, int offset, int limit) {
        return List.of();
    }

    @Override
    public void deleteOwn(long memberId, long id) {
        // 회원이 삭제하는 글이 없다. 해지는 정기 결제 화면에서 한다
    }
}
