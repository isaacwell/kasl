// 만든 파일이다. 손으로 고치지 않는다.

export interface paths {
    "/api/admin/copyright-agent": {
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
                        "application/json": components["schemas"]["CopyrightAgentAdminView"];
                    };
                };
            };
        };
        put: {
            parameters: {
                query?: never;
                header?: never;
                path?: never;
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["CopyrightAgentUpdateRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["CopyrightAgentAdminView"];
                    };
                };
            };
        };
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/legal-requests": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query?: {
                    status?: "OPEN" | "CLOSED" | null;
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
                        "application/json": components["schemas"]["PageResponseLegalRequestView"];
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
                    "application/json": components["schemas"]["LegalRequestCreate"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["LegalRequestCreated"];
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
    "/api/admin/legal-requests/bases": {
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
                        "application/json": components["schemas"]["BasisView"][];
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
    "/api/admin/legal-requests/export": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query?: {
                    from?: null | string;
                    to?: null | string;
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
    "/api/admin/legal-requests/retention": {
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
                        "application/json": components["schemas"]["LegalRetentionView"];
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
    "/api/admin/legal-requests/with-files": {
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
                    "multipart/form-data": {
                        attachments?: string;
                        request: string;
                        requestDocuments?: string;
                    };
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["LegalRequestCreated"];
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
    "/api/admin/legal-requests/{id}": {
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
                        "application/json": components["schemas"]["LegalRequestView"];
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
    "/api/admin/legal-requests/{id}/actions": {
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
                    "application/json": components["schemas"]["LegalActionRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["LegalRequestView"];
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
    "/api/admin/legal-requests/{id}/author-info": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query: {
                    reason: string;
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
                        "application/json": components["schemas"]["AuthorInfoView"][];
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
    "/api/admin/legal-requests/{id}/contacts": {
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
                        "application/json": components["schemas"]["ContactView"][];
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
    "/api/admin/legal-requests/{id}/copies": {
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
                    "application/json": components["schemas"]["LegalCopyRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["LegalRequestView"];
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
    "/api/admin/legal-requests/{id}/files": {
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
                    "multipart/form-data": {
                        files: string;
                        /** @enum {string} */
                        kind: "REQUEST" | "RESUME_REQUEST" | "ATTACHMENT";
                    };
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["LegalRequestView"];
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
    "/api/admin/legal-requests/{id}/files/{fileId}": {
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
                    fileId: number;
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
                        "application/json": components["schemas"]["FileContent"];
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
    "/api/admin/legal-requests/{id}/retention-hold": {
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
                    "application/json": components["schemas"]["LegalRetentionHold"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["LegalRequestView"];
                    };
                };
            };
        };
        delete: {
            parameters: {
                query: {
                    version: number;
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
                        "application/json": components["schemas"]["LegalRequestView"];
                    };
                };
            };
        };
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/legal-requests/{id}/split": {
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
                    "application/json": components["schemas"]["LegalSplitRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["LegalRequestView"];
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
    "/api/admin/legal-requests/{id}/suspension": {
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
                    "application/json": components["schemas"]["LegalSuspensionRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["LegalRequestView"];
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
    "/api/admin/members": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query?: {
                    status?: "APPROVAL_PENDING" | "ACTIVE" | "SUSPENDED" | "GUARDIAN_REQUIRED" | null;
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
                        "application/json": components["schemas"]["PageResponseMemberSummary"];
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
    "/api/admin/members/invites": {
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
                        "application/json": components["schemas"]["MemberInviteView"][];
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
                    "application/json": components["schemas"]["MemberInviteRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content?: never;
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/members/invites/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete: {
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
                    content?: never;
                };
            };
        };
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/members/mail-limits/reset": {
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
                    "application/json": components["schemas"]["MemberMailLimitResetRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content?: never;
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/members/stats": {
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
                        "application/json": components["schemas"]["MemberStats"];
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
    "/api/admin/members/{id}": {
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
                        "application/json": components["schemas"]["MemberDetail"];
                    };
                };
            };
        };
        put?: never;
        post?: never;
        delete: {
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
                    "application/json": components["schemas"]["MemberForceWithdrawRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content?: never;
                };
            };
        };
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/members/{id}/approve": {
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
                    "application/json": components["schemas"]["MemberDecisionRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberDetail"];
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
    "/api/admin/members/{id}/reject": {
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
                    "application/json": components["schemas"]["MemberDecisionRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content?: never;
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/members/{id}/resume": {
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
                    "application/json": components["schemas"]["MemberDecisionRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberDetail"];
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
    "/api/admin/members/{id}/suspend": {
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
                    "application/json": components["schemas"]["MemberSuspendRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberDetail"];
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
    "/api/admin/members/{id}/terms-agreement/cancel": {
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
                    "application/json": components["schemas"]["MemberTermsCancelRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberDetail"];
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
    "/api/admin/members/{id}/two-step/disable": {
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
                    "application/json": components["schemas"]["MemberTwoStepDisableRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberDetail"];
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
    "/api/admin/members/{id}/under-14": {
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
                    "application/json": components["schemas"]["MemberReasonRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberDetail"];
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
    "/api/admin/members/{id}/under-14/revert": {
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
                    "application/json": components["schemas"]["MemberReasonRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberDetail"];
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
    "/api/admin/members/{id}/usage-notice": {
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
                        "application/json": components["schemas"]["MemberUsageNoticeAdminState"];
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
                    "application/json": components["schemas"]["MemberUsageNoticeProxyRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberUsageNoticeAdminState"];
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
    "/api/admin/privacy-incidents/{id}/member-notices": {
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
                    "application/json": components["schemas"]["MemberNoticeRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["PrivacyIncident"];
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
    "/api/admin/privacy-incidents/{id}/member-notices/preview": {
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
                    "application/json": components["schemas"]["MemberNoticeTargetRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberNoticePreview"];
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
    "/api/admin/usage-notices/member-mail": {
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
                        "application/json": components["schemas"]["MemberUsageNoticePreview"];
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
                    "application/json": components["schemas"]["MemberUsageNoticeRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["UsageNoticeRecord"];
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
    "/api/admin/usage-notices/member-mail/preview-mail": {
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
                    "application/json": components["schemas"]["MemberUsageNoticeMailRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberUsageNoticeMails"];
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
    "/api/admin/usage-notices/member-mail/test-send": {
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
                    "application/json": components["schemas"]["MemberUsageNoticeMailRequest"];
                };
            };
            responses: {
                /** @description No Content */
                204: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content?: never;
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/auth/guardian/start": {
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
                    "application/json": components["schemas"]["MemberGuardianStartRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberIdentityStart"];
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
    "/api/member/auth/guardian/verify": {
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
                    "application/json": components["schemas"]["MemberGuardianVerifyRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberGuardianResult"];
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
    "/api/member/auth/invite/accept": {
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
                    "application/json": components["schemas"]["MemberInviteAcceptRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content?: never;
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/auth/invite/check": {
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
                    "application/json": components["schemas"]["MemberTokenRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberInviteInfo"];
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
    "/api/member/auth/login": {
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
                    "application/json": components["schemas"]["MemberLoginRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberMe"];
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
    "/api/member/auth/logout": {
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
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content?: never;
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/auth/passkey/options": {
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
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberPasskeyOptions"];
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
    "/api/member/auth/passkey/verify": {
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
                    "application/json": components["schemas"]["MemberPasskeyLoginRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberMe"];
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
    "/api/member/auth/password-reset/check": {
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
                    "application/json": components["schemas"]["MemberTokenRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberResetCheck"];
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
    "/api/member/auth/password-reset/confirm": {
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
                    "application/json": components["schemas"]["MemberPasswordResetRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content?: never;
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/auth/password-reset/request": {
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
                    "application/json": components["schemas"]["MemberEmailRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content?: never;
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/auth/signup": {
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
                    "application/json": components["schemas"]["MemberSignupRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberSignupResult"];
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
    "/api/member/auth/signup-options": {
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
                        "application/json": components["schemas"]["MemberSignupOptions"];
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
    "/api/member/auth/signup/code": {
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
                    "application/json": components["schemas"]["MemberSignupCodeRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content?: never;
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/auth/signup/code/extend": {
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
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberCodeExtension"];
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
    "/api/member/auth/signup/code/verify": {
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
                    "application/json": components["schemas"]["MemberCodeRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberSignupCodeVerified"];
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
    "/api/member/auth/signup/extend": {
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
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberCodeExtension"];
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
    "/api/member/auth/social/providers": {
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
                        "application/json": string[];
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
    "/api/member/auth/social/{provider}/callback": {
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
                    provider: string;
                };
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["MemberSocialCallbackRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberMe"];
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
    "/api/member/auth/social/{provider}/start": {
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
                    provider: string;
                };
                cookie?: never;
            };
            requestBody?: {
                content: {
                    "application/json": components["schemas"]["MemberSocialLoginStartRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberSocialStart"];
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
    "/api/member/auth/suspended/content": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query?: {
                    handler?: null | string;
                    page?: number;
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
                        "application/json": components["schemas"]["MemberSuspendedContent"];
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
    "/api/member/auth/suspended/content/{handler}/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    handler: string;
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
                    content?: never;
                };
            };
        };
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/auth/suspended/withdrawal": {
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
                    "application/json": components["schemas"]["MemberSuspendedWithdrawRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content?: never;
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/auth/suspended/withdrawal-notices": {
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
                        "application/json": components["schemas"]["MemberWithdrawalNotice"][];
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
    "/api/member/auth/two-step": {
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
                        "application/json": components["schemas"]["MemberTwoStepStatus"];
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
    "/api/member/auth/two-step/email-code": {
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
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberTwoStepCode"];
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
    "/api/member/auth/two-step/email-code/extend": {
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
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberCodeExtension"];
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
    "/api/member/auth/two-step/email-code/verify": {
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
                    "application/json": components["schemas"]["MemberCodeRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberMe"];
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
    "/api/member/auth/two-step/passkey/options": {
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
            requestBody?: never;
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberPasskeyOptions"];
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
    "/api/member/auth/two-step/passkey/verify": {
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
                    "application/json": components["schemas"]["MemberTwoStepPasskeyRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberMe"];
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
    "/api/member/auth/usage-notice/check": {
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
                    "application/json": components["schemas"]["MemberTokenRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberUsageNoticeLinkState"];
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
    "/api/member/auth/usage-notice/choose": {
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
                    "application/json": components["schemas"]["MemberUsageNoticeLinkChoice"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberUsageNoticeLinkState"];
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
    "/api/member/editor": {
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
                        "application/json": components["schemas"]["MemberEditorSettings"];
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
    "/api/member/me": {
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
                        "application/json": components["schemas"]["MemberMe"];
                    };
                };
            };
        };
        put: {
            parameters: {
                query: {
                    member: components["schemas"]["MemberPrincipal"];
                };
                header?: never;
                path?: never;
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["MemberProfileRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberMe"];
                    };
                };
            };
        };
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/me/access-info": {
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
                        "application/json": components["schemas"]["MemberAccessInfo"];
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
    "/api/member/me/consents/{item}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: {
            parameters: {
                query: {
                    member: components["schemas"]["MemberPrincipal"];
                };
                header?: never;
                path: {
                    item: string;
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
                        "application/json": components["schemas"]["MemberMe"];
                    };
                };
            };
        };
        post?: never;
        delete: {
            parameters: {
                query: {
                    member: components["schemas"]["MemberPrincipal"];
                };
                header?: never;
                path: {
                    item: string;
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
                        "application/json": components["schemas"]["MemberMe"];
                    };
                };
            };
        };
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/me/devices": {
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
                        "application/json": components["schemas"]["MemberKeepLoginDevice"][];
                    };
                };
            };
        };
        put?: never;
        post?: never;
        delete: {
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
                    content?: never;
                };
            };
        };
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/me/devices/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete: {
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
                    content?: never;
                };
            };
        };
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/me/email": {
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
                path?: never;
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["MemberEmailChangeRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content?: never;
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/me/email/confirm": {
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
                path?: never;
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["MemberCodeRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content?: never;
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/me/email/extend": {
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
                        "application/json": components["schemas"]["MemberCodeExtension"];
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
    "/api/member/me/extensions/{key}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: {
            parameters: {
                query: {
                    member: components["schemas"]["MemberPrincipal"];
                    version?: number | null;
                };
                header?: never;
                path: {
                    key: string;
                };
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["JsonNode"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberMe"];
                    };
                };
            };
        };
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/me/guardian/consent": {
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
                path?: never;
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["MemberIdentityRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberMe"];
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
    "/api/member/me/guardian/start": {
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
                path?: never;
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["MemberGuardianItemStartRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberIdentityStart"];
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
    "/api/member/me/identity": {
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
                        "application/json": components["schemas"]["MemberIdentityState"];
                    };
                };
            };
        };
        put?: never;
        post: {
            parameters: {
                query: {
                    member: components["schemas"]["MemberPrincipal"];
                };
                header?: never;
                path?: never;
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["MemberIdentityRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberIdentityState"];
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
    "/api/member/me/identity/start": {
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
                path?: never;
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["MemberIdentityStartRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberIdentityStart"];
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
    "/api/member/me/inquiries": {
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
                        "application/json": components["schemas"]["InquirySummary"][];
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
    "/api/member/me/inquiries/{id}": {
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
                        "application/json": components["schemas"]["InquiryView"];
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
    "/api/member/me/keepalive": {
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
                        "application/json": components["schemas"]["MemberSessionState"];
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
    "/api/member/me/passkeys": {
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
                        "application/json": components["schemas"]["MemberPasskeyView"][];
                    };
                };
            };
        };
        put?: never;
        post: {
            parameters: {
                query: {
                    member: components["schemas"]["MemberPrincipal"];
                };
                header?: never;
                path?: never;
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["MemberPasskeyRegisterRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberPasskeyView"][];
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
    "/api/member/me/passkeys/options": {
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
                path?: never;
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["MemberPasskeyOptionsRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberPasskeyOptions"];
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
    "/api/member/me/passkeys/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete: {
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
                    content?: never;
                };
            };
        };
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/me/password": {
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
                path?: never;
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["MemberPasswordChangeRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content?: never;
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/me/policy-acknowledgement": {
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
                        "application/json": components["schemas"]["MemberMe"];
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
    "/api/member/me/social": {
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
                        "application/json": components["schemas"]["MemberSocialState"];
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
    "/api/member/me/social/{provider}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete: {
            parameters: {
                query: {
                    member: components["schemas"]["MemberPrincipal"];
                };
                header?: never;
                path: {
                    provider: string;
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
                    content?: never;
                };
            };
        };
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/me/social/{provider}/callback": {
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
                    provider: string;
                };
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["MemberSocialCallbackRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberSocialState"];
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
    "/api/member/me/social/{provider}/start": {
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
                    provider: string;
                };
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["MemberSocialLinkStartRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberSocialStart"];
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
    "/api/member/me/terms-agreement": {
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
                path?: never;
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["MemberTermsAgreementRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberMe"];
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
    "/api/member/me/turned-14": {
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
                        "application/json": components["schemas"]["MemberMe"];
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
    "/api/member/me/two-step/code": {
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
                path?: never;
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["MemberSecondCheckRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content?: never;
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/me/two-step/confirm": {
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
                path?: never;
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["MemberTwoStepConfirmRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberMe"];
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
    "/api/member/me/two-step/extend": {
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
                path?: never;
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["MemberSecondCheckExtendRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberCodeExtension"];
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
    "/api/member/me/two-step/passkey/options": {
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
                path?: never;
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["MemberSecondCheckRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberPasskeyOptions"];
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
    "/api/member/me/usage-notice": {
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
                        "application/json": components["schemas"]["MemberUsageNoticeState"];
                    };
                };
            };
        };
        put: {
            parameters: {
                query: {
                    member: components["schemas"]["MemberPrincipal"];
                };
                header?: never;
                path?: never;
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["MemberUsageNoticeChoice"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberUsageNoticeState"];
                    };
                };
            };
        };
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/me/withdrawal": {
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
                path?: never;
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["MemberWithdrawRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content?: never;
                };
            };
        };
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/member/me/withdrawal-notices": {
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
                        "application/json": components["schemas"]["MemberWithdrawalNotice"][];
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
    "/api/member/uploads/documents": {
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
                    "multipart/form-data": {
                        /** Format: binary */
                        file: string;
                        scope?: null | string;
                    };
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberUploadedDocument"];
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
    "/api/member/uploads/images": {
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
                    "multipart/form-data": {
                        defaultAlt?: null | string;
                        /** Format: binary */
                        file: string;
                        scope?: null | string;
                        slot: string;
                    };
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["MemberUploadedImage"];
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
    "/api/member/uploads/images/{fileId}/source": {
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
                    fileId: string;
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
                        "application/json": components["schemas"]["MemberImageSource"];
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
    "/api/member/uploads/usage": {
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
                    scope?: null | string;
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
                        "application/json": components["schemas"]["MemberUploadUsage"];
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
    "/api/public/copyright-agent": {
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
                        "application/json": components["schemas"]["CopyrightAgentView"];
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
}
export type webhooks = Record<string, never>;
export interface components {
    schemas: {
        AuthorInfoView: {
            address: null | string;
            contact: null | string;
            name: null | string;
            subjectRef: string;
            /** Format: int64 */
            targetId: number;
            targetType: string;
        };
        BasisView: {
            /** @enum {string} */
            basis: "ELECTION" | "CANDIDATE" | "KCC_ORDER" | "KCSC_CORRECTION" | "EXPOSED_DATA" | "COPYRIGHT_ORDER" | "COPYRIGHT_RECOMMENDATION" | "COPYRIGHT_EMERGENCY" | "COPYRIGHT_INFO_ORDER" | "COPYRIGHT_TAKEDOWN";
            dueRequired: boolean;
            measures: components["schemas"]["MeasureView"][];
            opinion: boolean;
            optional: boolean;
        };
        ChannelPreview: {
            /** Format: int32 */
            alreadyNoticedCount: number;
            byLocale: components["schemas"]["LocaleCount"][];
            /** Format: int64 */
            draftVersion: number;
            /** Format: int32 */
            excludedCount: number;
            /** @enum {null|string} */
            excludedReason: "BREACH_NOTICED" | "BREACH_NOT_NOTICED" | "RESULT_NOTICED" | null;
            /** Format: int32 */
            forgottenFailureCount: number;
            /** @enum {string} */
            kind: "BREACH" | "POSSIBILITY" | "FOLLOW_UP" | "NOT_LEAKED";
            mail: components["schemas"]["LocaleMail"][];
            missing: components["schemas"]["TextBlocks"][];
            outdated: components["schemas"]["TextBlocks"][];
            previewHash: string;
            problems: string[];
            /** @enum {null|string} */
            purpose: "UPDATE" | "CORRECTION" | null;
            /** Format: int32 */
            withoutPreviousCount: number;
        };
        ConsentPeriod: {
            /** Format: date-time */
            agreedAt: string;
            version: string;
            /** Format: date-time */
            withdrawnAt: null | string;
        };
        ContactView: {
            address: null | string;
            email: null | string;
            /** @enum {string} */
            kind: "CLAIMANT" | "RESUME_REQUESTER" | "CANDIDATE";
            name: string;
            phone: null | string;
            /** Format: int64 */
            requestId: number;
        };
        ContinuousProvision: {
            /** @enum {string} */
            basisArticle: "WARRANT" | "A17_1_1" | "A17_1_2" | "A17_4" | "A18_2";
            /** Format: int32 */
            basisItem: number | null;
            consentPeriods: components["schemas"]["ConsentPeriod"][];
            /** Format: date */
            endedOn: null | string;
            items: string;
            purpose: string;
            recipient: string;
            /** Format: int64 */
            recipientId: number;
            recipientRetention: null | string;
            /** Format: date */
            startedOn: string;
        };
        CopyrightAgentAdminView: {
            address: string;
            complete: boolean;
            department: string;
            email: string;
            fax: string;
            faxNoneReason: string;
            /** @enum {string} */
            faxStatus: "UNSET" | "NUMBER" | "NONE";
            name: string;
            noDepartment: boolean;
            phone: string;
            publicPath: string;
            version: string;
        };
        CopyrightAgentUpdateRequest: {
            address?: null | string;
            department?: null | string;
            email?: null | string;
            fax?: null | string;
            faxNoneReason?: null | string;
            /** @enum {null|string} */
            faxStatus?: "UNSET" | "NUMBER" | "NONE" | null;
            name?: null | string;
            noDepartment?: boolean | null;
            phone?: null | string;
            version: string;
        };
        CopyrightAgentView: {
            address: null | string;
            configured: boolean;
            department: null | string;
            email: null | string;
            fax: null | string;
            faxNoneReason: null | string;
            name: null | string;
            phone: null | string;
            /** Format: int32 */
            resumeRequestDays: number;
        };
        DeadlineView: {
            done: boolean;
            immediate: boolean;
            /** @enum {string} */
            kind: "REQUEST_DUE" | "SITE_OBJECTION" | "AUTHOR_OBJECTION" | "RESULT_REPORT" | "INFO_SUBMIT" | "TAKEDOWN_NOTICE" | "RESUME_REQUEST" | "RESUME_DECISION" | "RESUME_DATE_RANGE" | "RESUME_DATE_PASSED" | "RESUME_DATE_FROM" | "SUSPENSION_NOTICE";
            /** Format: date */
            recommended: string;
            /** Format: date */
            statutory: string;
        };
        DocumentLimits: {
            /** Format: int64 */
            maxFileBytes: number;
            types: string[];
        };
        EventView: {
            channel: null | string;
            /** Format: date-time */
            createdAt: string;
            createdByName: null | string;
            /** Format: int64 */
            id: number;
            /** @enum {string} */
            kind: "AUTHOR_NOTIFIED" | "AUTHOR_NOT_REACHED" | "AUTHOR_REOPEN_NOTIFIED" | "AUTHOR_REOPEN_NOT_REACHED" | "WARNING_DELIVERED" | "SITE_OBJECTION" | "AUTHOR_OBJECTION" | "OBJECTION_RESULT" | "WITHDRAWN" | "RELEASE_ORDER" | "CONFIRMED" | "REMOVED" | "RESTORED" | "RESULT_REPORTED" | "BOARD_NOTICE_POSTED" | "CLAIMANT_NOTIFIED" | "COPY_SENT" | "NOTICE_DONE" | "RESUME_REQUESTED" | "RESUME_ACCEPTED" | "RESUME_REJECTED" | "SUIT_FILED" | "RESUMED" | "WINDOW_ENDED" | "KEPT" | "AUTO_REMOVED" | "WAIT_RESTARTED" | "SUSPENSION_SCHEDULED" | "SUSPENSION_ELSEWHERE" | "NOT_SUSPENDED" | "CLOSED" | "NOTE" | "RETENTION_HELD" | "RETENTION_RELEASED" | "SPLIT";
            note: null | string;
            /** Format: date */
            occurredOn: string;
            result: null | string;
        };
        FileContent: {
            content: string;
            contentType: string;
            /** Format: int64 */
            id: number;
            name: string;
            /** Format: int64 */
            requestId: number;
        };
        InquirySummary: {
            answered: boolean;
            form: string;
            /** Format: int64 */
            id: number;
            /** Format: date-time */
            receivedAt: string;
            /** Format: date-time */
            repliedAt: null | string;
        };
        InquiryValue: {
            label: string;
            value: string;
        };
        InquiryView: {
            answered: boolean;
            form: string;
            formPage: null | string;
            /** Format: int64 */
            id: number;
            /** Format: date-time */
            linkExpiresAt: null | string;
            /** Format: date-time */
            purgeAt: string;
            /** Format: date-time */
            receivedAt: string;
            /** Format: date-time */
            repliedAt: null | string;
            reply: null | string;
            values: components["schemas"]["InquiryValue"][];
        };
        JsonNode: unknown;
        LegalActionRequest: {
            accept?: boolean | null;
            /** @enum {string} */
            action: "NOTE" | "AUTHOR_NOTIFIED" | "SITE_OBJECTION" | "AUTHOR_OBJECTION" | "OBJECTION_RESULT" | "WITHDRAWN" | "RELEASE_ORDER" | "CONFIRMED" | "REMOVE" | "RESTORE" | "RESULT_REPORTED" | "WARNING_DELIVERED" | "BOARD_NOTICE_POSTED" | "CLAIMANT_NOTIFIED" | "COPY_SENT" | "NOTICE_DONE" | "RESUME_REQUESTED" | "RESUME_DECISION" | "SUIT_FILED" | "KEEP" | "NOT_SUSPENDED" | "CLOSE";
            alsoSiblings?: boolean | null;
            channel?: null | string;
            note?: null | string;
            notifyRejection?: boolean | null;
            /** @enum {null|string} */
            objectionResult?: "WITHDRAWN" | "DISMISSED" | "REJECTED" | "ACCEPTED" | null;
            /** Format: date */
            on?: null | string;
            party?: components["schemas"]["PartyContact"] | null;
            reason?: null | string;
            /** Format: date */
            recheckOn?: null | string;
            result?: null | string;
            /** Format: date */
            resumeOn?: null | string;
            targetIds?: number[] | null;
            /** Format: int64 */
            version: number;
        };
        LegalCopyRequest: {
            /** @enum {string} */
            kind: "REQUEST" | "RESUME_REQUEST" | "ATTACHMENT";
            /** Format: int64 */
            version: number;
        };
        LegalRequestCreate: {
            /** @enum {string} */
            basis: "ELECTION" | "CANDIDATE" | "KCC_ORDER" | "KCSC_CORRECTION" | "EXPOSED_DATA" | "COPYRIGHT_ORDER" | "COPYRIGHT_RECOMMENDATION" | "COPYRIGHT_EMERGENCY" | "COPYRIGHT_INFO_ORDER" | "COPYRIGHT_TAKEDOWN";
            claimant: components["schemas"]["PartyContact"] | null;
            comply: boolean | null;
            complyReason: null | string;
            detail: null | string;
            documentNo: null | string;
            /** Format: date */
            dueOn: null | string;
            /** @enum {string} */
            measure: "DELETE" | "RESTRICT" | "DELETE_OR_BLOCK" | "SUSPEND_USER" | "TERMINATE_USER" | "YOUTH_LABEL" | "WARNING" | "DELETE_OR_STOP" | "BLOCK_ACCESS" | "SUSPEND_ACCOUNT" | "SUSPEND_BOARD" | "PROVIDE_INFO" | "STOP";
            notifyAuthor: boolean | null;
            notifyReason: null | string;
            /** @enum {null|string} */
            opinion: "GIVEN" | "NOT_GIVEN_URGENT" | "NOT_GIVEN_UNKNOWN" | "NOT_GIVEN_PROVEN" | "WAIVED" | "NOT_GIVEN_OTHER" | null;
            /** Format: date */
            receivedOn: string;
            requester: null | string;
            targets: components["schemas"]["TargetRef"][];
            work: null | string;
        };
        LegalRequestCreated: {
            /** Format: int64 */
            intakeNo: number;
            requests: components["schemas"]["LegalRequestView"][];
        };
        LegalRequestFileView: {
            contentType: string;
            /** Format: date-time */
            createdAt: string;
            createdByName: string;
            /** Format: int64 */
            id: number;
            /** @enum {string} */
            kind: "REQUEST" | "RESUME_REQUEST" | "ATTACHMENT";
            name: string;
            /** Format: int64 */
            size: number;
        };
        LegalRequestView: {
            actions: ("NOTE" | "AUTHOR_NOTIFIED" | "SITE_OBJECTION" | "AUTHOR_OBJECTION" | "OBJECTION_RESULT" | "WITHDRAWN" | "RELEASE_ORDER" | "CONFIRMED" | "REMOVE" | "RESTORE" | "RESULT_REPORTED" | "WARNING_DELIVERED" | "BOARD_NOTICE_POSTED" | "CLAIMANT_NOTIFIED" | "COPY_SENT" | "NOTICE_DONE" | "RESUME_REQUESTED" | "RESUME_DECISION" | "SUIT_FILED" | "KEEP" | "NOT_SUSPENDED" | "CLOSE")[];
            /** @enum {string} */
            basis: "ELECTION" | "CANDIDATE" | "KCC_ORDER" | "KCSC_CORRECTION" | "EXPOSED_DATA" | "COPYRIGHT_ORDER" | "COPYRIGHT_RECOMMENDATION" | "COPYRIGHT_EMERGENCY" | "COPYRIGHT_INFO_ORDER" | "COPYRIGHT_TAKEDOWN";
            blocked: boolean;
            candidate: boolean;
            claimant: boolean;
            /** Format: date-time */
            closedAt: null | string;
            comply: boolean | null;
            complyReason: null | string;
            /** Format: date-time */
            createdAt: string;
            createdByName: string;
            deadlines: components["schemas"]["DeadlineView"][];
            detail: null | string;
            documentNo: null | string;
            /** Format: date */
            dueOn: null | string;
            events: components["schemas"]["EventView"][];
            files: components["schemas"]["LegalRequestFileView"][];
            /** Format: int64 */
            id: number;
            /** Format: int64 */
            intakeNo: number;
            /** @enum {string} */
            measure: "DELETE" | "RESTRICT" | "DELETE_OR_BLOCK" | "SUSPEND_USER" | "TERMINATE_USER" | "YOUTH_LABEL" | "WARNING" | "DELETE_OR_STOP" | "BLOCK_ACCESS" | "SUSPEND_ACCOUNT" | "SUSPEND_BOARD" | "PROVIDE_INFO" | "STOP";
            notifyAuthor: boolean | null;
            notifyReason: null | string;
            objectionResults: ("WITHDRAWN" | "DISMISSED" | "REJECTED" | "ACCEPTED")[];
            /** @enum {null|string} */
            opinion: "GIVEN" | "NOT_GIVEN_URGENT" | "NOT_GIVEN_UNKNOWN" | "NOT_GIVEN_PROVEN" | "WAIVED" | "NOT_GIVEN_OTHER" | null;
            /** Format: date */
            receivedOn: string;
            requester: string;
            /** Format: date */
            resultReportedOn: null | string;
            resumeRequester: boolean;
            retentionHoldReason: null | string;
            /** Format: date */
            retentionHoldReviewOn: null | string;
            siblings: components["schemas"]["SiblingView"][];
            splittable: boolean;
            /** @enum {null|string} */
            stage: "WAITING_OBJECTION" | "OBJECTED" | "RESTRICTED" | "NOTICE_PENDING" | "RESUME_WINDOW" | "RESUME_DECISION" | "RESUME_SCHEDULED" | "SUIT" | "AWAITING_DISPOSITION" | "KEPT" | "SUSPENSION_PENDING" | null;
            /** Format: date */
            stageOn: null | string;
            /** @enum {string} */
            status: "OPEN" | "CLOSED";
            targets: components["schemas"]["TargetView"][];
            /** Format: int64 */
            version: number;
            work: null | string;
        };
        LegalRetentionHold: {
            reason: string;
            /** Format: date */
            reviewOn: string;
            /** Format: int64 */
            version: number;
        };
        LegalRetentionView: {
            basis: string;
            /** Format: int32 */
            documentsMonths: number | null;
            /** Format: int32 */
            recordsYears: number;
        };
        LegalSplitRequest: {
            targetIds: number[];
            /** Format: int64 */
            version: number;
        };
        LegalSuspensionRequest: {
            channel?: null | string;
            /** Format: int32 */
            days: number;
            /** Format: date */
            noticedOn?: null | string;
            /** Format: int64 */
            targetId: number;
            /** Format: int64 */
            version: number;
        };
        LocaleCount: {
            /** Format: int32 */
            count: number;
            locale: string;
        };
        LocaleMail: {
            locale: string;
            preview: components["schemas"]["MailPreview"];
        };
        MailBatchResult: {
            /** Format: int32 */
            failed: number;
            /** Format: int32 */
            pending: number;
            /** Format: int32 */
            sent: number;
        };
        MailDelivery: {
            /** Format: int32 */
            failed: number;
            /** Format: int32 */
            pending: number;
            /** Format: int32 */
            sent: number;
        };
        MailPreview: {
            from: null | string;
            hash: string;
            subject: string;
            text: string;
        };
        MeasureView: {
            /** @enum {string} */
            authorNotice: "ALWAYS" | "CHOOSE" | "NONE";
            blocks: boolean;
            /** @enum {string} */
            measure: "DELETE" | "RESTRICT" | "DELETE_OR_BLOCK" | "SUSPEND_USER" | "TERMINATE_USER" | "YOUTH_LABEL" | "WARNING" | "DELETE_OR_STOP" | "BLOCK_ACCESS" | "SUSPEND_ACCOUNT" | "SUSPEND_BOARD" | "PROVIDE_INFO" | "STOP";
            noticeRecommended: boolean;
        };
        MemberAccessInfo: {
            accessResponseNotice: null | string;
            additionalUses: components["schemas"]["MemberProvision"][];
            continuous: components["schemas"]["ContinuousProvision"][];
            provisions: components["schemas"]["MemberProvision"][];
        };
        MemberChildState: {
            /** Format: date-time */
            consentedAt: string;
            /** Format: date-time */
            turned14At: null | string;
        };
        MemberCodeExtension: {
            /** Format: date-time */
            expiresAt: string;
            /** Format: int64 */
            expiresInSeconds: number;
            /** Format: int32 */
            extensionsLeft: number;
        };
        MemberCodeRequest: {
            code: string;
        };
        MemberConsentOption: {
            item: string;
            label: string;
            provision: components["schemas"]["MemberProvisionNotice"] | null;
            version: string;
        };
        MemberConsentState: {
            agreed: boolean;
            /** Format: date-time */
            agreedAt: null | string;
            agreedVersion: null | string;
            item: string;
            label: string;
            name: string;
            provision: components["schemas"]["MemberProvisionNotice"] | null;
            reconsentRequired: boolean;
            version: string;
        };
        MemberDecisionRequest: {
            reason?: null | string;
            /** Format: int64 */
            version: number;
        };
        MemberDetail: {
            /** Format: date-time */
            approvalExpiresAt: null | string;
            consents: components["schemas"]["MemberConsentState"][];
            /** Format: date-time */
            createdAt: string;
            /** Format: date-time */
            dormantNoticeAt: null | string;
            email: string;
            /** Format: date-time */
            emailVerifiedAt: string;
            extensions: {
                [key: string]: unknown;
            };
            guardian: components["schemas"]["MemberGuardianState"] | null;
            guardianConsentAvailable: boolean;
            /** Format: int64 */
            guardianDeadlineMinutes: number;
            /** Format: int64 */
            id: number;
            identityCheck: boolean;
            /** Format: date-time */
            lastLoginAt: null | string;
            locale: string;
            /** Format: date-time */
            lockedUntil: null | string;
            nickname: string;
            policyVersion: null | string;
            /** @enum {string} */
            purgeCheck: "FREE" | "REASON_REQUIRED";
            /** @enum {string} */
            status: "APPROVAL_PENDING" | "ACTIVE" | "SUSPENDED" | "GUARDIAN_REQUIRED";
            /** Format: date-time */
            statusChangedAt: string;
            /** Format: date-time */
            suspendedAt: null | string;
            termination: components["schemas"]["MemberTerminationPeriod"];
            terms: components["schemas"]["MemberTermsAgreement"];
            /** Format: date-time */
            twoStepEnabledAt: null | string;
            unreadableExtensions: string[];
            /** Format: int64 */
            version: number;
        };
        MemberEditorSettings: {
            imagesEnabled: boolean;
            /** Format: int64 */
            maxImageBytes: number;
            /** Format: int32 */
            maxImages: number;
            /** Format: int32 */
            maxVideos: number;
            videoProviders: components["schemas"]["MemberVideoProvider"][];
        };
        MemberEmailChangeRequest: {
            code?: null | string;
            credential?: components["schemas"]["JsonNode"] | null;
            currentPassword?: null | string;
            newEmail: string;
        };
        MemberEmailRequest: {
            email: string;
        };
        MemberExtensionChoice: {
            label: string;
            value: string;
        };
        MemberExtensionField: {
            label: string;
            /** Format: int64 */
            max: number | null;
            /** Format: int32 */
            maxLength: number | null;
            /** Format: int64 */
            min: number | null;
            name: string;
            options: components["schemas"]["MemberExtensionChoice"][];
            required: boolean;
            requiredToSave: boolean;
            sensitive: boolean;
            /** @enum {string} */
            type: "TEXT" | "MULTILINE" | "SELECT" | "DATE" | "CHECKBOX" | "NUMBER";
        };
        MemberExtensionOption: {
            fields: components["schemas"]["MemberExtensionField"][];
            key: string;
            requiredAtSignup: boolean;
            sensitiveConsent: null | string;
        };
        MemberForceWithdrawRequest: {
            /** @enum {string} */
            contentChoice: "KEEP" | "DELETE";
            earlyReason?: null | string;
            memberNotice: string;
            reason: string;
        };
        MemberGuardianItemStartRequest: {
            item: string;
            provider: string;
            statementVersion: string;
        };
        MemberGuardianResult: {
            /** @enum {string} */
            purpose: "SIGNUP" | "RESTORE";
            /** @enum {null|string} */
            status: "APPROVAL_PENDING" | "ACTIVE" | "SUSPENDED" | "GUARDIAN_REQUIRED" | null;
            /** Format: date-time */
            validUntil: null | string;
        };
        MemberGuardianStartRequest: {
            provider: string;
            /** @enum {string} */
            purpose: "SIGNUP" | "RESTORE";
            statementVersion: string;
        };
        MemberGuardianState: {
            basis: null | string;
            /** Format: date-time */
            consentedAt: null | string;
            /** Format: date-time */
            expiresAt: null | string;
            provider: null | string;
            /** Format: date-time */
            requestedAt: string;
            /** @enum {string} */
            stage: "REQUIRED" | "CONSENTED";
            statementVersion: null | string;
            /** Format: date-time */
            turned14At: null | string;
        };
        MemberGuardianVerifyRequest: {
            provider: string;
            /** @enum {string} */
            purpose: "SIGNUP" | "RESTORE";
            response: {
                [key: string]: string;
            };
        };
        MemberIdentityRequest: {
            provider: string;
            response: {
                [key: string]: string;
            };
        };
        MemberIdentityStart: {
            /** Format: date-time */
            expiresAt: string;
            parameters: {
                [key: string]: string;
            };
            provider: string;
            requestId: string;
        };
        MemberIdentityStartRequest: {
            provider: string;
        };
        MemberIdentityState: {
            identity: components["schemas"]["MemberIdentityView"] | null;
            providers: string[];
        };
        MemberIdentityView: {
            adult: boolean;
            /** Format: date */
            adultVerifiedOn: null | string;
            name: null | string;
            provider: string;
            /** Format: date-time */
            verifiedAt: string;
        };
        MemberImageSlot: {
            aspect: null | string;
            /** Format: int32 */
            displayWidth: number;
            /** Format: int32 */
            maxHeight: number | null;
            name: string;
            /** Format: int32 */
            storeWidth: number;
        };
        MemberImageSource: {
            /** Format: date-time */
            expiresAt: string;
            /** Format: int32 */
            height: number | null;
            name: string;
            /** Format: int64 */
            sizeBytes: number;
            url: string;
            /** Format: int32 */
            width: number | null;
        };
        MemberInviteAcceptRequest: {
            ageOver14: boolean;
            consents?: string[] | null;
            extensions?: null | {
                [key: string]: components["schemas"]["JsonNode"];
            };
            locale?: null | string;
            nickname: string;
            password: string;
            /** Format: int32 */
            termsVersion: number;
            token: string;
        };
        MemberInviteInfo: {
            email: string;
            /** Format: date-time */
            expiresAt: string;
        };
        MemberInviteRequest: {
            email: string;
            locale?: null | string;
        };
        MemberInviteView: {
            /** Format: date-time */
            createdAt: string;
            /** Format: date-time */
            expiresAt: string;
            /** Format: int64 */
            id: number;
            locale: string;
            maskedEmail: string;
        };
        MemberKeepLoginDevice: {
            /** Format: date-time */
            createdAt: string;
            current: boolean;
            /** Format: date-time */
            expiresAt: string;
            /** Format: int64 */
            id: number;
            label: null | string;
            /** Format: date-time */
            lastUsedAt: string;
        };
        MemberLoginRequest: {
            email: string;
            keepLogin?: boolean | null;
            password: string;
        };
        MemberMailLimitResetRequest: {
            email: string;
            reason: string;
        };
        MemberMe: {
            child: components["schemas"]["MemberChildState"] | null;
            consents: components["schemas"]["MemberConsentState"][];
            /** Format: date-time */
            createdAt: string;
            email: string;
            extensions: {
                [key: string]: unknown;
            };
            /** Format: int64 */
            id: number;
            /** Format: date-time */
            lastLoginAt: null | string;
            locale: string;
            nickname: string;
            policy: components["schemas"]["MemberPolicyState"];
            session: components["schemas"]["MemberSessionState"];
            /** @enum {string} */
            status: "APPROVAL_PENDING" | "ACTIVE" | "SUSPENDED" | "GUARDIAN_REQUIRED";
            terms: components["schemas"]["MemberTermsState"];
            twoStep: components["schemas"]["MemberTwoStepState"];
            unreadableExtensions: string[];
            /** Format: int64 */
            version: number;
        };
        MemberNoticePreview: {
            notice: components["schemas"]["ChannelPreview"] | null;
            postingMinimum: string;
            /** Format: int32 */
            recipientCount: number;
        };
        MemberNoticeRequest: {
            /** Format: int64 */
            draftVersion?: number | null;
            expectedCounts?: components["schemas"]["LocaleCount"][] | null;
            previewHash?: null | string;
            target?: components["schemas"]["MemberNoticeTargetRequest"] | null;
            /** Format: int64 */
            version: number;
        };
        MemberNoticeTargetRequest: {
            memberIds?: number[] | null;
            previousNoticeOnly?: boolean | null;
            /** @enum {null|string} */
            scope?: "ALL" | "FILTER" | "MEMBERS" | null;
            /** Format: date-time */
            signedUpFrom?: null | string;
            /** Format: date-time */
            signedUpTo?: null | string;
            statuses?: ("APPROVAL_PENDING" | "ACTIVE" | "SUSPENDED" | "GUARDIAN_REQUIRED")[] | null;
        };
        MemberPasskeyLoginRequest: {
            credential: components["schemas"]["JsonNode"];
            keepLogin?: boolean | null;
        };
        MemberPasskeyOptions: {
            publicKey: {
                [key: string]: unknown;
            };
        };
        MemberPasskeyOptionsRequest: {
            code?: null | string;
            credential?: components["schemas"]["JsonNode"] | null;
            currentPassword?: null | string;
        };
        MemberPasskeyRegisterRequest: {
            credential: components["schemas"]["JsonNode"];
            name?: null | string;
        };
        MemberPasskeyView: {
            /** Format: date-time */
            createdAt: string;
            /** Format: int64 */
            id: number;
            /** Format: date-time */
            lastUsedAt: null | string;
            name: string;
            synced: boolean;
        };
        MemberPasswordChangeRequest: {
            currentPassword: string;
            newPassword: string;
        };
        MemberPasswordResetRequest: {
            password: string;
            token: string;
        };
        MemberPolicyState: {
            agreedVersion: null | string;
            currentVersion: null | string;
            reconsentRequired: boolean;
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
        MemberProfileRequest: {
            locale?: null | string;
            nickname: string;
            /** Format: int64 */
            version?: number | null;
        };
        MemberProvision: {
            /** @enum {string} */
            basisArticle: "WARRANT" | "A17_1_1" | "A17_1_2" | "A17_4" | "A18_2";
            /** Format: int32 */
            basisItem: number | null;
            items: string;
            /** Format: date */
            providedOn: null | string;
            purpose: string;
            recipient: string;
        };
        MemberProvisionNotice: {
            contact: null | string;
            items: string;
            purpose: string;
            recipient: string;
            refusalDisadvantage: string;
            retention: null | string;
        };
        MemberReasonRequest: {
            reason: string;
            /** Format: int64 */
            version: number;
        };
        MemberResetCheck: {
            /** Format: date-time */
            expiresAt: string;
        };
        MemberSecondCheckExtendRequest: {
            /** @enum {string} */
            action: "TWO_STEP_ENABLE" | "TWO_STEP_DISABLE" | "PASSKEY_REGISTER" | "EMAIL_CHANGE" | "WITHDRAW";
        };
        MemberSecondCheckRequest: {
            /** @enum {string} */
            action: "TWO_STEP_ENABLE" | "TWO_STEP_DISABLE" | "PASSKEY_REGISTER" | "EMAIL_CHANGE" | "WITHDRAW";
            currentPassword: string;
        };
        MemberSessionState: {
            /** Format: date-time */
            idleExpiresAt: string;
            keepLogin: boolean;
            /** Format: date-time */
            maxExpiresAt: string;
            /** Format: date-time */
            now: string;
        };
        MemberSignupCodeRequest: {
            email: string;
            locale?: null | string;
        };
        MemberSignupCodeVerified: {
            email: string;
            /** Format: date-time */
            expiresAt: string;
            /** Format: int64 */
            expiresInSeconds: number;
            /** Format: int32 */
            extensionsLeft: number;
        };
        MemberSignupOptions: {
            consents: components["schemas"]["MemberConsentOption"][];
            extensions: components["schemas"]["MemberExtensionOption"][];
            guardianConsentAvailable: boolean;
            guardianProviders: string[];
            guardianStatementVersion: string;
            /** Format: int32 */
            keepLoginDays: number;
            keepLoginEnabled: boolean;
            /** Format: int32 */
            loginLockMinutes: number;
            /** Format: int32 */
            passwordMaxLength: number;
            /** Format: int32 */
            passwordMinLength: number;
            policyVersion: null | string;
            privacyPolicyPending: boolean;
            /** @enum {string} */
            signupMode: "OPEN" | "APPROVAL" | "INVITE" | "CLOSED";
            /** Format: date-time */
            termsEffectiveFrom: null | string;
            termsPending: boolean;
            /** Format: int32 */
            termsVersion: number | null;
            /** @enum {string} */
            under14: "BLOCK" | "GUARDIAN_CONSENT";
        };
        MemberSignupRequest: {
            ageOver14: boolean;
            consents?: string[] | null;
            extensions?: null | {
                [key: string]: components["schemas"]["JsonNode"];
            };
            locale?: null | string;
            nickname: string;
            password: string;
            /** Format: int32 */
            termsVersion: number;
        };
        MemberSignupResult: {
            /** @enum {string} */
            status: "APPROVAL_PENDING" | "ACTIVE" | "SUSPENDED" | "GUARDIAN_REQUIRED";
        };
        MemberSocialCallbackRequest: {
            code: string;
            state: string;
        };
        MemberSocialLink: {
            /** Format: date-time */
            linkedAt: string;
            provider: string;
        };
        MemberSocialLinkStartRequest: {
            currentPassword: string;
        };
        MemberSocialLoginStartRequest: {
            keepLogin?: boolean | null;
        };
        MemberSocialStart: {
            authorizationUrl: string;
        };
        MemberSocialState: {
            links: components["schemas"]["MemberSocialLink"][];
            providers: string[];
        };
        MemberStats: {
            byStatus: {
                [key: string]: number;
            };
            /** Format: int32 */
            pendingInvites: number;
            /** Format: int64 */
            signupsLast30Days: number;
            /** Format: int64 */
            total: number;
        };
        MemberSummary: {
            /** Format: date-time */
            createdAt: string;
            /** Format: int64 */
            id: number;
            /** Format: date-time */
            lastLoginAt: null | string;
            locked: boolean;
            maskedEmail: string;
            nickname: string;
            /** @enum {string} */
            status: "APPROVAL_PENDING" | "ACTIVE" | "SUSPENDED" | "GUARDIAN_REQUIRED";
            /** Format: int64 */
            version: number;
        };
        MemberSuspendRequest: {
            memberNotice: string;
            reason: string;
            /** Format: int64 */
            version: number;
        };
        MemberSuspendedContent: {
            groups: components["schemas"]["MemberSuspendedContentGroup"][];
        };
        MemberSuspendedContentGroup: {
            handler: string;
            hasNext: boolean;
            items: components["schemas"]["MemberSuspendedContentItem"][];
            name: string;
            /** Format: int32 */
            page: number;
        };
        MemberSuspendedContentItem: {
            /** Format: int64 */
            id: number;
            summary: string;
            /** Format: date-time */
            writtenAt: string;
        };
        MemberSuspendedWithdrawRequest: {
            /** @enum {string} */
            contentChoice: "KEEP" | "DELETE";
        };
        MemberTerminationPeriod: {
            passed: boolean;
            /** Format: int64 */
            periodDays: number;
            /** Format: int64 */
            suspendedDays: number | null;
        };
        MemberTermsAgreement: {
            /** Format: date-time */
            agreedAt: string;
            /** Format: int32 */
            agreedVersion: number;
            agreementRequired: boolean;
            /** Format: int32 */
            currentVersion: number | null;
            previousAgreements: components["schemas"]["MemberTermsRecord"][];
        };
        MemberTermsAgreementRequest: {
            /** Format: int32 */
            version: number;
        };
        MemberTermsCancelRequest: {
            /** Format: int32 */
            agreedVersion: number;
            /** @enum {string} */
            requestedBy: "MEMBER" | "GUARDIAN";
            /** Format: int32 */
            termsVersion: number;
            verification: string;
            /** Format: int64 */
            version: number;
        };
        MemberTermsRecord: {
            /** Format: date-time */
            agreedAt: string;
            /** Format: int32 */
            version: number;
        };
        MemberTermsState: {
            /** Format: date-time */
            agreedAt: string;
            /** Format: int32 */
            agreedVersion: number;
            agreementRequired: boolean;
            /** Format: date-time */
            currentEffectiveFrom: null | string;
            /** Format: int32 */
            currentVersion: number | null;
            previousAgreements: components["schemas"]["MemberTermsRecord"][];
            upcomingAdverse: components["schemas"]["MemberTermsUpcoming"] | null;
        };
        MemberTermsUpcoming: {
            /** Format: date-time */
            effectiveFrom: string;
            /** Format: int32 */
            version: number;
        };
        MemberTokenRequest: {
            token: string;
        };
        MemberTwoStepCode: {
            emailHint: string;
            /** Format: int64 */
            expiresInSeconds: number;
            /** Format: int32 */
            extensionsLeft: number;
        };
        MemberTwoStepConfirmRequest: {
            code?: null | string;
            credential?: components["schemas"]["JsonNode"] | null;
            enabled: boolean;
        };
        MemberTwoStepDisableRequest: {
            reason: string;
            verification: string;
            /** Format: int64 */
            version: number;
        };
        MemberTwoStepPasskeyRequest: {
            credential: components["schemas"]["JsonNode"];
        };
        MemberTwoStepState: {
            enabled: boolean;
            /** Format: date-time */
            enabledAt: null | string;
        };
        MemberTwoStepStatus: {
            emailCode: components["schemas"]["MemberTwoStepCode"] | null;
            /** Format: int64 */
            expiresInSeconds: number;
            firstStep: string;
            methods: string[];
        };
        MemberUploadUsage: {
            documents: components["schemas"]["DocumentLimits"] | null;
            enabled: boolean;
            imageSlots: components["schemas"]["MemberImageSlot"][];
            /** Format: int64 */
            maxFileBytes: number;
            /** Format: int64 */
            quotaBytes: number;
            slots: string[];
            /** Format: int64 */
            usedBytes: number;
        };
        MemberUploadedDocument: {
            contentType: string;
            fileId: string;
            name: string;
            /** Format: int64 */
            quotaBytes: number;
            /** Format: int64 */
            sizeBytes: number;
            /** Format: int64 */
            usedBytes: number;
        };
        MemberUploadedImage: {
            fileId: string;
            /** Format: int32 */
            height: number;
            name: string;
            /** Format: date-time */
            previewExpiresAt: string;
            previewUrl: string;
            /** Format: int64 */
            quotaBytes: number;
            /** Format: int64 */
            sizeBytes: number;
            /** Format: int64 */
            usedBytes: number;
            /** Format: int32 */
            width: number;
        };
        MemberUsageNoticeAdminState: {
            applies: boolean;
            /** Format: int64 */
            memberId: number;
            /** @enum {null|string} */
            method: "SELF" | "MAIL_LINK" | "PHONE" | "PAPER" | "EMAIL_REPLY" | "VISIT" | "OTHER" | null;
            /** Format: date */
            receivedOn: null | string;
            /** Format: date-time */
            refusedAt: null | string;
        };
        MemberUsageNoticeChoice: {
            refuse: boolean;
        };
        MemberUsageNoticeItems: {
            more: null | string;
            provisions: null | string;
            purposes: null | string;
        };
        MemberUsageNoticeLinkChoice: {
            refuse: boolean;
            token: string;
        };
        MemberUsageNoticeLinkState: {
            refused: boolean;
        };
        MemberUsageNoticeMailRequest: {
            items?: components["schemas"]["MemberUsageNoticeItems"] | null;
            locale?: null | string;
            myPageLink?: boolean | null;
        };
        MemberUsageNoticeMails: {
            mail: components["schemas"]["UsageNoticeLocaleMail"][];
            previewHash: string;
        };
        MemberUsageNoticePreview: {
            items: components["schemas"]["MemberUsageNoticeItems"];
            lastNotice: components["schemas"]["UsageNoticeRecord"] | null;
            /** Format: int32 */
            policyVersion: number | null;
            provisionReview: components["schemas"]["NoticeReview"] | null;
            /** Format: int32 */
            recipientCount: number;
            /** Format: int32 */
            refusedCount: number;
            target: boolean;
        };
        MemberUsageNoticeProxyRequest: {
            /** @enum {null|string} */
            method?: "SELF" | "MAIL_LINK" | "PHONE" | "PAPER" | "EMAIL_REPLY" | "VISIT" | "OTHER" | null;
            methodNote?: null | string;
            /** Format: date */
            receivedOn?: null | string;
            refuse?: boolean | null;
        };
        MemberUsageNoticeRequest: {
            /** Format: int32 */
            expectedRecipientCount?: number | null;
            items?: components["schemas"]["MemberUsageNoticeItems"] | null;
            /** Format: int64 */
            lastNoticeId?: number | null;
            myPageLink?: boolean | null;
            previewHash?: null | string;
            provisionChecks?: components["schemas"]["NoticeDecision"][] | null;
        };
        MemberUsageNoticeState: {
            applies: boolean;
            /** Format: date-time */
            refusedAt: null | string;
        };
        MemberVideoProvider: {
            id: string;
            label: string;
            urlPatterns: string[];
        };
        MemberWithdrawRequest: {
            code?: null | string;
            /** @enum {string} */
            contentChoice: "KEEP" | "DELETE";
            credential?: components["schemas"]["JsonNode"] | null;
            currentPassword?: null | string;
        };
        MemberWithdrawalNotice: {
            /** Format: int64 */
            count: number;
            handler: string;
            kept: boolean;
            name: string;
            text: string;
        };
        Notice: {
            audience: null | string;
            channel: string;
            contentHash: string;
            contents: {
                [key: string]: components["schemas"]["NoticeContent"];
            };
            createdByName: string;
            /** Format: int64 */
            id: number;
            /** @enum {string} */
            kind: "BREACH" | "POSSIBILITY" | "FOLLOW_UP" | "NOT_LEAKED";
            mail: components["schemas"]["MailDelivery"] | null;
            manualMethod: null | string;
            people: components["schemas"]["NoticePeople"] | null;
            /** Format: date */
            postingFrom: null | string;
            postingLocation: null | string;
            /** Format: date */
            postingUntil: null | string;
            /** @enum {null|string} */
            purpose: "UPDATE" | "CORRECTION" | null;
            /** Format: int32 */
            recipientCount: number | null;
            /** Format: date-time */
            sentAt: string;
            /** Format: int32 */
            unknownContactCount: number | null;
            variant: string;
        };
        NoticeContent: {
            subject: null | string;
            text: string;
        };
        NoticeDecision: {
            include: boolean | null;
            key: string;
            reason: null | string;
        };
        NoticeGroup: {
            /** @enum {string} */
            basisArticle: "WARRANT" | "A17_1_1" | "A17_1_2" | "A17_4" | "A18_2";
            /** Format: int32 */
            basisItem: number | null;
            /** @enum {null|string} */
            candidate: "INVESTIGATION" | "LEGAL_DUTY" | null;
            key: string;
            /** Format: int64 */
            recipientId: number | null;
            recipients: string[];
            /** Format: int32 */
            rowCount: number;
        };
        NoticePeople: {
            /** Format: int32 */
            firstBreachNoticed: number;
            /** Format: int32 */
            firstNoticed: number;
        };
        NoticeReview: {
            /** Format: date */
            from: string;
            groups: components["schemas"]["NoticeGroup"][];
            /** Format: date */
            to: string;
        };
        NoticeTally: {
            /** Format: int32 */
            awaitingResult: number;
            /** Format: int32 */
            leastPeople: number;
            /** Format: int32 */
            leastSubjects: number;
            /** Format: int32 */
            mostPeople: number;
            /** Format: int32 */
            mostSubjects: number;
            possibilityOutsideMail: boolean;
            resultOutsideMail: boolean;
            /** Format: int32 */
            subjects: number;
        };
        PageResponseLegalRequestView: {
            items: components["schemas"]["LegalRequestView"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponseMemberSummary: {
            items: components["schemas"]["MemberSummary"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PartyContact: {
            address: null | string;
            /** Format: email */
            email: null | string;
            name: string;
            phone: null | string;
        };
        PrivacyIncident: {
            affectedGroups: ("MEMBERS" | "FORM_SUBMITTERS" | "GUEST_COMMENTERS" | "REPORTERS" | "ADMINS" | "OTHER")[];
            /** Format: date-time */
            breachConfirmedAt: null | string;
            /** Format: date-time */
            breachNoticeDeadline: null | string;
            /** Format: date-time */
            closedAt: null | string;
            /** Format: date-time */
            createdAt: string;
            createdByName: string;
            /** @enum {string} */
            externalIntrusion: "YES" | "NO" | "UNKNOWN";
            /** Format: int64 */
            id: number;
            /** Format: int64 */
            intrusionIncidentId: number | null;
            /** Format: date-time */
            intrusionReportDeadline: null | string;
            intrusionReportNote: null | string;
            /** @enum {null|string} */
            intrusionReportStatus: "REPORTED" | "PENDING" | "COVERED" | "NOT_APPLICABLE" | null;
            /** Format: date-time */
            intrusionReportedAt: null | string;
            /** @enum {string} */
            kind: "BREACH" | "POSSIBILITY";
            /** Format: date-time */
            knownAt: string;
            knownHow: string;
            lateReason: null | string;
            mitigation: null | string;
            /** Format: date-time */
            noticeDeadline: string;
            notices: components["schemas"]["Notice"][];
            occurredNote: null | string;
            /** Format: date-time */
            reportDeadline: null | string;
            reportNote: null | string;
            reportRequired: boolean;
            /** @enum {string} */
            reportStatus: "REPORTED" | "PENDING" | "NOT_REQUIRED" | "MITIGATED";
            /** Format: date-time */
            reportedAt: null | string;
            /** @enum {string} */
            sensitiveOrUnique: "YES" | "NO" | "UNKNOWN";
            /** @enum {string} */
            status: "OPEN" | "CLOSED";
            /** Format: int32 */
            subjectEstimate: number | null;
            tally: components["schemas"]["NoticeTally"];
            title: string;
            /** Format: int32 */
            untoldFailedMails: number;
            /** Format: date-time */
            updatedAt: null | string;
            updatedByName: null | string;
            /** Format: int64 */
            version: number;
        };
        SiblingView: {
            /** Format: int64 */
            id: number;
            /** @enum {null|string} */
            stage: "WAITING_OBJECTION" | "OBJECTED" | "RESTRICTED" | "NOTICE_PENDING" | "RESUME_WINDOW" | "RESUME_DECISION" | "RESUME_SCHEDULED" | "SUIT" | "AWAITING_DISPOSITION" | "KEPT" | "SUSPENSION_PENDING" | null;
            /** Format: date */
            stageOn: null | string;
            /** @enum {string} */
            status: "OPEN" | "CLOSED";
            targets: components["schemas"]["TargetView"][];
        };
        TargetRef: {
            /** Format: int64 */
            targetId: number;
            targetType: string;
        };
        TargetView: {
            /** Format: int64 */
            id: number;
            location: null | string;
            memberAuthor: boolean;
            /** Format: int64 */
            reportId: number | null;
            reportStatus: null | string;
            /** Format: int64 */
            targetId: number;
            targetType: string;
            title: null | string;
            /** @enum {null|string} */
            titleHidden: "ILLEGAL_FILMING" | "BLOCKED" | null;
        };
        TextBlocks: {
            blocks: string[];
            locale: string;
            variant: string;
        };
        UsageNoticeLocaleMail: {
            locale: string;
            preview: components["schemas"]["MailPreview"];
        };
        UsageNoticeRecord: {
            channel: null | string;
            /** Format: int64 */
            id: number;
            mail: components["schemas"]["MailBatchResult"] | null;
            /** @enum {string} */
            method: "WRITTEN" | "EMAIL" | "PHONE" | "SMS" | "POPUP" | "OTHER";
            /** Format: date */
            noticedOn: string;
            /** Format: int32 */
            recipientCount: number;
            /** Format: date-time */
            recordedAt: string;
            /** Format: int64 */
            recordedById: number;
            recordedByName: string;
            recordedByRole: string;
            summary: string;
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
