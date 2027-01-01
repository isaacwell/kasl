package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.RestoreReviewPayment;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * 관리자가 확인할 때까지 저장하는, 업체에서 발견한 결제.
 *
 * @param expectedWon
 *            기록으로 계산한 회차의 금액. 결제하지 않고 종료할 회차이면 {@code null}
 * @param payments
 *            발견한 결제
 */
record FoundPayments(@Nullable Long expectedWon, List<RestoreReviewPayment> payments) {

    private static final JsonMapper JSON = new JsonMapper();

    String toJson() {
        ObjectNode root = JSON.createObjectNode();
        root.put("expectedWon", expectedWon);
        ArrayNode list = root.putArray("payments");
        for (RestoreReviewPayment payment : payments) {
            list.addObject()
                    .put("attemptRef", payment.attemptRef())
                    .put("providerPaymentId", payment.providerPaymentId())
                    .put("paidWon", payment.paidWon())
                    .put("refundedWon", payment.refundedWon());
        }
        return root.toString();
    }

    static FoundPayments parse(String json) {
        JsonNode root = JSON.readTree(json);
        List<RestoreReviewPayment> payments = new ArrayList<>();
        for (JsonNode payment : root.path("payments")) {
            String providerId = payment.hasNonNull("providerPaymentId")
                    ? payment.path("providerPaymentId")
                            .asString()
                    : null;
            payments.add(new RestoreReviewPayment(payment.path("attemptRef")
                    .asString(), providerId,
                    payment.path("paidWon")
                            .asLong(),
                    payment.path("refundedWon")
                            .asLong()));
        }
        Long expected = root.hasNonNull("expectedWon")
                ? Long.valueOf(root.path("expectedWon")
                        .asLong())
                : null;
        return new FoundPayments(expected, List.copyOf(payments));
    }
}
