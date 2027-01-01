package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.commerce.WithdrawalAcceptance;
import dev.isaacwell.kasl.commerce.WithdrawalRejection;
import dev.isaacwell.kasl.commerce.WithdrawalRejectionBasis;
import dev.isaacwell.kasl.commerce.WithdrawalRequest;
import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos.WithdrawalItemRejection;
import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos.WithdrawalQuantity;
import dev.isaacwell.kasl.core.InvalidInputException;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/** 화면이 보낸 상품과 거절의 근거를 처리에 사용하는 값으로 변경한다. */
final class WithdrawalInputs {

    private static final String ITEMS = "kasl.commerce.error.withdrawal-items";

    private WithdrawalInputs() {
    }

    /** 신청할 상품과 수량. 생략했으면 신청할 수 있는 상품 전체다. 빈 목록은 선택하지 않고 보낸 것이므로 거부한다. */
    static void items(WithdrawalRequest.Builder request, @Nullable List<WithdrawalQuantity> items) {
        if (items == null) {
            return;
        }
        requireDistinct("items", items.stream()
                .map(WithdrawalQuantity::lineSeq)
                .toList());
        if (items.isEmpty()) {
            throw InvalidInputException.of("items", "kasl.commerce.error.withdrawal-items-empty");
        }
        items.forEach(item -> request.item(item.lineSeq(), item.quantity()));
    }

    /** 수락하면서 거절하는 상품. */
    static WithdrawalAcceptance rejecting(WithdrawalAcceptance acceptance,
            @Nullable List<WithdrawalItemRejection> rejections) {
        WithdrawalAcceptance changed = acceptance;
        if (rejections == null) {
            return changed;
        }
        requireDistinct("rejections", rejections.stream()
                .map(WithdrawalItemRejection::lineSeq)
                .toList());
        for (WithdrawalItemRejection item : rejections) {
            Integer quantity = item.quantity();
            changed = quantity == null
                    ? changed.rejecting(item.lineSeq(), rejection(item))
                    : changed.rejecting(item.lineSeq(), quantity, rejection(item));
        }
        return changed;
    }

    /** 모두 거절할 때의 상품마다의 근거. */
    static Map<Integer, WithdrawalRejection> rejections(List<WithdrawalItemRejection> rejections) {
        requireDistinct("rejections", rejections.stream()
                .map(WithdrawalItemRejection::lineSeq)
                .toList());
        Map<Integer, WithdrawalRejection> found = new TreeMap<>();
        rejections.forEach(item -> {
            if (item.quantity() != null) {
                throw InvalidInputException.of("rejections", "kasl.commerce.error.withdrawal-reject-all");
            }
            found.put(item.lineSeq(), rejection(item));
        });
        return found;
    }

    private static WithdrawalRejection rejection(WithdrawalItemRejection item) {
        WithdrawalRejection rejection = WithdrawalRejection.of(item.basis(), item.reason());
        WithdrawalRejectionBasis ordinaryBasis = item.ordinaryBasis();
        if (ordinaryBasis == null) {
            return rejection;
        }
        if (item.basis() != WithdrawalRejectionBasis.AS_AGREED || ordinaryBasis == WithdrawalRejectionBasis.AS_AGREED) {
            throw InvalidInputException.of("ordinaryBasis", "kasl.commerce.error.withdrawal-ordinary-not-used");
        }
        String reason = item.ordinaryReason();
        if (reason == null || reason.isBlank()) {
            throw InvalidInputException.of("ordinaryReason", "kasl.commerce.error.reason-required");
        }
        return rejection.withOrdinaryBasis(ordinaryBasis, reason);
    }

    private static void requireDistinct(String field, List<Integer> seqs) {
        Set<Integer> distinct = new HashSet<>(seqs);
        if (distinct.size() != seqs.size()) {
            throw InvalidInputException.of(field, ITEMS);
        }
    }
}
