package dev.isaacwell.kasl.commerce.internal.withdrawal;

import dev.isaacwell.kasl.commerce.OrderLineView;
import dev.isaacwell.kasl.commerce.WithdrawalEligibility;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/** 계산한 청약철회의 기한. */
record StoredEligibility(boolean open, @Nullable LocalDate untilOrNull, @Nullable LocalDate untilNotAsAgreedOrNull,
        Map<Integer, Integer> available, List<StoredWithdrawal> pending,
        List<StoredOrder.Line> restricted) implements WithdrawalEligibility {

    @Override
    public Optional<LocalDate> until() {
        return Optional.ofNullable(untilOrNull);
    }

    @Override
    public Optional<LocalDate> untilNotAsAgreed() {
        return Optional.ofNullable(untilNotAsAgreedOrNull);
    }

    @Override
    public List<? extends OrderLineView> restrictedLines() {
        return restricted;
    }
}
