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
    "/api/admin/report-objection-settings": {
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
                        "application/json": components["schemas"]["ReportObjectionSettingsView"];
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
                    "application/json": components["schemas"]["ReportObjectionSettingsRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["ReportObjectionSettingsView"];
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
    "/api/admin/reports": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query?: {
                    status?: "OPEN" | "BLOCKED" | "REMOVED" | "DISMISSED" | "RESTORED" | null;
                    held?: boolean;
                    overdue?: boolean;
                    objection?: boolean;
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
                        "application/json": components["schemas"]["PageResponseReportView"];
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
    "/api/admin/reports/agency": {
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
                    "application/json": components["schemas"]["ReportAgencyRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["ReportView"];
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
    "/api/admin/reports/export": {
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
    "/api/admin/reports/operator": {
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
                    "application/json": components["schemas"]["ReportOperatorRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["ReportView"];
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
    "/api/admin/reports/registration": {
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
                        "application/json": components["schemas"]["ReportRegistrationView"];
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
    "/api/admin/reports/retention": {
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
                        "application/json": components["schemas"]["ReportRetentionView"];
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
    "/api/admin/reports/target-types": {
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
    "/api/admin/reports/targets/{type}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query: {
                    q: string;
                    page?: number;
                    size?: number;
                };
                header?: never;
                path: {
                    type: string;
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
                        "application/json": components["schemas"]["PageResponseReportTargetCandidateView"];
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
    "/api/admin/reports/{id}": {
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
                        "application/json": components["schemas"]["ReportView"];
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
    "/api/admin/reports/{id}/formal": {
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
                        "application/json": components["schemas"]["ReportFormalView"];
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
    "/api/admin/reports/{id}/handle": {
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
                    "application/json": components["schemas"]["ReportHandleRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["ReportView"];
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
    "/api/admin/reports/{id}/held-content": {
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
                        "application/json": components["schemas"]["ReportHeldContentView"];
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
    "/api/admin/reports/{id}/notice-extension": {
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
                    "application/json": components["schemas"]["ReportNoticeExtensionRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["ReportView"];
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
    "/api/admin/reports/{id}/objection-answer": {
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
                    "application/json": components["schemas"]["ReportObjectionAnswerRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["ReportView"];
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
    "/api/admin/reports/{id}/preview": {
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
                        "application/json": components["schemas"]["ReportPreviewView"];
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
    "/api/admin/reports/{id}/same-images": {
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
                        "application/json": components["schemas"]["ReportSameImagesView"];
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
    "/api/member/report-objections": {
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
                    "application/json": components["schemas"]["ReportMemberObjectionRequest"];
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
    "/api/public/report-objections": {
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
                    "application/json": components["schemas"]["ReportObjectionRequest"];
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
    "/api/public/reports": {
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
                    "application/json": components["schemas"]["ReportRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["ReportReceipt"];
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
    "/api/public/reports/formal": {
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
                    "application/json": components["schemas"]["ReportFormalRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["ReportFormalReceipt"];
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
    "/api/public/reports/options": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query: {
                    targetType: string;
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
                        "application/json": components["schemas"]["ReportOptionsView"];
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
    "/api/public/reports/overseas-transfers": {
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
                        "application/json": components["schemas"]["ReportTransfersView"];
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
        AlertOnReceiptType: {
            name: string;
            reason: string;
            type: string;
        };
        ApplicantNotice: {
            /** @enum {null|string} */
            channel: "EMAIL" | "DOCUMENT" | "PHONE" | "OTHER" | "INQUIRY" | "POST" | null;
            /** Format: date */
            notifiedOn: null | string;
            skipReason: null | string;
        };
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
        HeldContext: {
            body: null | string;
            /** Format: int64 */
            id: number;
            title: null | string;
            type: string;
        };
        HeldFile: {
            name: string;
            url: string;
        };
        InvestigatorReport: {
            agency: string;
            receipt: null | string;
            /** Format: date */
            reportedOn: string;
        };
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
        MeasureView: {
            /** @enum {string} */
            authorNotice: "ALWAYS" | "CHOOSE" | "NONE";
            blocks: boolean;
            /** @enum {string} */
            measure: "DELETE" | "RESTRICT" | "DELETE_OR_BLOCK" | "SUSPEND_USER" | "TERMINATE_USER" | "YOUTH_LABEL" | "WARNING" | "DELETE_OR_STOP" | "BLOCK_ACCESS" | "SUSPEND_ACCOUNT" | "SUSPEND_BOARD" | "PROVIDE_INFO" | "STOP";
            noticeRecommended: boolean;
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
        PageResponseReportTargetCandidateView: {
            items: components["schemas"]["ReportTargetCandidateView"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponseReportView: {
            items: components["schemas"]["ReportView"][];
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
        PreviewLink: {
            /** @enum {string} */
            kind: "IMAGE" | "ATTACHMENT";
            name: string;
            url: null | string;
        };
        PublicFormTransfer: {
            consentRequired: boolean;
            items: components["schemas"]["PublicFormTransferItem"][];
            refusal: string;
        };
        PublicFormTransferItem: {
            contact: string;
            country: string;
            purpose: string;
            recipient: string;
            retention: string;
            sentItems: string;
            whenHow: string;
        };
        ReportAgencyRequest: {
            agencyName?: null | string;
            /** @enum {string} */
            channel: "EMAIL" | "DOCUMENT" | "PHONE" | "OTHER" | "INQUIRY" | "POST";
            detail?: null | string;
            illegalKinds?: ("NONCONSENSUAL_FILMING" | "NONCONSENSUAL_DISTRIBUTION" | "SYNTHETIC_MEDIA" | "SYNTHETIC_MEDIA_DISTRIBUTION" | "CHILD_SEXUAL_EXPLOITATION")[] | null;
            /** @enum {null|string} */
            reason?: "RIGHTS_INFRINGEMENT" | "ILLEGAL_FILMING" | "ILLEGAL_CONTENT" | "SPAM" | "ABUSE" | "OTHER" | null;
            /** @enum {null|string} */
            requestKind?: "AGENCY" | "PERSONAL" | null;
            /** Format: int64 */
            targetId: number;
            targetType: string;
        };
        ReportDeletion: {
            /** @enum {string} */
            cause: "AUTHOR" | "OWNER_PURGED" | "CONTENT_PURGE";
            /** Format: date-time */
            requestedAt: string;
        };
        ReportFormalReceipt: {
            /** Format: date */
            noticeDueOn: string;
            /** Format: date-time */
            receivedAt: string;
        };
        ReportFormalRequest: {
            /** Format: date */
            birthDate?: null | string;
            consent: boolean;
            /** Format: email */
            email: string;
            locale?: null | string;
            name: string;
            phone: string;
            token: string;
        };
        ReportFormalView: {
            /** Format: date */
            birthDate: null | string;
            consentVersion: string;
            /** Format: date-time */
            consentedAt: string;
            email: string;
            illegalKinds: ("NONCONSENSUAL_FILMING" | "NONCONSENSUAL_DISTRIBUTION" | "SYNTHETIC_MEDIA" | "SYNTHETIC_MEDIA_DISTRIBUTION" | "CHILD_SEXUAL_EXPLOITATION")[];
            location: null | string;
            name: string;
            phone: string;
            /** Format: int64 */
            reportId: number;
            /** Format: date-time */
            reportedAt: string;
        };
        ReportHandleRequest: {
            /** @enum {string} */
            action: "TEMPORARY_BLOCK" | "BLOCK" | "REMOVE" | "DISMISS" | "RESTORE" | "REVIEW_REQUEST" | "REVIEW_RESULT";
            /** @enum {null|string} */
            applicantNoticeChannel?: "EMAIL" | "DOCUMENT" | "PHONE" | "OTHER" | "INQUIRY" | "POST" | null;
            applicantNoticeSkipReason?: null | string;
            /** Format: date */
            applicantNotifiedOn?: null | string;
            confirmedNotIllegal?: boolean | null;
            /** Format: int32 */
            days?: number | null;
            illegalKinds?: ("NONCONSENSUAL_FILMING" | "NONCONSENSUAL_DISTRIBUTION" | "SYNTHETIC_MEDIA" | "SYNTHETIC_MEDIA_DISTRIBUTION" | "CHILD_SEXUAL_EXPLOITATION")[] | null;
            investigatorAgency?: null | string;
            investigatorReceipt?: null | string;
            /** Format: date */
            investigatorReportedOn?: null | string;
            note: string;
            objectionAnswer?: null | string;
            /** Format: date */
            reviewDate?: null | string;
            reviewReason?: null | string;
            /** @enum {null|string} */
            reviewResult?: "APPLICABLE" | "NOT_APPLICABLE" | "NOT_REVIEWED" | null;
            /** Format: int64 */
            version: number;
        };
        ReportHandling: {
            /** @enum {string} */
            action: "TEMPORARY_BLOCK" | "BLOCK" | "REMOVE" | "DISMISS" | "RESTORE" | "REVIEW_REQUEST" | "REVIEW_RESULT";
            /** Format: date-time */
            handledAt: string;
            handledByName: null | string;
            note: null | string;
            /** @enum {string} */
            result: "OPEN" | "BLOCKED" | "REMOVED" | "DISMISSED" | "RESTORED";
        };
        ReportHeldContentView: {
            author: null | string;
            body: null | string;
            context: components["schemas"]["HeldContext"] | null;
            files: components["schemas"]["HeldFile"][];
            /** Format: int64 */
            reportId: number;
            title: null | string;
        };
        ReportMemberObjectionRequest: {
            body: string;
            /** Format: int64 */
            targetId: number;
            targetType: string;
        };
        ReportNotice: {
            /** Format: date */
            dueOn: string;
            /** Format: date */
            extendedUntil: null | string;
            extensionLimited: boolean;
            extensionReason: null | string;
            /** Format: date-time */
            notifiedAt: null | string;
            overdue: boolean;
            /** Format: int32 */
            overdueDays: number;
        };
        ReportNoticeExtensionRequest: {
            reason: string;
            /** Format: date */
            until: string;
            /** Format: int64 */
            version: number;
        };
        ReportObjectionAnswerRequest: {
            answer: string;
            /** Format: int64 */
            version: number;
        };
        ReportObjectionRequest: {
            body: string;
            token: string;
        };
        ReportObjectionSettingsRequest: {
            /** @enum {string} */
            channel: "CONTACT" | "FORM";
            reason: string;
            /** Format: int32 */
            removalDays?: number | null;
            version: string;
        };
        ReportObjectionSettingsView: {
            /** @enum {string} */
            channel: "CONTACT" | "FORM";
            /** Format: int32 */
            maxDays: number;
            pagePath: null | string;
            /** Format: int32 */
            recordMonths: number;
            /** Format: int32 */
            removalDays: number | null;
            version: string;
        };
        ReportObjectionView: {
            answer: null | string;
            /** Format: date-time */
            answeredAt: null | string;
            answeredByName: null | string;
            body: string;
            /** Format: int64 */
            reportId: number;
            /** @enum {null|string} */
            result: "KEPT" | "RELEASED" | "REMOVED" | null;
            /** @enum {string} */
            status: "AVAILABLE" | "RECEIVED" | "ANSWERED";
            /** Format: date-time */
            submittedAt: string;
        };
        ReportOperatorRequest: {
            /** @enum {string} */
            action: "TEMPORARY_BLOCK" | "BLOCK" | "REMOVE" | "DISMISS" | "RESTORE" | "REVIEW_REQUEST" | "REVIEW_RESULT";
            /** Format: int32 */
            days?: number | null;
            illegalKinds?: ("NONCONSENSUAL_FILMING" | "NONCONSENSUAL_DISTRIBUTION" | "SYNTHETIC_MEDIA" | "SYNTHETIC_MEDIA_DISTRIBUTION" | "CHILD_SEXUAL_EXPLOITATION")[] | null;
            investigatorAgency?: null | string;
            investigatorReceipt?: null | string;
            /** Format: date */
            investigatorReportedOn?: null | string;
            note: string;
            /** @enum {string} */
            reason: "RIGHTS_INFRINGEMENT" | "ILLEGAL_FILMING" | "ILLEGAL_CONTENT" | "SPAM" | "ABUSE" | "OTHER";
            /** Format: int64 */
            targetId: number;
            targetType: string;
        };
        ReportOptionsView: {
            reasons: ("RIGHTS_INFRINGEMENT" | "ILLEGAL_FILMING" | "ILLEGAL_CONTENT" | "SPAM" | "ABUSE" | "OTHER")[];
        };
        ReportPreviewView: {
            body: string;
            links: components["schemas"]["PreviewLink"][];
            /** Format: int64 */
            reportId: number;
        };
        ReportReceipt: {
            /** Format: date-time */
            formalExpiresAt: null | string;
            formalToken: null | string;
            /** Format: date-time */
            receivedAt: string;
            reviewProvision: boolean;
        };
        ReportRegistrationView: {
            alertOnReceiptTypes: components["schemas"]["AlertOnReceiptType"][];
            alertRecipients: boolean;
            /** Format: int32 */
            maxMeasureDays: number;
            termsInForce: boolean;
        };
        ReportRequest: {
            detail?: null | string;
            /** Format: email */
            email?: null | string;
            emailConsent?: boolean | null;
            illegalKinds?: ("NONCONSENSUAL_FILMING" | "NONCONSENSUAL_DISTRIBUTION" | "SYNTHETIC_MEDIA" | "SYNTHETIC_MEDIA_DISTRIBUTION" | "CHILD_SEXUAL_EXPLOITATION")[] | null;
            locale?: null | string;
            /** @enum {string} */
            reason: "RIGHTS_INFRINGEMENT" | "ILLEGAL_FILMING" | "ILLEGAL_CONTENT" | "SPAM" | "ABUSE" | "OTHER";
            /** Format: int64 */
            targetId: number;
            targetType: string;
        };
        ReportRetentionView: {
            /** Format: int32 */
            illegalFilmingYears: number;
            /** Format: int32 */
            years: number;
        };
        ReportReview: {
            reason: null | string;
            /** Format: date */
            repliedOn: null | string;
            /** Format: date */
            requestedOn: string;
            /** @enum {null|string} */
            result: "APPLICABLE" | "NOT_APPLICABLE" | "NOT_REVIEWED" | null;
        };
        ReportSameImagesView: {
            illegalFilming: boolean;
            places: components["schemas"]["SameImagePlace"][];
        };
        ReportTargetCandidateView: {
            author: null | string;
            /** Format: date */
            date: null | string;
            detail: null | string;
            /** Format: int64 */
            id: number;
            label: string;
            publicPath: null | string;
            status: null | string;
            type: string;
        };
        ReportTransfersView: {
            formal: components["schemas"]["PublicFormTransfer"] | null;
            rights: components["schemas"]["PublicFormTransfer"] | null;
        };
        ReportView: {
            /** @enum {null|string} */
            agencyChannel: "EMAIL" | "DOCUMENT" | "PHONE" | "OTHER" | "INQUIRY" | "POST" | null;
            agencyName: null | string;
            alertOnReceiptReason: null | string;
            applicantNotice: components["schemas"]["ApplicantNotice"] | null;
            applicantNoticeRequired: boolean;
            /** @enum {null|string} */
            authorHideNotice: "SENT" | "NO_ADDRESS" | "NOT_SENT" | null;
            /** @enum {null|string} */
            authorReleaseNotice: "SENT" | "NO_ADDRESS" | "NOT_SENT" | null;
            /** @enum {null|string} */
            autoBlockSkipped: "REVIEWED_BEFORE" | "GUEST_LIMIT" | "MEMBER_LIMIT" | "TARGET_POLICY" | null;
            autoBlocked: boolean;
            blockedByOther: boolean;
            confirmNotIllegal: null | string;
            /** Format: date-time */
            createdAt: string;
            deletion: components["schemas"]["ReportDeletion"] | null;
            detail: null | string;
            formal: boolean;
            formalWithoutReview: boolean;
            handleNote: null | string;
            /** Format: date-time */
            handledAt: null | string;
            handledByName: null | string;
            history: components["schemas"]["ReportHandling"][];
            /** Format: int64 */
            id: number;
            illegalFilming: boolean;
            illegalKinds: ("NONCONSENSUAL_FILMING" | "NONCONSENSUAL_DISTRIBUTION" | "SYNTHETIC_MEDIA" | "SYNTHETIC_MEDIA_DISTRIBUTION" | "CHILD_SEXUAL_EXPLOITATION")[];
            /** Format: date-time */
            illegalMarkedAt: null | string;
            investigatorReport: components["schemas"]["InvestigatorReport"] | null;
            /** Format: int64 */
            legalRequestId: number | null;
            location: null | string;
            /** Format: int32 */
            maxMeasureDays: number;
            /** Format: date-time */
            measureLimit: null | string;
            /** Format: date-time */
            measureStartedAt: null | string;
            /** Format: date-time */
            measureUntil: null | string;
            notice: components["schemas"]["ReportNotice"] | null;
            objection: components["schemas"]["ReportObjectionView"] | null;
            /** @enum {null|string} */
            objectionStatus: "AVAILABLE" | "RECEIVED" | "ANSWERED" | null;
            /** @enum {string} */
            reason: "RIGHTS_INFRINGEMENT" | "ILLEGAL_FILMING" | "ILLEGAL_CONTENT" | "SPAM" | "ABUSE" | "OTHER";
            /** @enum {string} */
            reporter: "MEMBER" | "GUEST" | "AGENCY" | "PERSONAL" | "OPERATOR";
            reporterContact: boolean;
            review: components["schemas"]["ReportReview"] | null;
            /** @enum {string} */
            status: "OPEN" | "BLOCKED" | "REMOVED" | "DISMISSED" | "RESTORED";
            /** Format: int64 */
            targetId: number;
            /** @enum {null|string} */
            targetPreview: "SHOWN" | "FOLDED" | null;
            targetTitle: null | string;
            /** @enum {null|string} */
            targetTitleHidden: "ILLEGAL_FILMING" | "BLOCKED" | null;
            targetType: string;
            targetTypeName: string;
            targetVisible: boolean | null;
            /** Format: int64 */
            version: number;
        };
        SameImagePlace: {
            /** Format: int64 */
            ownerId: number;
            ownerType: string;
            typeName: string;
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
    };
    responses: never;
    parameters: never;
    requestBodies: never;
    headers: never;
    pathItems: never;
}
export type $defs = Record<string, never>;
export type operations = Record<string, never>;
