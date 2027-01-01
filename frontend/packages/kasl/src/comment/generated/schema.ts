// 만든 파일이다. 손으로 고치지 않는다.

export interface paths {
    "/api/admin/comment-settings": {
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
                        "application/json": components["schemas"]["SettingView"][];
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
                    "application/json": components["schemas"]["SettingRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["SettingView"];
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
    "/api/admin/comment-settings/banned-words": {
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
                        "application/json": components["schemas"]["BannedWordView"][];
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
                    "application/json": components["schemas"]["BannedWordRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["BannedWordView"];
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
    "/api/admin/comment-settings/banned-words/{id}": {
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
    "/api/admin/comment-settings/blocks": {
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
                        "application/json": components["schemas"]["BlockView"][];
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
    "/api/admin/comment-settings/blocks/{id}": {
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
    "/api/admin/comment-settings/boards/{boardId}": {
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
                    boardId: number;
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
                        "application/json": components["schemas"]["BoardCommentSummary"];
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
    "/api/admin/comment-settings/guest-status": {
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
                        "application/json": components["schemas"]["GuestStatusView"];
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
    "/api/admin/comments": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query?: {
                    status?: null | string;
                    type?: null | string;
                    id?: number | null;
                    sameVisitorOf?: number | null;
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
                        "application/json": components["schemas"]["PageResponseCommentAdminView"];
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
    "/api/admin/comments/bulk": {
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
                    "application/json": components["schemas"]["BulkRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["BulkResult"][];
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
    "/api/admin/comments/guest-status": {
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
                        "application/json": components["schemas"]["GuestStatusView"];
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
    "/api/admin/comments/threads/{type}/{id}": {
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
                    type: string;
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
                        "application/json": components["schemas"]["ThreadView"];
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
    "/api/admin/comments/threads/{type}/{id}/closed": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: {
            parameters: {
                query?: never;
                header?: never;
                path: {
                    type: string;
                    id: number;
                };
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["ClosedRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["ThreadView"];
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
    "/api/admin/comments/{id}": {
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
                        "application/json": components["schemas"]["CommentAdminView"];
                    };
                };
            };
        };
        put: {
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
                    "application/json": components["schemas"]["ReplyEditRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["CommentAdminView"];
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
    "/api/admin/comments/{id}/actions": {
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
                    "application/json": components["schemas"]["CommentActionRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["CommentAdminView"];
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
    "/api/admin/comments/{id}/block-visitor": {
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
                    "application/json": components["schemas"]["BlockRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["BlockView"];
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
    "/api/admin/comments/{id}/reply": {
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
                    "application/json": components["schemas"]["ReplyRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["CommentReceipt"];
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
    "/api/admin/privacy-incidents/{id}/comment-notices": {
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
                    "application/json": components["schemas"]["CommentNoticeRequest"];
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
    "/api/admin/privacy-incidents/{id}/comment-notices/preview": {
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
                    "application/json": components["schemas"]["CommentNoticeTargetRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["CommentNoticePreview"];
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
    "/api/member/comments": {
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
                    type: string;
                    id: number;
                    page?: number;
                    comment?: number | null;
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
                        "application/json": components["schemas"]["CommentPage"];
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
                    "application/json": components["schemas"]["MemberCreateRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["CommentReceipt"];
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
    "/api/member/comments/mine": {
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
                        "application/json": components["schemas"]["MyCommentPage"];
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
    "/api/member/comments/pending": {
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
                    type: string;
                    id: number;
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
                        "application/json": components["schemas"]["CommentView"][];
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
    "/api/member/comments/post-notice": {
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
                path?: never;
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["PostNoticeRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["NoticeToggle"];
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
    "/api/member/comments/settings": {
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
                        "application/json": components["schemas"]["NoticeSettings"];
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
                    "application/json": components["schemas"]["NoticeSettings"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["NoticeSettings"];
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
    "/api/member/comments/{id}": {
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
                    id: number;
                };
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["EditRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["CommentReceipt"];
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
    "/api/member/comments/{id}/notice": {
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
                    id: number;
                };
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["NoticeToggle"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["NoticeToggle"];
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
    "/api/public/comments": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query: {
                    type: string;
                    id: number;
                    page?: number;
                    comment?: number | null;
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
                        "application/json": components["schemas"]["CommentPage"];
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
                    "application/json": components["schemas"]["GuestCreateRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["CommentReceipt"];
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
    "/api/public/comments/delete-by-link": {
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
                    "application/json": components["schemas"]["DeleteByLinkRequest"];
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
    "/api/public/comments/email-code": {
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
                    "application/json": components["schemas"]["GuestEmailCodeRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["EmailCodeState"];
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
    "/api/public/comments/email-code/extend": {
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
                        "application/json": components["schemas"]["EmailCodeExtension"];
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
    "/api/public/comments/email-code/verify": {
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
                    "application/json": components["schemas"]["EmailCodeVerifyRequest"];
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
    "/api/public/comments/email-remove": {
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
                    "application/json": components["schemas"]["EmailLinkRequest"];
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
    "/api/public/comments/form-token": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query: {
                    type: string;
                    id: number;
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
                        "application/json": components["schemas"]["FormToken"];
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
    "/api/public/comments/guest-states": {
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
                    "application/json": components["schemas"]["GuestStatesRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["GuestStates"];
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
    "/api/public/comments/notice-off": {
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
                    "application/json": components["schemas"]["NoticeOffRequest"];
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
    "/api/public/comments/targets": {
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
                        "application/json": components["schemas"]["CommentTargets"];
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
    "/api/public/comments/{id}/delete": {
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
                    "application/json": components["schemas"]["GuestDeleteRequest"];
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
    "/api/public/comments/{id}/delete-link": {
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
                    "application/json": components["schemas"]["DeleteLinkRequest"];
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
    "/api/public/comments/{id}/edit": {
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
                    "application/json": components["schemas"]["GuestEditRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["CommentReceipt"];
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
    "/api/public/comments/{id}/own": {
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
                    "application/json": components["schemas"]["GuestOwnRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["OwnComment"];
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
        BannedWordRequest: {
            word: string;
        };
        BannedWordView: {
            /** Format: date-time */
            createdAt: string;
            /** Format: int64 */
            id: number;
            word: string;
        };
        BlockRequest: {
            /** Format: int32 */
            days: number;
            reason?: null | string;
        };
        BlockView: {
            /** Format: date-time */
            createdAt: string;
            /** Format: int64 */
            id: number;
            reason: null | string;
            /** Format: date-time */
            until: string;
        };
        BoardCommentSummary: {
            /** @enum {string} */
            audience: "OFF" | "MEMBERS" | "GUESTS" | "BOTH";
            /** @enum {string} */
            guestReview: "IMMEDIATE" | "APPROVAL";
            /** @enum {string} */
            memberReview: "IMMEDIATE" | "APPROVAL";
        };
        BulkRequest: {
            /** @enum {string} */
            action: "APPROVE" | "HIDE" | "UNHIDE" | "DELETE";
            ids: number[];
            /** @enum {null|string} */
            reason?: "SPAM" | "ABUSE" | "PERSONAL_DATA" | "RIGHTS" | "OFF_TOPIC" | "OTHER" | null;
        };
        BulkResult: {
            error: null | string;
            /** Format: int64 */
            id: number;
            ok: boolean;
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
        ClosedRequest: {
            /** @enum {string} */
            mode: "OPEN" | "NEW_ONLY" | "HIDE_ALL";
            reason?: null | string;
        };
        CommentActionRequest: {
            /** @enum {string} */
            action: "APPROVE" | "HIDE" | "UNHIDE" | "DELETE";
            holdReason?: null | string;
            /** @enum {null|string} */
            reason?: "SPAM" | "ABUSE" | "PERSONAL_DATA" | "RIGHTS" | "OFF_TOPIC" | "OTHER" | null;
            /** Format: int64 */
            version?: number | null;
        };
        CommentAdminView: {
            authorKind: string;
            authorName: null | string;
            body: null | string;
            /** Format: date-time */
            createdAt: string;
            editBlockedByReport: boolean;
            /** Format: date-time */
            editedAt: null | string;
            flagReasons: string[];
            flagWord: null | string;
            /** Format: int64 */
            id: number;
            /** Format: int64 */
            ownerId: number;
            ownerType: string;
            /** Format: int64 */
            parentId: number | null;
            /** Format: int64 */
            pendingReportId: number | null;
            publicPath: null | string;
            publicState: string;
            /** @enum {string} */
            purgeCheck: "FREE" | "REASON_REQUIRED";
            reportBlocked: boolean;
            reportRemoved: boolean;
            /** Format: int32 */
            sameVisitorCount: number;
            status: string;
            threadClosed: boolean;
            title: null | string;
            underReport: boolean;
            /** Format: int64 */
            version: number;
            visitorKnown: boolean;
        };
        CommentAuthor: {
            kind: string;
            name: null | string;
        };
        CommentNoticePreview: {
            /** Format: int32 */
            commentCount: number;
            /** Format: int32 */
            mailCount: number;
            notice: components["schemas"]["ChannelPreview"] | null;
            postingMinimum: string;
            /** Format: int32 */
            unknownContactCount: number;
        };
        CommentNoticeRequest: {
            /** Format: int64 */
            draftVersion?: number | null;
            expectedCounts?: components["schemas"]["LocaleCount"][] | null;
            previewHash?: null | string;
            target?: components["schemas"]["CommentNoticeTargetRequest"] | null;
            /** Format: int64 */
            version: number;
        };
        CommentNoticeTargetRequest: {
            /** Format: date-time */
            from?: null | string;
            previousNoticeOnly?: boolean | null;
            /** Format: date-time */
            until?: null | string;
        };
        CommentPage: {
            items: components["schemas"]["CommentView"][];
            notice: components["schemas"]["PageNotice"] | null;
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            pageCount: number;
            policy: components["schemas"]["CommentPolicyView"];
            /** Format: int32 */
            total: number;
            /** Format: int64 */
            viewerId: number | null;
        };
        CommentPolicyView: {
            /** @enum {string} */
            audience: "OFF" | "MEMBERS" | "GUESTS" | "BOTH";
            closed: boolean;
            /** @enum {string} */
            closedMode: "OPEN" | "NEW_ONLY" | "HIDE_ALL";
            /** Format: int32 */
            guestPasswordMaxLength: number;
            /** Format: int32 */
            guestPasswordMinLength: number;
            guestPrivacyPolicyPending: boolean;
            /** @enum {string} */
            guestReview: "IMMEDIATE" | "APPROVAL";
            guestTermsPending: boolean;
            illegalFilmingNotice: boolean;
            /** Format: int64 */
            ipHashDays: number;
            /** Format: int32 */
            maxLength: number;
            /** @enum {string} */
            memberReview: "IMMEDIATE" | "APPROVAL";
            membersAvailable: boolean;
        };
        CommentReceipt: {
            comment: components["schemas"]["CommentView"] | null;
            /** Format: int64 */
            id: number | null;
            stateToken: null | string;
            status: string;
            /** Format: int64 */
            version: number;
        };
        CommentTargets: {
            membersOnlyTypes: string[];
        };
        CommentView: {
            author: components["schemas"]["CommentAuthor"];
            blockBasis: null | string;
            body: null | string;
            /** Format: date-time */
            createdAt: string;
            edited: boolean;
            exposureHidden: components["schemas"]["HiddenNoticeView"] | null;
            /** Format: int64 */
            id: number;
            mine: boolean | null;
            /** Format: int64 */
            parentId: number | null;
            replies: components["schemas"]["CommentView"][];
            replyNotice: boolean | null;
            state: string;
            /** Format: int64 */
            version: number | null;
        };
        DeleteByLinkRequest: {
            token: string;
        };
        DeleteLinkRequest: {
            /** Format: email */
            email: string;
            locale?: null | string;
        };
        EditRequest: {
            body: string;
            personalDataConfirmed?: boolean | null;
            /** Format: int64 */
            version?: number | null;
        };
        EmailCodeExtension: {
            /** Format: date-time */
            expiresAt: string;
            /** Format: int64 */
            expiresInSeconds: number;
            /** Format: int32 */
            extensionsLeft: number;
        };
        EmailCodeState: {
            /** Format: int64 */
            expiresInSeconds: number | null;
            /** Format: int32 */
            extensionsLeft: number | null;
            sent: boolean;
            verified: boolean;
        };
        EmailCodeVerifyRequest: {
            code: string;
        };
        EmailLinkRequest: {
            token: string;
        };
        ExposureFinding: {
            /** Format: int32 */
            count: number;
            field: string;
            /** @enum {string} */
            grade: "CERTAIN" | "SUSPECT";
            /** @enum {string} */
            kind: "RESIDENT_NUMBER" | "FOREIGNER_NUMBER" | "PASSPORT_NUMBER" | "DRIVER_LICENSE" | "CARD_NUMBER" | "ACCOUNT_NUMBER" | "PHONE" | "EMAIL";
            list: boolean;
        };
        FormToken: {
            token: string;
        };
        GuestCreateRequest: {
            body: string;
            /** Format: email */
            email?: null | string;
            emailConsent?: boolean | null;
            /** Format: int64 */
            id: number;
            nickname: string;
            /** Format: int64 */
            parentId?: number | null;
            password: string;
            personalDataConfirmed?: boolean | null;
            replyNotice?: boolean | null;
            token?: null | string;
            type: string;
            website?: null | string;
        };
        GuestDeleteRequest: {
            password: string;
        };
        GuestEditRequest: {
            body: string;
            password: string;
            personalDataConfirmed?: boolean | null;
            /** Format: int64 */
            version?: number | null;
        };
        GuestEmailCodeRequest: {
            comment: components["schemas"]["GuestCreateRequest"];
            resend?: boolean | null;
        };
        GuestOwnRequest: {
            password: string;
        };
        GuestStateRequest: {
            /** Format: int64 */
            id: number;
            token: string;
        };
        GuestStateView: {
            /** Format: int64 */
            id: number;
            /** @enum {string} */
            state: "PENDING" | "PUBLISHED" | "HIDDEN" | "LISTED" | "DELETED" | "UNKNOWN";
        };
        GuestStates: {
            items: components["schemas"]["GuestStateView"][];
        };
        GuestStatesRequest: {
            comments: components["schemas"]["GuestStateRequest"][];
        };
        GuestStatusView: {
            blockedByPrivacy: boolean;
            blockedByTerms: boolean;
            guestsOnly: boolean;
        };
        HiddenNoticeView: {
            /** Format: date-time */
            authorEditedAt: null | string;
            found: components["schemas"]["ExposureFinding"][];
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
        MemberCreateRequest: {
            body: string;
            /** Format: int64 */
            id: number;
            /** Format: int64 */
            parentId?: number | null;
            personalDataConfirmed?: boolean | null;
            type: string;
            /** Format: int64 */
            writerId: number;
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
        MyComment: {
            blockBasis: null | string;
            body: string;
            /** Format: date-time */
            createdAt: string;
            edited: boolean;
            exposureHidden: components["schemas"]["HiddenNoticeView"] | null;
            /** Format: int64 */
            id: number;
            reply: boolean;
            state: string;
            target: components["schemas"]["MyCommentTarget"] | null;
            /** Format: int64 */
            version: number;
        };
        MyCommentPage: {
            items: components["schemas"]["MyComment"][];
            /** Format: int32 */
            maxLength: number;
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            pageCount: number;
            /** Format: int32 */
            total: number;
        };
        MyCommentTarget: {
            locale: string;
            path: string;
            title: string;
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
        NoticeOffRequest: {
            token: string;
        };
        NoticePeople: {
            /** Format: int32 */
            firstBreachNoticed: number;
            /** Format: int32 */
            firstNoticed: number;
        };
        NoticeSettings: {
            notice: boolean;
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
        NoticeToggle: {
            enabled: boolean;
        };
        OwnComment: {
            body: string;
            exposureHidden: components["schemas"]["HiddenNoticeView"];
            /** Format: int64 */
            id: number;
            state: string;
            /** Format: int64 */
            version: number;
        };
        PageNotice: {
            all: boolean;
            post: boolean | null;
        };
        PageResponseCommentAdminView: {
            items: components["schemas"]["CommentAdminView"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PostNoticeRequest: {
            enabled: boolean;
            /** Format: int64 */
            id: number;
            type: string;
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
        ReplyEditRequest: {
            body: string;
            /** Format: int64 */
            version: number;
        };
        ReplyRequest: {
            body: string;
        };
        SettingRequest: {
            /** @enum {string} */
            audience: "OFF" | "MEMBERS" | "GUESTS" | "BOTH";
            /** @enum {string} */
            guestReview: "IMMEDIATE" | "APPROVAL";
            /** @enum {string} */
            memberReview: "IMMEDIATE" | "APPROVAL";
            scope: string;
            type: string;
            /** Format: int64 */
            version?: number | null;
        };
        SettingView: {
            /** @enum {string} */
            audience: "OFF" | "MEMBERS" | "GUESTS" | "BOTH";
            customized: boolean;
            /** @enum {string} */
            defaultAudience: "OFF" | "MEMBERS" | "GUESTS" | "BOTH";
            /** @enum {string} */
            guestReview: "IMMEDIATE" | "APPROVAL";
            /** @enum {string} */
            memberReview: "IMMEDIATE" | "APPROVAL";
            membersOnly: boolean;
            menu: string;
            scope: string;
            scopeLabel: null | string;
            type: string;
            /** Format: int64 */
            version: number;
        };
        TextBlocks: {
            blocks: string[];
            locale: string;
            variant: string;
        };
        ThreadView: {
            accepting: boolean;
            closed: boolean;
            /** Format: date-time */
            closedAt: null | string;
            /** @enum {string} */
            mode: "OPEN" | "NEW_ONLY" | "HIDE_ALL";
            /** Format: int64 */
            ownerId: number;
            ownerType: string;
            /** Format: int32 */
            publicCount: number;
            reason: null | string;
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
