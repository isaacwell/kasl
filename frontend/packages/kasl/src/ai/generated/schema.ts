// 만든 파일이다. 손으로 고치지 않는다.

export interface paths {
    "/api/admin/ai/alt-text": {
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
                    "application/json": components["schemas"]["AiAltTextRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["AiAltTextView"];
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
    "/api/admin/ai/assistant/chat": {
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
                    "application/json": components["schemas"]["ChatRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["ChatReply"];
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
    "/api/admin/ai/assistant/chat/actions/{actionId}": {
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
                    actionId: string;
                };
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["ActionRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["ActionResult"];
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
    "/api/admin/ai/assistant/status": {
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
                        "application/json": components["schemas"]["AssistantStatus"];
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
    "/api/admin/ai/glossary": {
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
                        "application/json": components["schemas"]["AiGlossaryView"];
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
                    "application/json": components["schemas"]["AiGlossaryUpdateRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["AiGlossaryView"];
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
    "/api/admin/ai/status": {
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
                        "application/json": components["schemas"]["AiStatusView"];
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
    "/api/admin/ai/tasks/{key}/run": {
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
                    key: string;
                };
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["AiTaskRunRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["AiTaskRunView"];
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
    "/api/admin/ai/translations/{type}/{id}/draft": {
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
                    type: string;
                    id: number;
                };
                cookie?: never;
            };
            requestBody: {
                content: {
                    "application/json": components["schemas"]["AiTranslationRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["TranslationSuggestion"];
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
    "/api/admin/ai/usage": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query?: {
                    month?: null | string;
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
                        "application/json": components["schemas"]["AiUsageView"];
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
    "/api/public/ai/chat": {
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
                    "application/json": components["schemas"]["VisitorRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["VisitorReply"];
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
    "/api/public/ai/status": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query?: {
                    locale?: null | string;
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
                        "application/json": components["schemas"]["VisitorStatus"];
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
        ActionRequest: {
            decision: string;
            state: string;
        };
        ActionResult: {
            /** Format: date-time */
            executedAt: null | string;
            id: string;
            result: null | string;
            state: string;
            /** @enum {string} */
            status: "EXECUTED" | "REJECTED" | "FAILED";
            tool: string;
        };
        AiAdminLimitView: {
            /** Format: int32 */
            dailyLimit: number;
            /** Format: int32 */
            usedToday: number;
        };
        AiAltTextRequest: {
            context?: null | string;
            fileId: string;
            imageSendConfirmed?: boolean | null;
            personalDataConfirmed?: boolean | null;
            target?: components["schemas"]["AiTargetRequest"] | null;
        };
        AiAltTextView: {
            aiGenerated: boolean;
            alt: string;
            fileId: string;
            imageText: string;
            longDescription: string;
            model: string;
            provider: string;
            uncertain: boolean;
        };
        AiEventView: {
            event: string;
            /** Format: int64 */
            hits: number;
            profile: string;
        };
        AiGlossaryTermView: {
            term: string;
            translations: {
                [key: string]: string;
            };
        };
        AiGlossaryUpdateRequest: {
            keep: string[];
            terms: components["schemas"]["AiGlossaryTermView"][];
            /** Format: int64 */
            version?: number | null;
        };
        AiGlossaryView: {
            canUpdate: boolean;
            keep: string[];
            locales: string[];
            terms: components["schemas"]["AiGlossaryTermView"][];
            /** Format: int64 */
            version: number | null;
        };
        AiQuotaView: {
            key: string;
            /** Format: date-time */
            since: string;
        };
        AiStatusView: {
            available: boolean;
            enabled: boolean;
            limit: components["schemas"]["AiAdminLimitView"];
            paused: boolean;
            provider: null | string;
            tasks: components["schemas"]["AiTaskView"][];
            visitorBlockedByPrivacy: boolean;
        };
        AiTargetRequest: {
            /** Format: int64 */
            id?: number | null;
            menu: string;
        };
        AiTaskRunRequest: {
            input: {
                [key: string]: string;
            };
            personalDataConfirmed?: boolean | null;
            target?: components["schemas"]["AiTargetRequest"] | null;
        };
        AiTaskRunView: {
            aiGenerated: boolean;
            confirmedPersonalData: string[];
            data: null | {
                [key: string]: unknown;
            };
            maskedPersonalData: string[];
            model: string;
            promptVersion: string;
            provider: string;
            task: string;
            text: null | string;
        };
        AiTaskUsageView: {
            /** Format: int64 */
            failures: number;
            /** Format: int64 */
            inputTokens: number;
            label: string;
            /** Format: int64 */
            outputTokens: number;
            /** Format: int64 */
            requests: number;
            task: string;
        };
        AiTaskView: {
            editTarget: boolean;
            htmlFields: string[];
            inputs: string[];
            key: string;
            label: string;
            /** Format: int32 */
            maxInputChars: number;
            /** @enum {string} */
            output: "TEXT" | "HTML" | "JSON";
            runnable: boolean;
        };
        AiTranslationRequest: {
            locale: string;
            personalDataConfirmed?: boolean | null;
        };
        AiUsageView: {
            events: components["schemas"]["AiEventView"][];
            /** Format: int64 */
            inputTokens: number;
            month: string;
            /** Format: int64 */
            outputTokens: number;
            quota: components["schemas"]["AiQuotaView"][];
            /** Format: int64 */
            requests: number;
            tasks: components["schemas"]["AiTaskUsageView"][];
        };
        AssistantStatus: {
            available: boolean;
            enabled: boolean;
            /** Format: int32 */
            maxInputChars: number;
            /** Format: int32 */
            maxMessages: number;
            /** Format: int32 */
            maxToolCalls: number;
            tools: components["schemas"]["ToolView"][];
        };
        ChatAction: {
            /** Format: date-time */
            expiresAt: string;
            id: string;
            label: string;
            /** @enum {string} */
            status: "PENDING" | "EXECUTED" | "REJECTED" | "FAILED";
            summary: string;
            tool: string;
        };
        ChatReply: {
            actions: components["schemas"]["ChatAction"][];
            aiGenerated: boolean;
            conversationId: string;
            model: string;
            /** @enum {null|string} */
            notice: "REFUSED" | "TRUNCATED" | "TOOL_LIMIT" | "FAILED" | null;
            provider: string;
            /** Format: int32 */
            remainingQuestions: number;
            reply: string;
            /** @enum {string} */
            replyFormat: "TEXT";
            state: string;
            toolCalls: components["schemas"]["ChatToolCall"][];
        };
        ChatRequest: {
            message: string;
            personalDataConfirmed?: boolean | null;
            state?: null | string;
        };
        ChatToolCall: {
            label: string;
            /** @enum {string} */
            status: "DONE" | "FAILED" | "PENDING_CONFIRMATION" | "SKIPPED";
            tool: string;
        };
        ImageSuggestion: {
            alt: string;
            /** @enum {string} */
            altState: "DESCRIBED" | "DECORATIVE" | "REQUESTED";
            fileId: string;
            longDescription: string;
            translated: boolean;
        };
        ToolView: {
            label: string;
            name: string;
            /** @enum {string} */
            risk: "READ" | "WRITE";
        };
        TranslationSuggestion: {
            aiGenerated: boolean;
            bodyHtml: string;
            confirmedPersonalData: string[];
            glossaryApplied: string[];
            /** Format: int64 */
            id: number;
            images: components["schemas"]["ImageSuggestion"][];
            keptTerms: string[];
            maskedPersonalData: string[];
            model: string;
            provider: string;
            sourceLocale: string;
            targetLocale: string;
            title: string;
            type: string;
        };
        VisitorReply: {
            aiGenerated: boolean;
            contactPath: null | string;
            conversationId: string;
            /** @enum {null|string} */
            notice: "REFUSED" | "TRUNCATED" | "TOOL_LIMIT" | "FAILED" | null;
            /** Format: int32 */
            remainingQuestions: number;
            reply: string;
            /** @enum {string} */
            replyFormat: "TEXT";
            state: string;
        };
        VisitorRequest: {
            locale?: null | string;
            message: string;
            sessionId: string;
            state?: null | string;
        };
        VisitorStatus: {
            aiNotice: string;
            available: boolean;
            contactPath: null | string;
            intro: null | string;
            introLocale: null | string;
            /** Format: int32 */
            maxInputChars: number;
            /** Format: int32 */
            maxQuestions: number;
            name: string;
            nameLocale: string;
            pages: string[] | null;
            privacyNotice: string;
            privacyPolicyPending: boolean;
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
