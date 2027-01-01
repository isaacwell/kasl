package dev.isaacwell.kasl.sales;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.retention.RetentionHoldType;
import dev.isaacwell.kasl.retention.RetentionTables;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 주문·결제 기능과 코어의 거래 기록 보관을 잇는 연결 지점. 물건이나 유료 서비스를 파는 사이트는 거래를 담는 표마다(또는 기능마다) 이 빈을 등록한다. 주문·결제
 * 모듈({@code kasl-commerce})을 사용하면 계약과 대금결제·공급의 기록은 모듈이 등록하고, 사이트는 직접 만든 기록(불만·분쟁, 표시·광고)만 등록한다.
 *
 * <p>
 * 코어가 하는 일: 회원이 탈퇴하면(본인 탈퇴, 강제 탈퇴, 장기 미이용 파기, 가입 거절) 그 회원의 거래 기록을, 가입하지 않은 사람의 거래는 처리가 끝나면 그 기록을 분리해 보관하고, 법이 정한
 * 기간({@link TradeRecordKind})이 지난 기록을 매일 지운다. 계약({@link TradeRecordKind#CONTRACT})과
 * 대금결제·공급({@link TradeRecordKind#PAYMENT_AND_SUPPLY})을 담는 빈이 없으면 파는 사이트는 시작하지 않는다. 계약 테스트는 {@code kasl-test}의
 * {@code TradeRecordContractTest}를 상속한다(구매자 정보가 없는 표시·광고 기록은 {@code AdvertisementRecordContractTest}): 없으면 사이트의 시작 계약
 * 테스트가 실패한다.
 *
 * <p>
 * <b>거래가 끝난 때</b>는 그 기록의 마지막 일이 끝난 때다: 주문은 공급이 끝난 때(환급했으면 환급이 끝난 때), 정기 결제는 회차마다, 불만과 분쟁은 처리가 끝난 때, 표시·광고는 그것을 마친 때.
 * 시행령은 보존하는 기간만 정하고 언제부터 세는지를 정하지 않았다. 계약한 날부터 세면 오래 이어진 거래의 기록이 모자라고, 탈퇴한 날부터 세면 필요한 것보다 오래 둔다. 끝나지 않은 거래의 기록은 지우지
 * 않는다.
 *
 * <p>
 * 끝난 때를 담는 열({@code completed_at})과, 탈퇴할 때 끝나지 않은 거래였음을 적는 열을 표에 둔다.
 */
public interface TradeRecordSource {

    /** 사이트 안에서 겹치지 않는 이름(예: {@code order}). 소문자로 시작하고 소문자, 숫자, 하이픈만 쓴다. 정한 뒤에는 바꾸지 않는다. */
    String key();

    /** 이 기록이 담는 종류. */
    Set<TradeRecordKind> kinds();

    /** 기록이 있는 표(스키마를 붙인 이름). 표의 보관 성격 선언을 겸한다: {@link RetentionTables} 빈을 따로 두지 않는다. */
    List<String> tables();

    /**
     * 기록에 든 개인정보 항목. 개인정보 처리방침의 표에 적는다. 표시·광고 기록({@link TradeRecordKind#ADVERTISEMENT})만 담고 구매자 정보가 없으면 비워 둔다: 이때는
     * {@link #separate}와 {@link #separateCompleted}가 늘 빈 목록을 돌려준다.
     */
    List<TradeRecordItem> items();

    /** 지우기 전에 법적 보류를 묻는 종류. 빈으로 등록한 것을 돌려준다. */
    RetentionHoldType holdType();

    /**
     * 회원이 탈퇴할 때 그 회원의 거래 기록을 넘긴다. 회원을 지우는 트랜잭션 안에서, 회원 행을 지우기 전에 불린다.
     *
     * <ul>
     * <li><b>끝난 거래</b>는 모두 돌려주고, 원래 표에서는 회원 연결과 식별 정보(받는 사람 포함)를 지운다. 통계에 쓰는 상품과 금액은 남겨도 된다. 기간이 이미 지났는지는 코어가 본다.
     * <li><b>끝나지 않은 거래</b>는 돌려주지 않는다. 회원 연결만 끊고 공급과 환급에 필요한 정보는 둔다. 끝나면 {@link #separateCompleted()}가 넘긴다.
     * </ul>
     *
     * @param memberId
     *            지우는 회원
     */
    List<SeparatedTradeRecord> separate(long memberId);

    /**
     * 회원과 이어지지 않은 거래 가운데 처리 목적을 이룬 것을 넘긴다: 처리가 끝난 뒤에는 법령에 따라 보존하는 것뿐이라 다른 개인정보와 분리해야 한다(개인정보 보호법 제21조 ③). 매일 작업의 트랜잭션에서
     * 불린다. 원래 표의 식별 정보는 {@link #separate}와 같이 지운다. 넘긴 기록을 다시 돌려주면 매일 작업이 실패한다.
     *
     * <p>
     * 분리한 뒤에 같은 거래에서 생긴 일(청약철회, 불만)은 그 일의 기록을 따로 만들어 넘긴다: 거래 번호는 같게, {@code sourceId}는 그 일의 행 번호로, {@code completedAt}은
     * 그 일의 처리가 끝난 때로 한다. 이미 분리한 기록은 고치지 않는다. 법이 기록의 종류마다 보존 기간을 정했으므로(전자상거래법 시행령 제6조 ①), 뒤에 생긴 일로 앞 기록의 기간을 늘리면 근거 없이
     * 보관하게 된다. 거래 번호가 같으면 법적 보류도 이어진다: 원래 거래나 앞 기록에 보류가 걸려 있는 동안에는 이 기록도 지우지 않는다.
     *
     * <ul>
     * <li><b>탈퇴한 회원의 거래</b>: 탈퇴할 때 끝나지 않았다가 그 뒤에 끝난 것.
     * <li><b>가입하지 않은 사람의 거래</b>: 끝났고, 청약철회를 받을 수 있는 기간도 지난 것. 늦어도 끝난 날부터 넉 달 안에 넘긴다(표시·계약과 다른 상품의 청약철회는 공급받은 날부터 석
     * 달까지다). 구매자가 "주문 내역"에서 자기 기록을 보는 길은 {@link TradeRecords#findForBuyer}로 잇는다.
     * </ul>
     *
     * <p>
     * 이용 중인 회원의 거래는 넘기지 않는다: 회원에게 주문 내역을 보여 주는 목적이 남아 있다.
     */
    List<SeparatedTradeRecord> separateCompleted();

    /**
     * 기간이 지난 기록을 원래 표에서 지운다. 매일 작업의 트랜잭션에서 불린다. 이용 중인 회원의 주문이 여기서 지워진다. 분리해 넘긴 기록의 남은 행(상품, 금액)은 개인정보가 아니므로 지우지 않아도 된다.
     *
     * @param cutoffs
     *            종류({@link #kinds()})마다의 기준 시각. 끝난 때가 이보다 앞인 기록을 지운다. 끝나지 않은 기록은 지우지 않는다
     * @param heldIds
     *            법적 보류가 걸려 지우지 않는 기록의 번호({@link #holdType()}의 대상 번호)
     * @return 지운 거래의 수
     */
    int purgeCompletedBefore(Map<TradeRecordKind, Instant> cutoffs, Set<Long> heldIds);

    /**
     * 구매자 정보가 없는 표시·광고 기록인지: 담는 종류가 {@link TradeRecordKind#ADVERTISEMENT}뿐이고 개인정보 항목이 없다. 구매자가 있는 기록이 이 판정을 바꿔 검사를 피하지
     * 못하게 사이트가 재정의할 수 없는 메소드로 둔다.
     */
    @ModuleApi
    static boolean withoutBuyer(TradeRecordSource source) {
        return source.kinds()
                .equals(Set.of(TradeRecordKind.ADVERTISEMENT))
                && source.items()
                        .isEmpty();
    }

    /** 표의 보관 성격 선언. 코어가 읽는다. */
    default RetentionTables retentionTables() {
        List<String> tables = tables();
        if (tables.isEmpty()) {
            throw new IllegalStateException("거래 기록 '" + key() + "'에 표가 없습니다: tables()에 스키마를 붙인 표 이름을 지정하세요");
        }
        return RetentionTables.heldBy(holdType(), tables.getFirst(), tables.subList(1, tables.size())
                .toArray(String[]::new));
    }
}
