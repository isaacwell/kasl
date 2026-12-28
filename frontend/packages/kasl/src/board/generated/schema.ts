// 만든 파일이다. 손으로 고치지 않는다.

import type { RenderedHtml } from '../../api/rendered-html.ts';

export interface paths {
    "/api/admin/board-posts": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query?: {
                    boardId?: number | null;
                    locale?: null | string;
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
                        "application/json": components["schemas"]["PageResponseBoardPostAdminItem"];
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
                    "application/json": components["schemas"]["BoardPostRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["BoardPostAdminDetail"];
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
    "/api/admin/board-posts/boards": {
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
                        "application/json": components["schemas"]["BoardChoice"][];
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
    "/api/admin/board-posts/{id}": {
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
                        "application/json": components["schemas"]["BoardPostAdminDetail"];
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
                    "application/json": components["schemas"]["BoardPostRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["BoardPostAdminDetail"];
                    };
                };
            };
        };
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
    "/api/admin/board-posts/{id}/preview": {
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
                        "application/json": components["schemas"]["BoardPostDetail"];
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
    "/api/admin/board-posts/{id}/status": {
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
                    "application/json": components["schemas"]["PublishStatusRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["BoardPostAdminDetail"];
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
    "/api/admin/boards": {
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
                        "application/json": components["schemas"]["BoardAdminView"][];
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
    "/api/admin/boards/{id}": {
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
                        "application/json": components["schemas"]["BoardAdminView"];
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
                    "application/json": components["schemas"]["BoardRequest"];
                };
            };
            responses: {
                /** @description OK */
                200: {
                    headers: {
                        [name: string]: unknown;
                    };
                    content: {
                        "application/json": components["schemas"]["BoardAdminView"];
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
    "/api/public/board-posts": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: {
            parameters: {
                query?: {
                    board?: null | string;
                    category?: number | null;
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
                        "application/json": components["schemas"]["PageResponseBoardPostSummary"];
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
    "/api/public/board-posts/{id}": {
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
                        "application/json": components["schemas"]["BoardPostDetail"];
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
    "/api/public/boards/{slug}": {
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
                    slug: string;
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
                        "application/json": components["schemas"]["BoardView"];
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
        BoardAdminView: {
            categories: components["schemas"]["BoardCategoryAdminView"][];
            description: string;
            descriptions: {
                [key: string]: string;
            };
            /** Format: int64 */
            id: number;
            name: string;
            open: boolean;
            /** Format: int64 */
            postCount: number;
            slug: string;
            /** Format: date-time */
            updatedAt: string;
            /** Format: int64 */
            version: number;
        };
        BoardCategoryAdminView: {
            /** Format: int64 */
            id: number;
            name: string;
            names: {
                [key: string]: string;
            };
            /** Format: int64 */
            postCount: number;
        };
        BoardCategoryRemovalRequest: {
            /** Format: int64 */
            id: number;
            /** Format: int64 */
            moveTo?: number | null;
        };
        BoardCategoryRequest: {
            /** Format: int64 */
            id?: number | null;
            name: string;
            names?: null | {
                [key: string]: string;
            };
        };
        BoardCategoryView: {
            /** Format: int64 */
            id: number;
            locale: string;
            name: string;
        };
        BoardChoice: {
            categories: components["schemas"]["BoardCategoryView"][];
            /** Format: int64 */
            id: number;
            name: string;
            open: boolean;
            slug: string;
        };
        BoardPostAdminDetail: {
            /** @enum {null|string} */
            aiAssist: "WRITING" | "TRANSLATION" | null;
            attachments: components["schemas"]["BoardPostAttachment"][];
            /** Format: int64 */
            boardId: number;
            body: components["schemas"]["BodyView"];
            /** Format: int64 */
            categoryId: number | null;
            /** Format: int64 */
            id: number;
            locale: string;
            /** Format: int32 */
            missingDescriptions: number;
            pinned: boolean;
            /** Format: date-time */
            publishedAt: null | string;
            /** Format: date-time */
            scheduledAt: null | string;
            /** @enum {string} */
            status: "DRAFT" | "SCHEDULED" | "PUBLISHED" | "HIDDEN";
            title: string;
            /** Format: date-time */
            updatedAt: string;
            /** Format: int64 */
            version: number;
        };
        BoardPostAdminItem: {
            /** @enum {null|string} */
            aiAssist: "WRITING" | "TRANSLATION" | null;
            /** Format: int64 */
            boardId: number;
            boardName: string;
            boardOpen: boolean;
            category: components["schemas"]["BoardCategoryView"] | null;
            /** Format: int64 */
            id: number;
            locale: string;
            pinned: boolean;
            /** Format: date-time */
            publishedAt: null | string;
            /** Format: date-time */
            scheduledAt: null | string;
            /** @enum {string} */
            status: "DRAFT" | "SCHEDULED" | "PUBLISHED" | "HIDDEN";
            title: string;
            /** Format: date-time */
            updatedAt: string;
            /** Format: int64 */
            version: number;
        };
        BoardPostAttachment: {
            fileId: string;
            name: string;
            /** Format: int64 */
            sizeBytes: number;
        };
        BoardPostDetail: {
            /** @enum {null|string} */
            aiAssist: "WRITING" | "TRANSLATION" | null;
            attachments: components["schemas"]["PublicDocument"][];
            board: components["schemas"]["BoardRef"];
            category: components["schemas"]["BoardCategoryView"] | null;
            /** Format: int64 */
            id: number;
            locale: string;
            pinned: boolean;
            /** Format: date-time */
            publishedAt: null | string;
            /** Format: kasl-rendered-html */
            renderedHtml: RenderedHtml;
            title: string;
        };
        BoardPostRequest: {
            /** @enum {null|string} */
            aiAssist?: "WRITING" | "NONE" | null;
            attachmentFileIds?: string[] | null;
            /** Format: int64 */
            boardId: number;
            body: components["schemas"]["BodyRequest"];
            /** Format: int64 */
            categoryId?: number | null;
            locale?: null | string;
            pinned?: boolean | null;
            title: string;
            /** Format: int64 */
            version?: number | null;
        };
        BoardPostSummary: {
            boardSlug: string;
            category: components["schemas"]["BoardCategoryView"] | null;
            /** Format: int64 */
            id: number;
            pinned: boolean;
            /** Format: date-time */
            publishedAt: null | string;
            title: string;
        };
        BoardRef: {
            name: string;
            nameLocale: string;
            slug: string;
        };
        BoardRequest: {
            categories?: components["schemas"]["BoardCategoryRequest"][] | null;
            categoryRemovals?: components["schemas"]["BoardCategoryRemovalRequest"][] | null;
            description?: null | string;
            descriptions?: null | {
                [key: string]: string;
            };
            /** Format: int64 */
            version: number;
        };
        BoardView: {
            categories: components["schemas"]["BoardCategoryView"][];
            description: string;
            descriptionLocale: string;
            /** Format: int64 */
            id: number;
            name: string;
            nameLocale: string;
            slug: string;
        };
        BodyRequest: {
            html: string;
            images?: components["schemas"]["ImageDescriptionRequest"][] | null;
        };
        BodyView: {
            html: string;
            images: components["schemas"]["ImageDescriptionView"][];
        };
        FocalPoint: {
            /** Format: double */
            x: number;
            /** Format: double */
            y: number;
        };
        FocalPointRequest: {
            x: number;
            y: number;
        };
        ImageDescriptionRequest: {
            alt?: null | string;
            /** @enum {string} */
            altState: "DESCRIBED" | "DECORATIVE" | "REQUESTED";
            fileId: string;
            focalPoint?: components["schemas"]["FocalPointRequest"] | null;
            longDescription?: null | string;
        };
        ImageDescriptionView: {
            alt: string;
            /** @enum {string} */
            altState: "DESCRIBED" | "DECORATIVE" | "REQUESTED";
            fileId: string;
            focalPoint: components["schemas"]["FocalPoint"] | null;
            longDescription: string;
        };
        PageResponseBoardPostAdminItem: {
            items: components["schemas"]["BoardPostAdminItem"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponseBoardPostSummary: {
            items: components["schemas"]["BoardPostSummary"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PublicDocument: {
            contentType: string;
            name: string;
            /** Format: int64 */
            sizeBytes: number;
            url: string;
        };
        PublishStatusRequest: {
            /** Format: date-time */
            publishAt?: null | string;
            /** @enum {string} */
            status: "DRAFT" | "SCHEDULED" | "PUBLISHED" | "HIDDEN";
            /** Format: int64 */
            version: number;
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
