package dev.isaacwell.kasl.legal;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.EnumSet;
import java.util.List;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * 물건이나 유료 서비스의 판매: 설정 파일({@code kasl.legal.sales})에 개발자가 선언한 것. 관리자에게는 묻지 않는다. 동작을 가르는 판단은 이 record의 메서드로만 한다.
 *
 * @param kinds
 *            파는 것의 종류. 팔지 않으면 빈 목록. enum의 순서로 정리하고 {@link SalesKind#NONE}은 뺀다
 * @param buyers
 *            주문할 수 있는 사람. 팔지 않으면 null
 * @param recurring
 *            정기 결제. 팔지 않으면 {@link RecurringPayment#NONE}
 */
@ModuleApi
public record SiteSales(List<SalesKind> kinds, @Nullable SalesBuyers buyers, RecurringPayment recurring) {

    /** 팔지 않는 사이트. */
    public static final SiteSales NONE = new SiteSales(List.of(), null, RecurringPayment.NONE);

    /**
     * 종류를 enum의 순서로 정리하고, 파는 것과 나머지 답이 서로 맞는지 본다.
     *
     * @throws IllegalArgumentException
     *             파는데 주문할 수 있는 사람이 없거나, 팔지 않는데 있을 때
     */
    public SiteSales {
        EnumSet<SalesKind> set = EnumSet.noneOf(SalesKind.class);
        set.addAll(kinds);
        set.remove(SalesKind.NONE);
        kinds = List.copyOf(set);
        if (kinds.isEmpty() != (buyers == null)) {
            throw new IllegalArgumentException("파는 것의 종류와 주문할 수 있는 사람은 함께 있거나 함께 없어야 합니다: " + kinds + ", " + buyers);
        }
    }

    /** 물건이나 유료 서비스를 파는지. */
    public boolean sells() {
        return !kinds.isEmpty();
    }

    /** 배송하는 물건을 파는지. */
    public boolean sellsGoods() {
        return kinds.contains(SalesKind.GOODS);
    }

    /** 디지털 콘텐츠를 파는지. */
    public boolean sellsDigital() {
        return kinds.contains(SalesKind.DIGITAL);
    }

    /** 용역이나 이용권을 파는지. */
    public boolean sellsService() {
        return kinds.contains(SalesKind.SERVICE);
    }

    /** 가입하지 않은 사람도 주문하는지. */
    public boolean guestBuyers() {
        return buyers == SalesBuyers.ANYONE;
    }

    /** 파는 것의 종류를 설정 파일의 값으로 쉼표로 이은 것. 팔지 않으면 {@code none}. */
    public String kindCodes() {
        return sells()
                ? kinds.stream()
                        .map(SalesKind::code)
                        .collect(Collectors.joining(","))
                : SalesKind.NONE.code();
    }
}
