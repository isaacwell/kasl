// 만든 파일이다. 손으로 고치지 않는다.

export interface paths {
    "/api/admin/commerce/orders": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query?: {
                    filter?: "ALL" | "PENDING" | "TO_SUPPLY" | "FOLLOWUP" | "CANCEL_FAILED" | "NO_DEADLINE";
                    q?: null | string;
                    page?: number;
                    size?: number;
                };
                header?: never;
                path?: never;
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["PageResponseAdminOrderSummary"];
                    };
                };
            };
        };
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/orders/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["AdminOrderDetail"];
                    };
                };
            };
        };
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/orders/{id}/cancel-payment": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["PaymentCancelRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["AdminOrderDetail"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/orders/{id}/contract/resend": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["AdminOrderDetail"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/orders/{id}/payment-check": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["AdminOrderDetail"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/orders/{id}/retry": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["AdminOrderDetail"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/orders/{id}/supply": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["OrderSupplyRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["AdminOrderDetail"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/refunds": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query?: {
                    filter?: "ALL" | "IN_PROGRESS" | "FAILED" | "FOLLOWUP";
                    q?: null | string;
                    page?: number;
                    size?: number;
                };
                header?: never;
                path?: never;
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["PageResponseAdminRefund"];
                    };
                };
            };
        };
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path?: never;
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["RefundCreateRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["AdminRefund"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/refunds/manual": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path?: never;
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["ManualRefundCreateRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["AdminRefund"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/refunds/restore": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query?: never;
                header?: never;
                path?: never;
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["RestoreNotice"];
                    };
                };
            };
        };
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/refunds/restore/release": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path?: never;
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["RestoreReleaseRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["RestoreNotice"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/refunds/restore/unapplied/{id}/confirm": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["RestoreNotice"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/refunds/{id}/correction": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["CorrectionOptions"];
                    };
                };
            };
        };
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["CorrectionRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["CorrectionResult"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/refunds/{id}/delay-interest-payment": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["DelayInterestPaymentRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["AdminRefund"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/refunds/{id}/dismissal": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["RefundDismissalRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["AdminRefund"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/refunds/{id}/manual-replacement": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["ManualReplacementRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["AdminRefund"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/refunds/{id}/provider-refund-confirmation": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["AdminRefund"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/refunds/{id}/retry": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["AdminRefund"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/subscriptions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query?: {
                    filter?: "ALL" | "ACTIVE" | "PAYMENT_FAILED" | "CANCEL_SCHEDULED" | "ENDED" | "CONSENT_REQUEST_FAILED" | "RESTORE_REVIEW" | "REFUND_CHECK";
                    q?: null | string;
                    page?: number;
                    size?: number;
                };
                header?: never;
                path?: never;
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["PageResponseAdminSubscriptionSummary"];
                    };
                };
            };
        };
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/subscriptions/price-changes": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query?: {
                    page?: number;
                    size?: number;
                };
                header?: never;
                path?: never;
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["PageResponseAdminPriceChange"];
                    };
                };
            };
        };
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path?: never;
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["PriceChangeCreateRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["AdminPriceChange"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/subscriptions/price-changes/preview": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path?: never;
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["PriceChangePreviewRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["PriceChangePreview"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/subscriptions/restore-hold": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query?: never;
                header?: never;
                path?: never;
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["RestoreHold"];
                    };
                };
            };
        };
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/subscriptions/restore-hold/release": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path?: never;
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["RestoreReleaseRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["RestoreHold"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/subscriptions/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["AdminSubscriptionDetail"];
                    };
                };
            };
        };
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/subscriptions/{id}/advance-dates": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["DateAdvanceRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["AdminSubscriptionDetail"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/subscriptions/{id}/cancel": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["SellerCancelRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["AdminSubscriptionDetail"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/subscriptions/{id}/charge-now": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["AdminSubscriptionDetail"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/subscriptions/{id}/notices-now": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["AdminSubscriptionDetail"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/subscriptions/{id}/refund-check": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["RefundCheckRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["AdminSubscriptionDetail"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/subscriptions/{id}/restore-review/clear": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["AdminSubscriptionDetail"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/withdrawals": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query?: {
                    filter?: "ALL" | "REQUESTED" | "REFUNDING" | "DELIVERY_FAILED";
                    q?: null | string;
                    page?: number;
                    size?: number;
                };
                header?: never;
                path?: never;
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["PageResponseAdminWithdrawalSummary"];
                    };
                };
            };
        };
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path?: never;
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["WithdrawalRegisterRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["AdminWithdrawalDetail"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/withdrawals/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["AdminWithdrawalDetail"];
                    };
                };
            };
        };
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/withdrawals/{id}/accept": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["WithdrawalAcceptRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["AdminWithdrawalDetail"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/withdrawals/{id}/redeliver": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["AdminWithdrawalDetail"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/withdrawals/{id}/reject": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["WithdrawalRejectRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["AdminWithdrawalDetail"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/commerce/withdrawals/{id}/returned": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["WithdrawalReturnedRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["AdminWithdrawalDetail"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/commerce/orders": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query: {
                    member: components["schemas"]["MemberPrincipal"];
                    page?: number;
                    size?: number;
                };
                header?: never;
                path?: never;
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["PageResponseMyOrderSummary"];
                    };
                };
            };
        };
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/commerce/orders/{orderNumber}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query: {
                    member: components["schemas"]["MemberPrincipal"];
                };
                header?: never;
                path: {
                    orderNumber: string;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MyOrderDetail"];
                    };
                };
            };
        };
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/commerce/orders/{orderNumber}/confirm": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query: {
                    member: components["schemas"]["MemberPrincipal"];
                };
                header?: never;
                path: {
                    orderNumber: string;
                };
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["OrderConfirmRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["OrderConfirmResult"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/commerce/orders/{orderNumber}/confirmation": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query: {
                    member: components["schemas"]["MemberPrincipal"];
                };
                header?: never;
                path: {
                    orderNumber: string;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["OrderConfirmationPage"];
                    };
                };
            };
        };
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/commerce/orders/{orderNumber}/contract": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query: {
                    member: components["schemas"]["MemberPrincipal"];
                };
                header?: never;
                path: {
                    orderNumber: string;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["ContractDocumentView"];
                    };
                };
            };
        };
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/commerce/orders/{orderNumber}/payment": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query: {
                    member: components["schemas"]["MemberPrincipal"];
                };
                header?: never;
                path: {
                    orderNumber: string;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["PaymentStatusView"];
                    };
                };
            };
        };
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/commerce/orders/{orderNumber}/withdrawals": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query: {
                    member: components["schemas"]["MemberPrincipal"];
                };
                header?: never;
                path: {
                    orderNumber: string;
                };
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["WithdrawalCreateRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MyWithdrawal"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/commerce/subscriptions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query: {
                    member: components["schemas"]["MemberPrincipal"];
                };
                header?: never;
                path?: never;
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MySubscriptionSummary"][];
                    };
                };
            };
        };
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/commerce/subscriptions/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query: {
                    member: components["schemas"]["MemberPrincipal"];
                };
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MySubscriptionDetail"];
                    };
                };
            };
        };
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/commerce/subscriptions/{id}/cancel": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query: {
                    member: components["schemas"]["MemberPrincipal"];
                };
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["SubscriptionCancelRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MySubscriptionDetail"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/commerce/subscriptions/{id}/cancel/undo": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query: {
                    member: components["schemas"]["MemberPrincipal"];
                };
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MySubscriptionDetail"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/commerce/subscriptions/{id}/cancellation": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query: {
                    member: components["schemas"]["MemberPrincipal"];
                };
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["CancellationPage"];
                    };
                };
            };
        };
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/commerce/subscriptions/{id}/payment-method": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query: {
                    member: components["schemas"]["MemberPrincipal"];
                };
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["LaunchPath"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/commerce/subscriptions/{id}/price-change": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query: {
                    member: components["schemas"]["MemberPrincipal"];
                };
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MyPriceChange"];
                    };
                };
            };
        };
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/commerce/subscriptions/{id}/price-change/consent": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query: {
                    member: components["schemas"]["MemberPrincipal"];
                };
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["PriceConsentRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["PriceConsentResult"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/commerce/subscriptions/{id}/price-change/decline": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query: {
                    member: components["schemas"]["MemberPrincipal"];
                };
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["PriceConsentRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["PriceConsentResult"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/commerce/withdrawals/{id}/cancel": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: {
            parameters: {
                query: {
                    member: components["schemas"]["MemberPrincipal"];
                };
                header?: never;
                path: {
                    id: number;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MyWithdrawal"];
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/public/commerce/enrollments/{token}/cancel": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    token: string;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": string;
                    };
                };
            };
        };
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    token: string;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": string;
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/public/commerce/enrollments/{token}/launch": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    token: string;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": string;
                    };
                };
            };
        };
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/public/commerce/enrollments/{token}/return": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    token: string;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": string;
                    };
                };
            };
        };
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    token: string;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": string;
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/public/commerce/payment-scripts/{providerKey}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    providerKey: string;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": string;
                    };
                };
            };
        };
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/public/commerce/payments/{token}/cancel": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    token: string;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": string;
                    };
                };
            };
        };
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    token: string;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": string;
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/public/commerce/payments/{token}/launch": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    token: string;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": string;
                    };
                };
            };
        };
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/public/commerce/payments/{token}/return": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    token: string;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": string;
                    };
                };
            };
        };
        put?: never;
        post: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    token: string;
                };
                cookie?: never;
            };
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": string;
                    };
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
}
export type webhooks = Record<string, never>;
export interface components {
    schemas: {
        AdminConfirmation: {
            /** Format: date-time */
            confirmedAt: string;
            item: string;
            /** Format: int32 */
            lineSeq: number | null;
            locale: string;
            messageKey: string;
            textHash: string;
        };
        AdminOrderDetail: {
            actions: components["schemas"]["OrderActions"];
            buyer: components["schemas"]["OrderContact"];
            charges: components["schemas"]["OrderChargeItem"][];
            /** Format: date-time */
            completedAt: null | string;
            confirmations: components["schemas"]["AdminConfirmation"][];
            /** Format: date-time */
            confirmedAt: null | string;
            contract: components["schemas"]["ContractDelivery"] | null;
            /** Format: int32 */
            cycleNo: number | null;
            earlierContracts: components["schemas"]["ContractDelivery"][];
            followupFailure: components["schemas"]["OrderFailure"] | null;
            guardFailure: components["schemas"]["OrderFailure"] | null;
            /** Format: int64 */
            id: number;
            lines: components["schemas"]["OrderLineItem"][];
            locale: string;
            /** Format: int64 */
            memberId: number | null;
            memberWithdrawn: boolean;
            orderNumber: string;
            /** Format: int64 */
            paidWon: number;
            /** Format: date-time */
            payableUntil: null | string;
            payments: components["schemas"]["AdminPayment"][];
            /** Format: date-time */
            placedAt: string;
            placedBy: string;
            recipient: components["schemas"]["OrderContact"] | null;
            recurring: components["schemas"]["OrderRecurring"] | null;
            /** Format: int64 */
            refundedWon: number;
            refunds: components["schemas"]["AdminRefund"][];
            replacedBy: components["schemas"]["RelatedOrder"] | null;
            replaces: components["schemas"]["RelatedOrder"] | null;
            returnCost: components["schemas"]["OrderReturnCost"] | null;
            siteReference: null | string;
            /** @enum {string} */
            status: "PENDING" | "CONFIRMED" | "COMPLETED" | "VOID" | "CANCELLED";
            subjectReference: null | string;
            subjectType: null | string;
            /** Format: int64 */
            subscriptionId: number | null;
            /** Format: int64 */
            totalWon: number;
            /** @enum {null|string} */
            voidCause: "BY_SITE" | "REPLACED" | "EXPIRED" | "PAYMENT_CANCELLED" | "PAYMENT_FAILED" | "BUYER_LEFT" | null;
            voidReason: null | string;
            /** Format: date-time */
            voidedAt: null | string;
            voidedBy: null | string;
            withdrawals: components["schemas"]["AdminWithdrawalSummary"][];
        };
        AdminOrderSummary: {
            buyerEmailMasked: null | string;
            cancelFailed: boolean;
            checkingPayment: boolean;
            /** Format: date-time */
            confirmedAt: null | string;
            /** Format: int32 */
            cycleNo: number | null;
            firstItem: string;
            followupFailed: boolean;
            /** Format: int64 */
            id: number;
            /** Format: int32 */
            itemCount: number;
            orderNumber: string;
            /** Format: int64 */
            paidWon: number;
            /** Format: date-time */
            payableUntil: null | string;
            /** Format: date-time */
            placedAt: string;
            /** Format: int64 */
            refundedWon: number;
            /** @enum {string} */
            status: "PENDING" | "CONFIRMED" | "COMPLETED" | "VOID" | "CANCELLED";
            /** Format: int64 */
            subscriptionId: number | null;
            /** Format: int64 */
            totalWon: number;
            withdrawalOpen: boolean;
        };
        AdminPayment: {
            /** Format: int64 */
            amountWon: number;
            approvalNumber: null | string;
            /** Format: date-time */
            approvedAt: null | string;
            attemptRef: string;
            /** Format: int64 */
            capturedWon: number | null;
            /** Format: date-time */
            closedAt: null | string;
            /** Format: date-time */
            createdAt: string;
            /** @enum {null|string} */
            failure: "REJECTED" | "BUYER_CANCELLED" | "WINDOW_EXPIRED" | "PROVIDER_ERROR" | "OTHER" | null;
            failureCode: null | string;
            failureText: null | string;
            /** Format: int64 */
            id: number;
            /** Format: int32 */
            installmentMonths: number | null;
            /** Format: date-time */
            lastCheckedAt: null | string;
            /** @enum {null|string} */
            method: "CARD" | null;
            /** @enum {string} */
            origin: "CHECKOUT" | "RECURRING";
            partiallyRefundable: boolean | null;
            provider: string;
            providerPaymentId: null | string;
            /** Format: int64 */
            refundPendingWon: number;
            /** Format: int64 */
            refundedWon: number;
            /** @enum {string} */
            status: "READY" | "CONFIRMING" | "PAID" | "FAILED" | "UNKNOWN" | "EXPIRED";
        };
        AdminPriceChange: {
            /** Format: date-time */
            announcedAt: string;
            announcedBy: null | string;
            /** Format: int32 */
            consented: number;
            /** Format: int32 */
            declined: number;
            /** Format: date */
            effectiveOn: string;
            /** Format: int64 */
            id: number;
            /** Format: int32 */
            lapsed: number;
            /** Format: int64 */
            newPriceWon: number;
            /** Format: int32 */
            pending: number;
            reason: null | string;
            siteItemReference: null | string;
            /** Format: int32 */
            targets: number;
            /** @enum {string} */
            withoutConsent: "END" | "KEEP_PRICE";
        };
        AdminPriceConsent: {
            /** Format: int32 */
            appliesCycleNo: number;
            /** Format: date */
            appliesOn: string;
            introEnded: boolean;
            /** Format: int64 */
            newPriceWon: number;
            /** Format: date */
            postponedFrom: null | string;
            /** Format: int64 */
            priceChangeId: number;
            /** Format: date-time */
            requestFailedAt: null | string;
            /** Format: date-time */
            respondedAt: null | string;
            /** @enum {string} */
            status: "PENDING" | "CONSENTED" | "DECLINED" | "LAPSED" | "NOT_REQUIRED";
        };
        AdminRefund: {
            actor: string;
            /** Format: int64 */
            amountWon: number;
            /** Format: date-time */
            completedAt: null | string;
            /** Format: int64 */
            confirmableWon: number | null;
            correctable: boolean;
            /** Format: int64 */
            correctedAmountWon: number | null;
            /** Format: date-time */
            correctedAt: null | string;
            /** @enum {null|string} */
            correctedBasis: "ENTRY_MISTAKE" | "PARTIAL_USE" | "RETURN_COST_AGREED" | "INITIAL_SHIPPING" | "OTHER" | "SUPPLIED" | "AGREED_WITH_BUYER" | "REFUNDED_BEFORE_RESTORE" | null;
            correctedBy: null | string;
            correctedReason: null | string;
            /** Format: int64 */
            correctedSuccessorId: number | null;
            delayInterestMethod: null | string;
            /** Format: date */
            delayInterestPaidOn: null | string;
            /** Format: int64 */
            delayInterestWon: number | null;
            /** Format: date-time */
            dismissedAt: null | string;
            dismissedBy: null | string;
            dismissedReason: null | string;
            dismissible: boolean;
            /** Format: date */
            dueOn: null | string;
            failureCategory: null | string;
            failureText: null | string;
            followupError: null | string;
            /** Format: int64 */
            goodsAmountWon: number | null;
            /** Format: date */
            goodsDueOn: null | string;
            /** Format: int64 */
            id: number;
            /** Format: int64 */
            manualAmountWon: number | null;
            manualMethod: null | string;
            manuallyReplaceable: boolean;
            /** Format: int64 */
            orderId: number;
            orderNumber: string;
            origin: string;
            providerMatch: null | string;
            /** @enum {string} */
            reason: "WITHDRAWAL" | "MISMATCH" | "SUPPLY_IMPOSSIBLE" | "MINOR_CANCEL" | "AGREEMENT" | "AUTO_CANCEL" | "PAYMENT_CANCEL" | "SUBSCRIPTION_CANCEL" | "OTHER";
            reasonText: null | string;
            /** Format: date-time */
            requestedAt: string;
            /** Format: date-time */
            restoreMatchedAt: null | string;
            retryable: boolean;
            /** @enum {string} */
            status: "REQUESTED" | "SUCCEEDED" | "FAILED" | "UNKNOWN";
            /** Format: int64 */
            withdrawalId: number | null;
        };
        AdminSubscriptionDetail: {
            /** @enum {null|string} */
            cancelChoice: "PERIOD_END" | "IMMEDIATE_REFUND" | null;
            cancelReason: null | string;
            /** Format: date-time */
            cancelRequestedAt: null | string;
            cancelRequestedBy: null | string;
            cancellation: components["schemas"]["CancellationPage"];
            cycles: components["schemas"]["SubscriptionCycle"][];
            developmentActions: boolean;
            /** Format: date-time */
            inquiryFailedAt: null | string;
            /** Format: int32 */
            introCycles: number;
            /** @enum {string} */
            introWithoutConsent: "END" | "KEEP_PRICE";
            /** Format: int64 */
            memberId: number | null;
            paymentMethod: null | string;
            priceConsents: components["schemas"]["AdminPriceConsent"][];
            refundCheck: components["schemas"]["RefundCheck"] | null;
            /** Format: int64 */
            regularPriceWon: number;
            restoreReview: components["schemas"]["RestoreReview"] | null;
            revokeFailed: boolean;
            summary: components["schemas"]["AdminSubscriptionSummary"];
        };
        AdminSubscriptionSummary: {
            /** Format: int64 */
            amountWon: number;
            buyerEmailMasked: null | string;
            /** Format: int32 */
            chargeFailures: number;
            /** Format: int32 */
            currentCycleNo: number;
            /** Format: date */
            currentPeriodEnd: string;
            /** Format: date */
            currentPeriodStart: string;
            /** Format: int32 */
            cycleCount: number;
            /** @enum {string} */
            cycleUnit: "MONTH" | "YEAR";
            /** @enum {null|string} */
            endReason: "BUYER_PERIOD_END" | "BUYER_REFUND" | "SELLER" | "PAYMENT_FAILED" | "NO_CONSENT" | "MEMBER_LEFT" | "WITHDRAWAL" | null;
            /** Format: date-time */
            endedAt: null | string;
            /** Format: int64 */
            firstOrderId: number;
            firstOrderNumber: string;
            /** Format: int64 */
            id: number;
            name: string;
            /** Format: date */
            nextChargeOn: null | string;
            /** Format: int64 */
            nextChargeWon: number | null;
            /** Format: date */
            nextRetryOn: null | string;
            refundCheckNeeded: boolean;
            /** @enum {null|string} */
            restoreReview: "AMOUNT_MISMATCH" | "REFUNDED" | "MULTIPLE" | "ATTEMPTS_EXHAUSTED" | null;
            /** @enum {string} */
            status: "ACTIVE" | "PAYMENT_FAILED" | "CANCEL_SCHEDULED" | "ENDED";
        };
        AdminWithdrawalDetail: {
            /** @enum {null|string} */
            acceptedGround: "CHANGE_OF_MIND" | "NOT_AS_AGREED" | null;
            acceptedGroundReason: null | string;
            /** Format: int64 */
            acceptedRefundWon: number | null;
            charges: components["schemas"]["OrderChargeItem"][];
            contactEmail: null | string;
            contactName: null | string;
            /** Format: date-time */
            decidedAt: null | string;
            decidedBy: null | string;
            /** Format: int64 */
            delayInterestWon: number | null;
            deliveryError: null | string;
            /** Format: date-time */
            deliveryFailedAt: null | string;
            detail: null | string;
            items: components["schemas"]["AdminWithdrawalItem"][];
            /** Format: date */
            knownOn: null | string;
            lines: components["schemas"]["OrderLineItem"][];
            /** Format: int64 */
            paidWon: number;
            /** Format: int64 */
            refundPendingWon: number;
            /** Format: int64 */
            refundableWon: number;
            /** Format: int64 */
            refundedWon: number;
            refunds: components["schemas"]["AdminRefund"][];
            registeredBy: string;
            returnCost: components["schemas"]["OrderReturnCost"] | null;
            /** @enum {null|string} */
            shortfallBasis: "PARTIAL_USE" | "RETURN_COST_AGREED" | "INITIAL_SHIPPING" | "OTHER" | null;
            shortfallOptions: components["schemas"]["ShortfallOption"][];
            shortfallReason: null | string;
            summary: components["schemas"]["AdminWithdrawalSummary"];
        };
        AdminWithdrawalItem: {
            item: components["schemas"]["WithdrawalItem"];
            ordinaryRejection: components["schemas"]["OrdinaryRejection"] | null;
            rejectionOptions: components["schemas"]["RejectionOption"][];
        };
        AdminWithdrawalSummary: {
            /** Format: int32 */
            businessDaysLeft: number | null;
            /** @enum {string} */
            channel: "SCREEN" | "EMAIL" | "POST" | "PHONE" | "OTHER";
            /** Format: date-time */
            closedAt: null | string;
            /** Format: date */
            declaredOn: string;
            deliveryFailed: boolean;
            /** @enum {string} */
            ground: "CHANGE_OF_MIND" | "NOT_AS_AGREED";
            /** Format: int64 */
            id: number;
            /** Format: int64 */
            orderId: number;
            orderNumber: string;
            partlyRejected: boolean;
            /** Format: date-time */
            receivedAt: string;
            /** Format: date */
            refundDueOn: null | string;
            /** @enum {string} */
            refundDueRule: "FROM_RETURN" | "FROM_DECLARATION" | "MIXED";
            refundDueUnknown: boolean;
            /** Format: date */
            returnedOn: null | string;
            /** @enum {string} */
            status: "REQUESTED" | "ACCEPTED" | "REJECTED" | "CANCELLED_BY_BUYER";
        };
        CancellationOption: {
            calculation: components["schemas"]["RefundCalculation"] | null;
            /** @enum {string} */
            choice: "PERIOD_END" | "IMMEDIATE_REFUND";
            /** Format: date */
            endsOn: string;
            /** Format: int64 */
            refundWon: number;
        };
        CancellationPage: {
            options: components["schemas"]["CancellationOption"][];
            settingsDecided: boolean;
            /** Format: int64 */
            subscriptionId: number;
        };
        ConfirmationNotice: {
            checkbox: boolean;
            item: string;
            /** Format: int32 */
            lineSeq: number | null;
            text: string;
            textHash: string;
        };
        ConfirmedNotice: {
            item: string;
            /** Format: int32 */
            lineSeq: number | null;
            textHash: string;
        };
        ContractDelivery: {
            /** Format: date-time */
            createdAt: string;
            /** Format: date-time */
            deliveryFailedAt: null | string;
            locale: string;
            sellerAddressIncluded: boolean;
            /** Format: date-time */
            sentAt: null | string;
        };
        ContractDocumentView: {
            /** Format: date-time */
            createdAt: string;
            /** Format: date-time */
            deliveryFailedAt: null | string;
            locale: string;
            rewritten: boolean;
            /** Format: date-time */
            sentAt: null | string;
            text: string;
        };
        CorrectionBasisOption: {
            /** @enum {string} */
            basis: "ENTRY_MISTAKE" | "PARTIAL_USE" | "RETURN_COST_AGREED" | "INITIAL_SHIPPING" | "OTHER" | "SUPPLIED" | "AGREED_WITH_BUYER" | "REFUNDED_BEFORE_RESTORE";
            guide: string;
            label: string;
            refusal: null | string;
            selectable: boolean;
            zeroAllowed: boolean;
            zeroRefusal: null | string;
        };
        CorrectionManual: {
            /** Format: int64 */
            delayInterestWon: number | null;
            method: string;
            /** Format: date */
            refundedOn: string;
        };
        CorrectionOptions: {
            bases: components["schemas"]["CorrectionBasisOption"][];
            /** Format: int64 */
            beforeWon: number;
            buyerEmailKnown: boolean;
            cardPaid: boolean;
            closingRefundIds: number[];
            /** Format: int64 */
            delayInterestWon: number | null;
            /** Format: date */
            dueOn: null | string;
            /** Format: int64 */
            goodsAmountWon: number | null;
            /** Format: date */
            goodsDueOn: null | string;
            /** Format: int64 */
            orderId: number;
            /** Format: int64 */
            owedWon: number;
            /** Format: int64 */
            paidWon: number;
            /** Format: int64 */
            refundId: number;
            /** Format: int64 */
            refundableWon: number;
            /** Format: int64 */
            refundedWon: number;
            requestSupported: boolean;
            withdrawal: components["schemas"]["CorrectionWithdrawal"] | null;
        };
        CorrectionRequest: {
            /** Format: int64 */
            amountWon: number;
            /** @enum {string} */
            basis: "ENTRY_MISTAKE" | "PARTIAL_USE" | "RETURN_COST_AGREED" | "INITIAL_SHIPPING" | "OTHER" | "SUPPLIED" | "AGREED_WITH_BUYER" | "REFUNDED_BEFORE_RESTORE";
            manual?: components["schemas"]["CorrectionManual"] | null;
            /** Format: int64 */
            owedWon: number;
            reason: string;
            /** @enum {null|string} */
            settlement?: "REQUEST" | "MANUAL" | null;
        };
        CorrectionResult: {
            buyerNotified: boolean;
            corrected: components["schemas"]["AdminRefund"];
            successor: components["schemas"]["AdminRefund"] | null;
        };
        CorrectionWithdrawal: {
            /** @enum {string} */
            acceptedGround: "CHANGE_OF_MIND" | "NOT_AS_AGREED";
            /** Format: int64 */
            acceptedRefundWon: number;
            /** Format: int64 */
            fullWon: number;
            /** Format: int64 */
            id: number;
            /** Format: int64 */
            leastWon: number;
            /** @enum {null|string} */
            shortfallBasis: "PARTIAL_USE" | "RETURN_COST_AGREED" | "INITIAL_SHIPPING" | "OTHER" | null;
            shortfallReason: null | string;
        };
        DateAdvanceRequest: {
            /** Format: int32 */
            days: number;
        };
        DelayInterestPaymentRequest: {
            method: string;
            /** Format: date */
            paidOn: string;
        };
        LaunchPath: {
            launchPath: string;
        };
        ManualRefundCreateRequest: {
            /** Format: int64 */
            amountWon: number;
            /** Format: int64 */
            delayInterestWon?: number | null;
            method: string;
            /** Format: int64 */
            orderId: number;
            /** @enum {string} */
            reason: "WITHDRAWAL" | "MISMATCH" | "SUPPLY_IMPOSSIBLE" | "MINOR_CANCEL" | "AGREEMENT" | "AUTO_CANCEL" | "PAYMENT_CANCEL" | "SUBSCRIPTION_CANCEL" | "OTHER";
            reasonText?: null | string;
            /** Format: date */
            refundedOn: string;
        };
        ManualReplacementRequest: {
            /** Format: int64 */
            amountWon: number;
            /** Format: int64 */
            delayInterestWon?: number | null;
            method: string;
            /** Format: date */
            refundedOn: string;
        };
        MemberPrincipal: {
            /** Format: int64 */
            id: number;
            /** Format: date-time */
            idleExpiresAt: string;
            keepLogin: boolean;
            locale: string;
            /** Format: date-time */
            maxExpiresAt: string;
            nickname: string;
            /** Format: int64 */
            sessionId: number;
        };
        MyOrderDetail: {
            buyer: components["schemas"]["OrderContact"];
            charges: components["schemas"]["OrderChargeItem"][];
            /** Format: date-time */
            completedAt: null | string;
            /** Format: date-time */
            confirmedAt: null | string;
            contractAvailable: boolean;
            /** Format: int32 */
            cycleNo: number | null;
            lines: components["schemas"]["OrderLineItem"][];
            orderNumber: string;
            paid: components["schemas"]["MyPayment"] | null;
            /** Format: date-time */
            payableUntil: null | string;
            /** @enum {string} */
            payment: "NOT_REQUIRED" | "NOT_STARTED" | "WAITING" | "CHECKING" | "PROCESSING" | "CANCELLING" | "DONE" | "FAILED" | "REFUSED_BY_SITE" | "ORDER_CHANGED" | "ORDER_ENDED";
            /** Format: date-time */
            placedAt: string;
            recipient: components["schemas"]["OrderContact"] | null;
            recurring: components["schemas"]["OrderRecurring"] | null;
            refundCorrections: components["schemas"]["MyRefundCorrection"][];
            /** Format: int64 */
            refundedWon: number;
            refunds: components["schemas"]["MyRefund"][];
            replacedBy: null | string;
            returnCost: components["schemas"]["OrderReturnCost"] | null;
            /** @enum {string} */
            status: "PENDING" | "CONFIRMED" | "COMPLETED" | "VOID" | "CANCELLED";
            /** Format: int64 */
            subscriptionId: number | null;
            /** Format: int64 */
            totalWon: number;
            /** @enum {null|string} */
            voidCause: "BY_SITE" | "REPLACED" | "EXPIRED" | "PAYMENT_CANCELLED" | "PAYMENT_FAILED" | "BUYER_LEFT" | null;
            withdrawal: components["schemas"]["MyWithdrawalInfo"] | null;
        };
        MyOrderSummary: {
            /** Format: int32 */
            cycleNo: number | null;
            firstItem: string;
            /** Format: int32 */
            itemCount: number;
            orderNumber: string;
            /** Format: date-time */
            payableUntil: null | string;
            /** @enum {string} */
            payment: "NOT_REQUIRED" | "NOT_STARTED" | "WAITING" | "CHECKING" | "PROCESSING" | "CANCELLING" | "DONE" | "FAILED" | "REFUSED_BY_SITE" | "ORDER_CHANGED" | "ORDER_ENDED";
            /** Format: date-time */
            placedAt: string;
            /** Format: int64 */
            refundedWon: number;
            /** @enum {string} */
            status: "PENDING" | "CONFIRMED" | "COMPLETED" | "VOID" | "CANCELLED";
            /** Format: int64 */
            subscriptionId: number | null;
            /** Format: int64 */
            totalWon: number;
        };
        MyPayment: {
            /** Format: int64 */
            amountWon: number;
            approvalNumber: null | string;
            /** Format: date-time */
            approvedAt: null | string;
            /** Format: int32 */
            installmentMonths: number | null;
            /** @enum {null|string} */
            method: "CARD" | null;
        };
        MyPriceChange: {
            /** Format: date */
            answerFrom: string;
            answerable: boolean;
            /** Format: date */
            appliesOn: string;
            /** Format: int64 */
            currentPriceWon: number;
            /** Format: int64 */
            id: number;
            introEnded: boolean;
            /** Format: int64 */
            newPriceWon: number;
            paymentMethod: null | string;
            paymentMethodRequired: boolean;
            /** Format: date */
            respondBy: null | string;
            /** @enum {string} */
            status: "PENDING" | "CONSENTED" | "DECLINED" | "LAPSED" | "NOT_REQUIRED";
            text: string;
            textHash: string;
            /** @enum {string} */
            withoutConsent: "END" | "KEEP_PRICE";
        };
        MyRefund: {
            /** Format: int64 */
            amountWon: number;
            completed: boolean;
            /** Format: date-time */
            completedAt: null | string;
            /** Format: date-time */
            requestedAt: string;
        };
        MyRefundCorrection: {
            /** @enum {string} */
            basis: "ENTRY_MISTAKE" | "PARTIAL_USE" | "RETURN_COST_AGREED" | "INITIAL_SHIPPING" | "OTHER" | "SUPPLIED" | "AGREED_WITH_BUYER" | "REFUNDED_BEFORE_RESTORE";
            /** Format: int64 */
            beforeWon: number;
            /** Format: date-time */
            correctedAt: string;
            reason: string;
            /** Format: int64 */
            refundedWon: number;
            /** Format: int64 */
            totalWon: number;
        };
        MySubscriptionDetail: {
            /** @enum {null|string} */
            cancelChoice: "PERIOD_END" | "IMMEDIATE_REFUND" | null;
            /** Format: date-time */
            cancelRequestedAt: null | string;
            cycles: components["schemas"]["SubscriptionCycle"][];
            /** Format: date */
            nextRetryOn: null | string;
            paymentMethod: null | string;
            /** @enum {null|string} */
            paymentMethodFailure: "REJECTED" | "BUYER_CANCELLED" | "WINDOW_EXPIRED" | "PROVIDER_ERROR" | "OTHER" | null;
            priceChange: components["schemas"]["MyPriceChange"] | null;
            summary: components["schemas"]["MySubscriptionSummary"];
        };
        MySubscriptionSummary: {
            /** Format: int64 */
            amountWon: number;
            consentRequested: boolean;
            /** Format: date */
            currentPeriodEnd: string;
            /** Format: date */
            currentPeriodStart: string;
            /** Format: int32 */
            cycleCount: number;
            /** @enum {string} */
            cycleUnit: "MONTH" | "YEAR";
            /** @enum {null|string} */
            endReason: "BUYER_PERIOD_END" | "BUYER_REFUND" | "SELLER" | "PAYMENT_FAILED" | "NO_CONSENT" | "MEMBER_LEFT" | "WITHDRAWAL" | null;
            /** Format: date-time */
            endedAt: null | string;
            /** Format: int64 */
            id: number;
            name: string;
            /** Format: date */
            nextChargeOn: null | string;
            /** Format: int64 */
            nextChargeWon: number | null;
            /** @enum {string} */
            status: "ACTIVE" | "PAYMENT_FAILED" | "CANCEL_SCHEDULED" | "ENDED";
        };
        MyWithdrawal: {
            /** @enum {null|string} */
            acceptedGround: "CHANGE_OF_MIND" | "NOT_AS_AGREED" | null;
            acceptedGroundReason: null | string;
            /** Format: int64 */
            acceptedRefundWon: number | null;
            /** Format: date-time */
            closedAt: null | string;
            corrections: components["schemas"]["MyRefundCorrection"][];
            /** Format: date-time */
            decidedAt: null | string;
            /** Format: date */
            declaredOn: string;
            /** @enum {string} */
            ground: "CHANGE_OF_MIND" | "NOT_AS_AGREED";
            /** Format: int64 */
            id: number;
            items: components["schemas"]["WithdrawalItem"][];
            partlyRejected: boolean;
            /** Format: date-time */
            receivedAt: string;
            /** Format: date */
            refundDueOn: null | string;
            /** @enum {string} */
            refundDueRule: "FROM_RETURN" | "FROM_DECLARATION" | "MIXED";
            refundDueUnknown: boolean;
            /** Format: date */
            returnedOn: null | string;
            /** @enum {null|string} */
            shortfallBasis: "PARTIAL_USE" | "RETURN_COST_AGREED" | "INITIAL_SHIPPING" | "OTHER" | null;
            shortfallReason: null | string;
            /** @enum {string} */
            status: "REQUESTED" | "ACCEPTED" | "REJECTED" | "CANCELLED_BY_BUYER";
        };
        MyWithdrawalInfo: {
            available: components["schemas"]["WithdrawalQuantity"][];
            open: boolean;
            requests: components["schemas"]["MyWithdrawal"][];
            restrictedLines: number[];
            /** Format: date */
            until: null | string;
            /** Format: date */
            untilNotAsAgreed: null | string;
        };
        OrderActions: {
            cancelPayment: boolean;
            checkPayment: boolean;
            refund: boolean;
            resendContract: boolean;
            retry: boolean;
            supply: boolean;
        };
        OrderChargeItem: {
            /** Format: int64 */
            amountWon: number;
            /** @enum {string} */
            kind: "SHIPPING" | "EXTRA" | "DISCOUNT";
            label: string;
        };
        OrderConfirmRequest: {
            confirmed: components["schemas"]["ConfirmedNotice"][];
        };
        OrderConfirmResult: {
            confirmed: boolean;
            launchPath: null | string;
        };
        OrderConfirmationPage: {
            /** @enum {string} */
            action: "CONFIRM" | "PAY" | "UNAVAILABLE";
            buyer: components["schemas"]["OrderContact"];
            charges: components["schemas"]["OrderChargeItem"][];
            lines: components["schemas"]["OrderLineItem"][];
            notices: components["schemas"]["ConfirmationNotice"][];
            orderNumber: string;
            /** Format: date-time */
            payableUntil: null | string;
            recipient: components["schemas"]["OrderContact"] | null;
            recurring: components["schemas"]["OrderRecurring"] | null;
            /** Format: int32 */
            termsVersion: number | null;
            /** Format: int64 */
            totalWon: number;
        };
        OrderContact: {
            address: null | string;
            email: null | string;
            name: null | string;
            phone: null | string;
        };
        OrderFailure: {
            /** Format: int32 */
            count: number;
            error: null | string;
            /** Format: date-time */
            failedAt: null | string;
        };
        OrderLineItem: {
            /** Format: int64 */
            amountWon: number;
            info: components["schemas"]["OrderLineLabel"][];
            /** @enum {string} */
            kind: "NONE" | "GOODS" | "DIGITAL" | "SERVICE";
            name: string;
            option: null | string;
            /** Format: int32 */
            quantity: number;
            /** Format: int32 */
            seq: number;
            /** Format: date-time */
            suppliedAt: null | string;
            /** Format: date-time */
            supplyStartedAt: null | string;
            supplyTerms: null | string;
            /** Format: int64 */
            unitPriceWon: number;
            /** Format: int32 */
            withdrawalDays: number;
            /** @enum {null|string} */
            withdrawalLimit: "USED" | "TIME_PASSED" | "PACKAGE_OPENED" | null;
            /** @enum {string} */
            withdrawalRule: "UNRESTRICTED" | "MADE_TO_ORDER" | "SERVICE_ONCE_STARTED" | "DIGITAL_ONCE_STARTED" | "CONDITIONAL";
            /** Format: int32 */
            withdrawnQuantity: number;
        };
        OrderLineLabel: {
            label: string;
            value: string;
        };
        OrderRecurring: {
            cancellationChoices: ("PERIOD_END" | "IMMEDIATE_REFUND")[];
            /** Format: int32 */
            cycleCount: number;
            /** @enum {string} */
            cycleUnit: "MONTH" | "YEAR";
            /** Format: int32 */
            introCycles: number;
            /** Format: date */
            nextChargeOn: null | string;
            /** Format: date */
            regularChargeOn: null | string;
            /** Format: int64 */
            regularPriceWon: number;
            /** @enum {string} */
            withoutConsent: "END" | "KEEP_PRICE";
        };
        OrderReturnCost: {
            /** Format: int64 */
            amountWon: number | null;
            /** @enum {string} */
            kind: "BUYER_AMOUNT" | "BUYER_METHOD" | "SELLER";
            method: null | string;
        };
        OrderSupplyRequest: {
            /** Format: date-time */
            at: string;
            completed: boolean;
            /** Format: int32 */
            lineSeq?: number | null;
        };
        OrdinaryRejection: {
            /** @enum {null|string} */
            decided: "PERIOD_PASSED" | "DAMAGED_BY_BUYER" | "USED" | "TIME_PASSED" | "PACKAGE_OPENED" | "SUPPLY_STARTED" | "MADE_TO_ORDER" | "AS_AGREED" | null;
            options: components["schemas"]["RejectionOption"][];
        };
        PageResponseAdminOrderSummary: {
            items: components["schemas"]["AdminOrderSummary"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponseAdminPriceChange: {
            items: components["schemas"]["AdminPriceChange"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponseAdminRefund: {
            items: components["schemas"]["AdminRefund"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponseAdminSubscriptionSummary: {
            items: components["schemas"]["AdminSubscriptionSummary"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponseAdminWithdrawalSummary: {
            items: components["schemas"]["AdminWithdrawalSummary"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponseMyOrderSummary: {
            items: components["schemas"]["MyOrderSummary"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PaymentCancelRequest: {
            reason: string;
        };
        PaymentStatusView: {
            enrollmentFailed: boolean;
            /** @enum {null|string} */
            failure: "REJECTED" | "BUYER_CANCELLED" | "WINDOW_EXPIRED" | "PROVIDER_ERROR" | "OTHER" | null;
            reason: null | string;
            replacedBy: null | string;
            /** @enum {string} */
            state: "NOT_REQUIRED" | "NOT_STARTED" | "WAITING" | "CHECKING" | "PROCESSING" | "CANCELLING" | "DONE" | "FAILED" | "REFUSED_BY_SITE" | "ORDER_CHANGED" | "ORDER_ENDED";
        };
        PriceChangeCreateRequest: {
            /** Format: date */
            effectiveOn: string;
            /** Format: int32 */
            expectedTargets: number;
            /** Format: int64 */
            newPriceWon: number;
            reason: string;
            siteItemReference?: null | string;
            subscriptionIds?: number[] | null;
            /** @enum {string} */
            withoutConsent: "END" | "KEEP_PRICE";
        };
        PriceChangePreview: {
            /** Format: int32 */
            cancelScheduled: number;
            /** Format: int32 */
            consentRequired: number;
            /** Format: int32 */
            ended: number;
            groups: components["schemas"]["PriceChangePreviewGroup"][];
            /** Format: int32 */
            postponed: number;
            /** Format: int32 */
            sameAmount: number;
            /** Format: int32 */
            targets: number;
        };
        PriceChangePreviewGroup: {
            /** Format: int32 */
            count: number;
            /** Format: date */
            firstAppliesOn: string;
            /** Format: date */
            lastAppliesOn: string;
            name: string;
            /** Format: int64 */
            oldWon: number;
        };
        PriceChangePreviewRequest: {
            /** Format: date */
            effectiveOn: string;
            /** Format: int64 */
            newPriceWon: number;
            reason: string;
            siteItemReference?: null | string;
            subscriptionIds?: number[] | null;
            /** @enum {string} */
            withoutConsent: "END" | "KEEP_PRICE";
        };
        PriceConsentRequest: {
            textHash: string;
        };
        PriceConsentResult: {
            launchPath: null | string;
            /** @enum {string} */
            status: "PENDING" | "CONSENTED" | "DECLINED" | "LAPSED" | "NOT_REQUIRED";
        };
        RefundCalculation: {
            cancelDayUsed: boolean;
            /** Format: int64 */
            paidWon: number;
            /** Format: int32 */
            periodDays: number;
            /** Format: int64 */
            refundedWon: number;
            roundedUp: boolean;
            /** Format: int32 */
            usedDays: number;
        };
        RefundCheck: {
            /** Format: date-time */
            checkedAt: null | string;
            checkedBy: null | string;
            /** @enum {null|string} */
            decision: "REQUESTED" | "CONFIRMED" | null;
            foundPayments: components["schemas"]["RestoreReviewPayment"][];
            /** Format: int64 */
            orderId: number;
            orderNumber: string;
            /** Format: int64 */
            refundWon: number;
            /** Format: date-time */
            since: string;
        };
        RefundCheckRequest: {
            /** @enum {string} */
            decision: "REQUESTED" | "CONFIRMED";
            /** Format: int64 */
            refundWon?: number | null;
        };
        RefundCreateRequest: {
            /** Format: int64 */
            amountWon: number;
            /** Format: int64 */
            orderId: number;
            /** @enum {string} */
            reason: "WITHDRAWAL" | "MISMATCH" | "SUPPLY_IMPOSSIBLE" | "MINOR_CANCEL" | "AGREEMENT" | "AUTO_CANCEL" | "PAYMENT_CANCEL" | "SUBSCRIPTION_CANCEL" | "OTHER";
            reasonText?: null | string;
        };
        RefundDismissalRequest: {
            reason: string;
        };
        RejectionOption: {
            /** @enum {string} */
            basis: "PERIOD_PASSED" | "DAMAGED_BY_BUYER" | "USED" | "TIME_PASSED" | "PACKAGE_OPENED" | "SUPPLY_STARTED" | "MADE_TO_ORDER" | "AS_AGREED";
            guide: null | string;
            reason: null | string;
            selectable: boolean;
        };
        RelatedOrder: {
            /** Format: int64 */
            id: number;
            orderNumber: string;
            /** Format: date-time */
            placedAt: string;
            /** @enum {string} */
            status: "PENDING" | "CONFIRMED" | "COMPLETED" | "VOID" | "CANCELLED";
            /** Format: int64 */
            totalWon: number;
        };
        RestoreHold: {
            /** Format: int32 */
            adopted: number;
            /** Format: date-time */
            detectedAt: null | string;
            held: boolean;
            /** Format: date-time */
            logUntil: null | string;
            /** Format: int32 */
            matchedRefunds: number;
            /** Format: int32 */
            refundChecks: number;
            /** Format: date-time */
            releasedAt: null | string;
            releasedBy: null | string;
            /** Format: int32 */
            reviews: number;
            /** @enum {null|string} */
            source: "REPLAY" | "MARK" | "PROVIDER" | null;
            /** Format: int32 */
            unappliedRefunds: number;
            /** Format: int32 */
            waiting: number;
        };
        RestoreNotice: {
            /** Format: date-time */
            detectedAt: null | string;
            held: boolean;
            /** Format: date-time */
            logUntil: null | string;
            /** Format: date-time */
            lostSince: null | string;
            /** Format: int32 */
            matchedRefunds: number;
            releasable: boolean;
            /** Format: date-time */
            releasedAt: null | string;
            releasedBy: null | string;
            /** @enum {null|string} */
            source: "REPLAY" | "MARK" | "PROVIDER" | null;
            /** Format: int32 */
            stoppedRefunds: number;
            unapplied: components["schemas"]["UnappliedRefund"][];
        };
        RestoreReleaseRequest: {
            confirmed: boolean;
            /** Format: date-time */
            detectedAt: string;
        };
        RestoreReview: {
            clearable: boolean;
            /** Format: int32 */
            cycleNo: number;
            /** Format: int64 */
            expectedWon: number | null;
            payments: components["schemas"]["RestoreReviewPayment"][];
            /** @enum {string} */
            reason: "AMOUNT_MISMATCH" | "REFUNDED" | "MULTIPLE" | "ATTEMPTS_EXHAUSTED";
        };
        RestoreReviewPayment: {
            attemptRef: string;
            /** Format: int64 */
            paidWon: number;
            providerPaymentId: null | string;
            /** Format: int64 */
            refundedWon: number;
        };
        SellerCancelRequest: {
            reason: string;
            /** Format: int64 */
            refundWon: number;
        };
        ShortfallOption: {
            /** @enum {string} */
            basis: "PARTIAL_USE" | "RETURN_COST_AGREED" | "INITIAL_SHIPPING" | "OTHER";
            forNotAsAgreed: boolean;
            guide: string;
        };
        SubscriptionCancelRequest: {
            /** @enum {string} */
            choice: "PERIOD_END" | "IMMEDIATE_REFUND";
            /** Format: int64 */
            refundWon: number;
        };
        SubscriptionCycle: {
            /** Format: int64 */
            amountWon: number;
            /** Format: int32 */
            cycleNo: number;
            orderNumber: string;
            /** Format: date-time */
            paidAt: null | string;
            /** @enum {string} */
            status: "PENDING" | "CONFIRMED" | "COMPLETED" | "VOID" | "CANCELLED";
        };
        UnappliedRefund: {
            /** Format: int64 */
            amountWon: number;
            attemptRef: string;
            /** Format: int64 */
            id: number;
            orderNumber: string;
            /** @enum {string} */
            reason: "WITHDRAWAL" | "MISMATCH" | "SUPPLY_IMPOSSIBLE" | "MINOR_CANCEL" | "AGREEMENT" | "AUTO_CANCEL" | "PAYMENT_CANCEL" | "SUBSCRIPTION_CANCEL" | "OTHER";
            /** Format: date */
            refundedOn: string;
            /** @enum {string} */
            unapplied: "WAITING" | "NOT_FOUND" | "EXCEEDS";
        };
        WithdrawalAcceptRequest: {
            asChangeOfMind?: boolean | null;
            asChangeOfMindReason?: null | string;
            /** Format: int64 */
            refundWon: number;
            rejections?: components["schemas"]["WithdrawalItemRejection"][] | null;
            /** @enum {null|string} */
            shortfallBasis?: "PARTIAL_USE" | "RETURN_COST_AGREED" | "INITIAL_SHIPPING" | "OTHER" | null;
            shortfallReason?: null | string;
        };
        WithdrawalCreateRequest: {
            detail?: null | string;
            /** @enum {string} */
            ground: "CHANGE_OF_MIND" | "NOT_AS_AGREED";
            items?: components["schemas"]["WithdrawalQuantity"][] | null;
            /** Format: date */
            knownOn?: null | string;
        };
        WithdrawalItem: {
            /** Format: int32 */
            acceptedQuantity: number;
            /** Format: int32 */
            lineSeq: number;
            name: string;
            option: null | string;
            /** @enum {null|string} */
            ordinaryRejectionBasis: "PERIOD_PASSED" | "DAMAGED_BY_BUYER" | "USED" | "TIME_PASSED" | "PACKAGE_OPENED" | "SUPPLY_STARTED" | "MADE_TO_ORDER" | "AS_AGREED" | null;
            ordinaryRejectionReason: null | string;
            /** Format: int32 */
            quantity: number;
            /** Format: int32 */
            rejectedQuantity: number;
            /** @enum {null|string} */
            rejectionBasis: "PERIOD_PASSED" | "DAMAGED_BY_BUYER" | "USED" | "TIME_PASSED" | "PACKAGE_OPENED" | "SUPPLY_STARTED" | "MADE_TO_ORDER" | "AS_AGREED" | null;
            rejectionReason: null | string;
            /** Format: int64 */
            unitPriceWon: number;
        };
        WithdrawalItemRejection: {
            /** @enum {string} */
            basis: "PERIOD_PASSED" | "DAMAGED_BY_BUYER" | "USED" | "TIME_PASSED" | "PACKAGE_OPENED" | "SUPPLY_STARTED" | "MADE_TO_ORDER" | "AS_AGREED";
            /** Format: int32 */
            lineSeq: number;
            /** @enum {null|string} */
            ordinaryBasis: "PERIOD_PASSED" | "DAMAGED_BY_BUYER" | "USED" | "TIME_PASSED" | "PACKAGE_OPENED" | "SUPPLY_STARTED" | "MADE_TO_ORDER" | "AS_AGREED" | null;
            ordinaryReason: null | string;
            /** Format: int32 */
            quantity: number | null;
            reason: string;
        };
        WithdrawalQuantity: {
            /** Format: int32 */
            lineSeq: number;
            /** Format: int32 */
            quantity: number;
        };
        WithdrawalRegisterRequest: {
            /** @enum {string} */
            channel: "SCREEN" | "EMAIL" | "POST" | "PHONE" | "OTHER";
            /** Format: email */
            contactEmail?: null | string;
            contactName?: null | string;
            /** Format: date */
            declaredOn: string;
            detail?: null | string;
            /** @enum {string} */
            ground: "CHANGE_OF_MIND" | "NOT_AS_AGREED";
            items?: components["schemas"]["WithdrawalQuantity"][] | null;
            /** Format: date */
            knownOn?: null | string;
            /** Format: int64 */
            orderId: number;
        };
        WithdrawalRejectRequest: {
            rejections: components["schemas"]["WithdrawalItemRejection"][];
        };
        WithdrawalReturnedRequest: {
            /** Format: date */
            returnedOn: string;
        };
    };
    responses: never;
    parameters: never;
    requestBodies: never;
    headers: never;
    pathItems: never;
}
export type $defs = Record<string, never>;
export type operations = Record<string, never>;
