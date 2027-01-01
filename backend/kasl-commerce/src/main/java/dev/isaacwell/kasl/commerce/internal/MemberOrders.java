package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.member.MemberContentChoice;
import dev.isaacwell.kasl.member.MemberContentHandler;
import dev.isaacwell.kasl.member.WithdrawalNotice;
import java.util.List;
import java.util.Set;

/**
 * 회원의 탈퇴 화면에 표시하는 주문의 안내: 탈퇴하면 주문 내역을 볼 수 없다는 것, 판매자가 법에 따라 보존하는 거래 기록, 탈퇴한 뒤의 청약철회 방법. 회원과의 연결을 끊고 거래 기록을 분리하는 일은
 * {@code OrderTradeRecords}가 한다.
 */
public class MemberOrders implements MemberContentHandler {

    private static final String NOTICE = "kasl.commerce.member.withdrawal-notice";

    private final OrderMembers members;

    /**
     * @param members
     *            주문과 회원의 연결
     */
    public MemberOrders(OrderMembers members) {
        this.members = members;
    }

    @Override
    public String key() {
        return "commerce-order";
    }

    @Override
    public void detach(long memberId, MemberContentChoice choice) {
        // 거래 기록의 분리가 연결을 끊는다. 주문은 회원이 작성한 글이 아니라 선택에 따라 달라지지 않는다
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
        return "kasl.commerce.member.own-content";
    }

    @Override
    public Set<String> withdrawalNoticeKeys() {
        return Set.of(NOTICE);
    }

    @Override
    public List<WithdrawalNotice> withdrawalNotices(long memberId) {
        long contracts = members.contractsOf(memberId);
        return contracts == 0
                ? List.of()
                : List.of(WithdrawalNotice.info(NOTICE, contracts, ComplianceDefaults.TRADE_CONTRACT_RECORD_RETENTION
                        .getYears()));
    }

    @Override
    public List<OwnContent> ownContent(long memberId, int offset, int limit) {
        return List.of();
    }

    @Override
    public void deleteOwn(long memberId, long id) {
        // 회원이 삭제하는 글이 없다
    }
}
