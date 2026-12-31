package dev.isaacwell.kasl.sales.internal;

import dev.isaacwell.kasl.legal.SiteSales;
import dev.isaacwell.kasl.sales.TradeRecordKind;
import dev.isaacwell.kasl.sales.TradeRecordSource;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 판매 설정({@code kasl.legal.sales})과 사이트의 코드가 맞는지 본다. 어긋나면 앱이 시작하지 않는다: 파는데 거래 기록을 잇지 않으면 탈퇴할 때 보존해야 하는 기록이 사라지거나 끊어지고,
 * 팔지 않는다고 적었는데 거래 기록이 있으면 사업자 정보의 표시가 빠진다.
 */
public final class SalesStartupCheck {

    private static final String GUIDE = " 방법은 docs/site-guide/selling.md \"거래 기록 연결\"에 있습니다";

    private SalesStartupCheck() {
    }

    /**
     * 어긋난 것을 설명하는 문장들. 없으면 빈 목록.
     *
     * @param sales
     *            판매 설정
     * @param sources
     *            등록된 거래 기록
     * @param memberModule
     *            회원 모듈이 있는지
     */
    public static List<String> problems(SiteSales sales, List<TradeRecordSource> sources, boolean memberModule) {
        List<String> problems = new ArrayList<>();
        String keys = sources.stream()
                .map(TradeRecordSource::key)
                .collect(Collectors.joining(", "));
        if (!sales.sells()) {
            if (!sources.isEmpty()) {
                problems.add("kasl.legal.sales.kinds가 [none](팔지 않음)인데 거래 기록(TradeRecordSource)이 등록되어 있습니다: " + keys
                        + ". 물건이나 유료 서비스를 팔면 kinds에 파는 것을 지정하고, 팔지 않으면 그 빈을 삭제하세요. 주문·결제 모듈(kasl-commerce)이 등록한 기록이면 그 의존성을 삭제하세요");
            }
            return problems;
        }
        if (!sales.guestBuyers() && !memberModule) {
            problems.add("kasl.legal.sales.buyers가 members(회원만 주문)인데 회원 모듈이 없습니다. 의존성에 kasl-member를 추가하거나, 가입하지 않은 "
                    + "사람도 주문하면 anyone을 지정하세요");
        }
        Set<TradeRecordKind> covered = EnumSet.noneOf(TradeRecordKind.class);
        Set<String> seen = new HashSet<>();
        for (TradeRecordSource source : sources) {
            covered.addAll(source.kinds());
            if (!source.key()
                    .matches("[a-z][a-z0-9-]{0,49}")) {
                problems.add("거래 기록의 이름은 소문자로 시작하고 소문자, 숫자, 하이픈만 50자까지 사용할 수 있습니다: " + source.key());
            }
            if (!seen.add(source.key())) {
                problems.add("거래 기록의 이름이 겹칩니다: " + source.key());
            }
            if (source.kinds()
                    .isEmpty()) {
                problems.add("거래 기록 '" + source.key() + "'의 kinds()가 비었습니다. 담는 종류를 지정하세요");
            }
            if (source.items()
                    .isEmpty() && !TradeRecordSource.withoutBuyer(source)) {
                problems.add("거래 기록 '" + source.key()
                        + "'의 items()가 비었습니다. 기록에 든 개인정보 항목을 지정하세요. 개인정보 처리방침에 기재됩니다. 표시·광고 기록(ADVERTISEMENT)만 담을 때에만 비울 수 있습니다");
            }
        }
        Set<TradeRecordKind> missing = EnumSet.of(TradeRecordKind.CONTRACT, TradeRecordKind.PAYMENT_AND_SUPPLY);
        missing.removeAll(covered);
        if (!missing.isEmpty()) {
            problems.add("물건이나 유료 서비스를 파는 사이트에 보존해야 하는 거래 기록이 연결되지 않았습니다: " + missing
                    + ". 주문·결제 모듈(kasl-commerce)을 의존성에 추가하거나, 직접 만든 주문·결제 기능의 표를 TradeRecordSource 빈으로 등록하세요(전자상거래법 제6조)."
                    + GUIDE);
        }
        return problems;
    }
}
