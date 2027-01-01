// 만든 파일이다. 손으로 고치지 않는다.

import type { RenderedHtml } from '../rendered-html.ts';

export interface paths {
    "/api/admin/access-rules": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_10"];
        put?: never;
        post: operations["add_1"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/access-rules/check": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["check_1"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/access-rules/domestic-only": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["setDomesticOnly"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/access-rules/status": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["status_1"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/access-rules/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete: operations["remove_2"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/accessibility-mark": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["accessibilityMark"];
        put: operations["saveAccessibilityMark"];
        post?: never;
        delete: operations["deleteAccessibilityMark"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/accounts": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_9"];
        put?: never;
        post: operations["create_3"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/accounts/super-admins/active-count": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["activeSuperAdminCount"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/accounts/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get_9"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch: operations["update_10"];
        trace?: never;
    };
    "/api/admin/accounts/{id}/expiry": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["changeExpiry"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/accounts/{id}/invite/resend": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["resendInvite"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/accounts/{id}/links/revoke": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["revokeLinks"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/accounts/{id}/reset-link": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["issueResetLink"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/accounts/{id}/resume": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["resume_2"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/accounts/{id}/role": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["changeRole"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/accounts/{id}/sessions/terminate": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["terminateSessions"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/accounts/{id}/suspend": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["suspend_1"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/admin-theme": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["adminTheme"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/admin-theme/check": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["check"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/admin-theme/color": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["changeColor"];
        post?: never;
        delete: operations["resetColor"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/admin-theme/logo": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["saveLogo"];
        post?: never;
        delete: operations["removeLogo"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/audit-explanations": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["explanations"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/audit-explanations/{requestId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["explain"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/audit-logs": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_16"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/audit-logs/admins": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["admins"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/audit-logs/filter-options": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["filterOptions"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/audit-logs/seals": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["seals"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/audit-logs/seals/verify-all": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["verifyAllStatus"];
        put?: never;
        post: operations["startVerifyAll"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/audit-logs/seals/{seq}/verify": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["verify"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/audit-logs/target-search-types": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["targetSearchTypes"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/audit-logs/targets/{type}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["searchTargets_1"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/audit-logs/targets/{type}/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["target_1"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/audit-logs/{id}/checks": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["history"];
        put?: never;
        post: operations["record_2"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/audit-logs/{id}/explanation-requests": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["requestExplanation"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/auth/email/verify": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["verifyEmail"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/auth/keepalive": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["keepalive"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/auth/login/options": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["loginOptions"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/auth/login/verify": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["loginVerify"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/auth/logout": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["logout"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/auth/me": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["me"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/auth/reauth/options": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["reauthOptions"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/auth/reauth/verify": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["reauthVerify"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/auth/recovery/confirm": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["confirm_1"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/auth/recovery/extend": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["extend_1"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/auth/recovery/options": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["options_2"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/auth/recovery/register": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["register_4"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/auth/recovery/request": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["request"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/business-info": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["businessInfo"];
        put: operations["saveBusinessInfo"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/content-locales": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["view_1"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/dashboard/blocked-schedules": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["blockedSchedules"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/dashboard/image-slot-changes": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["imageSlotChanges"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/dashboard/launch-checklist": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["checklist"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/dashboard/menu-alerts": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["menuAlerts"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/dashboard/operator-tasks": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["operatorTasks"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/dashboard/recent-activity": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["recentActivity"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/dashboard/review-alerts": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["reviewAlerts"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/dashboard/unassigned-menus": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["unassignedMenus"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/dashboard/weekly-counts": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["weeklyCounts"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/data-subjects/describe": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["describe"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/data-subjects/group-preview": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["groupPreview"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/data-subjects/kinds": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["kinds_1"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/data-subjects/search": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["search_1"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/device/options": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["options_1"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/device/register": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["register_3"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/document-rules": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["documentRules"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/editor/video-providers": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["videoProviders"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/exposure": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["exposureOverview"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/exposure/allowed-values": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["exposureAllowedValues"];
        put?: never;
        post: operations["addExposureAllowedValue"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/exposure/allowed-values/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete: operations["removeExposureAllowedValue"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/exposure/findings": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["exposureFindings"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/exposure/findings/{id}/content": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["exposureContent"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/exposure/findings/{id}/delete": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["deleteExposure"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/exposure/findings/{id}/dismiss": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["dismissExposure"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/exposure/findings/{id}/hide": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["hideExposure"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/exposure/findings/{id}/keep-hidden": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["keepHiddenExposure"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/exposure/findings/{id}/unhide": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["unhideExposure"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/files/documents": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["uploadDocument"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/files/images": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["uploadImage"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/files/images/copies": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["copy"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/files/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get_12"];
        put?: never;
        post?: never;
        delete: operations["delete_4"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/files/{id}/preview-url": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["previewUrl"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/forms": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["forms_1"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/forms/{key}/submissions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_15"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/forms/{key}/submissions/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get_11"];
        put?: never;
        post?: never;
        delete: operations["purge"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/forms/{key}/submissions/{id}/list-title-hidden": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["hideListTitle"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/forms/{key}/submissions/{id}/reply": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["reply"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/forms/{key}/submissions/{id}/status": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["changeStatus"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/image-descriptions/requested": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["requested"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/image-slots": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["slots"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/intrusion-incidents": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_8"];
        put?: never;
        post: operations["open_1"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/intrusion-incidents/profile": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["profile_5"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/intrusion-incidents/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get_8"];
        put: operations["update_9"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/intrusion-incidents/{id}/close": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["close_1"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/intrusion-incidents/{id}/privacy-incidents": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["link"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/intrusion-incidents/{id}/reopen": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["reopen_1"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/launch-checklist/steps/{code}/deferral": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["defer_1"];
        delete: operations["resume_1"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/legal-profile": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get_10"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/legal-profile/notices": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["notices_1"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/legal-profile/scale-duties": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["scaleDuties"];
        put?: never;
        post: operations["saveScaleDuty"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/maintenance-schedule": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["maintenanceSchedule"];
        put: operations["saveMaintenanceSchedule"];
        post?: never;
        delete: operations["deleteMaintenanceSchedule"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/me/device-link": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["deviceLink"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/me/email": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["changeEmail"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/me/login-history": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["loginHistory"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/me/passkeys": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_14"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/me/passkeys/options": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["addOptions"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/me/passkeys/register": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["addRegister"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/me/passkeys/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete: operations["delete_3"];
        options?: never;
        head?: never;
        patch: operations["rename"];
        trace?: never;
    };
    "/api/admin/me/passkeys/{id}/resume": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["resume"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/me/passkeys/{id}/suspend": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["suspend"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/me/recovery-codes": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["recoveryCodeStatus"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/me/recovery-codes/regenerate": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["regenerateRecoveryCodes"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/me/sessions/terminate-others": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["terminateOtherSessions"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/policy-contacts": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get_7"];
        put: operations["update_8"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/policy-documents": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_7"];
        put?: never;
        post: operations["create_2"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/policy-documents/child-privacy/check": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["confirmChildPrivacyChecked"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/policy-documents/internal-plan/current": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["currentInternalPlan"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/policy-documents/internal-plan/omission": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["current"];
        put: operations["record"];
        post?: never;
        delete: operations["cancel"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/policy-documents/internal-plan/{version}/read": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["markInternalPlanRead"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/policy-documents/kinds": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["kinds"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/policy-documents/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get_6"];
        put: operations["update_7"];
        post?: never;
        delete: operations["delete_2"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/policy-documents/{id}/cancel-schedule": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["cancelSchedule"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/policy-documents/{id}/comparison": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["compare"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/policy-documents/{id}/compose": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["compose"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/policy-documents/{id}/enforce": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["enforce"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/policy-documents/{id}/enforcement": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["enforcement"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/policy-documents/{id}/processor-rename": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["processorRename"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/policy-documents/{id}/sections": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["sections"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/policy-documents/{id}/sections/regenerate": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["regenerateSection"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/policy-documents/{id}/sections/remove": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["removeSection"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/policy-questions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get_5"];
        put: operations["update_6"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/policy-questions/missing": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["missing"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/policy-questions/preview": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["preview_3"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/popup-zone-items": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_6"];
        put?: never;
        post: operations["create_1"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/popup-zone-items/order": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["reorder"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/popup-zone-items/placements": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["placements"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/popup-zone-items/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get_4"];
        put: operations["update_5"];
        post?: never;
        delete: operations["delete_1"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-incidents": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_5"];
        put?: never;
        post: operations["open"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-incidents/channels": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["channels"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-incidents/channels/form-mail/forms": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["forms"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-incidents/profile": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["profile_4"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-incidents/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get_3"];
        put: operations["update_4"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-incidents/{id}/close": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["close"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-incidents/{id}/form-notices": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["send"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-incidents/{id}/form-notices/preview": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["preview_2"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-incidents/{id}/notice-draft": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["view"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-incidents/{id}/notice-draft/answers": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["saveAnswers"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-incidents/{id}/notice-draft/posting": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["buildPosting"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-incidents/{id}/notice-draft/preview": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["preview_1"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-incidents/{id}/notice-draft/regenerate": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["regenerate"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-incidents/{id}/notice-draft/start": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["start"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-incidents/{id}/notice-draft/test-send": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["testSend"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-incidents/{id}/notice-draft/texts": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["saveTexts"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-incidents/{id}/notices": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["recordNotice"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-incidents/{id}/notices/{noticeId}/failed-recipients": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["failedRecipients"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-incidents/{id}/reopen": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["reopen"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-provisions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_4"];
        put?: never;
        post: operations["record_1"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-provisions/export": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["export_1"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-provisions/notice-review": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["noticeReview"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-provisions/profile": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["profile_3"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-provisions/recipients": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["recipients"];
        put?: never;
        post: operations["registerRecipient"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-provisions/recipients/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["recipient"];
        put: operations["updateRecipient"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-provisions/recipients/{id}/end": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["endRecipient"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-provisions/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get_2"];
        put: operations["update_3"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-provisions/{id}/next": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["next"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-provisions/{id}/scopes/{scopeId}/rebuild": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["rebuild"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-provisions/{id}/series": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["series"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-requests": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_3"];
        put?: never;
        post: operations["register_2"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-requests/profile": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["profile_2"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-requests/withdrawn-content": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["withdrawnContent"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-requests/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get_1"];
        put: operations["update_2"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-requests/{id}/close-unverified": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["closeUnverified"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-requests/{id}/decision": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["decide"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-requests/{id}/defer": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["defer"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-requests/{id}/dismiss": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["dismiss"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-requests/{id}/notice": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["notice_1"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/privacy-requests/{id}/provisions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["provisions"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/redirects": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_2"];
        put?: never;
        post: operations["add"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/redirects/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete: operations["remove_1"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/retention-holds": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_1"];
        put?: never;
        post: operations["register_1"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/retention-holds/access-response-notice": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["accessResponseNotice"];
        put: operations["updateAccessResponseNotice"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/retention-holds/preview": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["preview"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/retention-holds/profile": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["profile_1"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/retention-holds/targets/{type}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["searchTargets"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/retention-holds/targets/{type}/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["target"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/retention-holds/types": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["types_2"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/retention-holds/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["retentionHold"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/retention-holds/{id}/access-request": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["accessRequest"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/retention-holds/{id}/agency-notice": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["agencyNotice"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/retention-holds/{id}/extend": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["extend"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/retention-holds/{id}/notice": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["notice"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/retention-holds/{id}/notice/preview": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["noticePreview"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/retention-holds/{id}/notice/send": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["noticeSend"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/retention-holds/{id}/provisions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["provision"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/retention-holds/{id}/release": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["release"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/retention-holds/{id}/snapshots": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["snapshots"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/retention-holds/{id}/snapshots/export": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["exportSnapshots"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/retention-holds/{id}/snapshots/{snapshotId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["snapshot"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/retention-holds/{id}/snapshots/{snapshotId}/files/{fileId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["snapshotFile"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/reviews/access": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["accessReviews"];
        put?: never;
        post: operations["saveAccessReview"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/reviews/access/summary": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["accessSummary"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/reviews/accounts": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["accountReviews"];
        put?: never;
        post: operations["saveAccountReview"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/reviews/accounts/current": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["accountReviewCurrent"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/reviews/accounts/schedule": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["accountReviewSchedule"];
        put: operations["changeAccountReviewSchedule"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/reviews/dormant-accounts": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["dormantAccounts"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/reviews/dormant-accounts/{id}/keep": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["keepDormantAccount"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/reviews/export": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["export"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/reviews/holidays": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["holidays"];
        put?: never;
        post: operations["addHoliday"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/reviews/holidays/checks": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["confirmHolidayYear"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/reviews/holidays/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete: operations["removeHoliday"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/reviews/plan": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["planReviews"];
        put?: never;
        post: operations["savePlanReview"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/reviews/plan/form": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["planReviewForm"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/reviews/plan/items/{itemId}/actions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["recordPlanAction"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/reviews/plan/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["planReview"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/reviews/retention": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["retention"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/reviews/training": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["privacyTrainingOverview"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/reviews/training/records": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["privacyTrainings"];
        put?: never;
        post: operations["savePrivacyTraining"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/reviews/training/schedule": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["changePrivacyTrainingSchedule"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/reviews/work-hours": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["page"];
        put?: never;
        post: operations["change"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/reviews/work-hours/exemptions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["exempt"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/reviews/work-hours/exemptions/{id}/end": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["endExemption"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/reviews/work-hours/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete: operations["remove"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/roles": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list"];
        put?: never;
        post: operations["create"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/roles/menus": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["menus"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/roles/menus/{key}/super-admin-only": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["markSuperAdminOnly"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/roles/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["get"];
        put: operations["update_1"];
        post?: never;
        delete: operations["delete"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/settings": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_13"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/settings/ai-crawlers/confirm": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["confirm"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/settings/ai-crawlers/status": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["status"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/settings/forms/{form}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["updateForm"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/settings/{key}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["update"];
        post?: never;
        delete: operations["reset"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/setup/options": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["options"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/setup/register": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["register"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/system/info": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["info"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/system/notices": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["notices"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/system/notices/data": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["noticeData"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/tags/{type}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["tagSuggestions"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/trade-records": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["search"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/trade-records/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["open_2"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/translations/types": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["types_1"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/translations/{type}/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["overview"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/translations/{type}/{id}/drafts": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["createDraft"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/translations/{type}/{id}/original": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["original"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/trash": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_12"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/trash/types": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["types"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/trash/{type}/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete: operations["purge_1"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/trash/{type}/{id}/restore": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["restore"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/type-names": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["names"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/usage-notices": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["usageNotices"];
        put?: never;
        post: operations["saveUsageNotice"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/usage-notices/form": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["usageNoticeForm"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/usage-notices/target": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["saveUsageNoticeTarget"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/public/accessibility-mark": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["accessibilityMark_1"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/public/business-info": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["publicBusinessInfo"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/public/child-privacy": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["child"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/public/csrf-token": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["issue"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/public/form-replies/links": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["resendLinks"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/public/form-replies/view": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["viewReply"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/public/forms/{key}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["describe_1"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/public/forms/{key}/submissions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["submit_1"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/public/maintenance-notice": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["maintenanceNotice"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/public/maintenance-preview": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["exchange"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/public/popup-zone": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["list_11"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/public/privacy-policy": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["current_1"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/public/privacy-policy/versions/{version}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["version"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/public/privacy-policy/versions/{version}/comparison": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["comparison"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/public/privacy-requests": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["submit"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/public/privacy-requests/profile": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["profile"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/public/terms": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["terms"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/public/terms/versions/{version}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["termsVersion"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/public/terms/versions/{version}/comparison": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["termsComparison"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/health": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["health"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/maintenance-preview": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["page_1"];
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
        AccessProvisionsView: {
            additionalUses: components["schemas"]["ProvisionItem"][];
            continuous: components["schemas"]["ContinuousProvision"][];
            outsideContinuous: components["schemas"]["OutsideContinuousItem"][];
            /** Format: int64 */
            requestId: number;
            thirdParty: components["schemas"]["ProvisionItem"][];
            unlisted: components["schemas"]["UnlistedItem"][];
        };
        AccessResponseNoticeRequest: {
            /** @enum {null|string} */
            choice?: "UNDECIDED" | "INCLUDE" | "OMIT" | null;
            text?: null | string;
        };
        AccessResponseNoticeView: {
            /** @enum {string} */
            choice: "UNDECIDED" | "INCLUDE" | "OMIT";
            customized: boolean;
            defaultText: string;
            text: string;
        };
        AccessReviewRecord: {
            actions: components["schemas"]["ReviewActionCounts"];
            anomalies: components["schemas"]["AnomalyCount"][];
            /** Format: int64 */
            id: number;
            opinion: string;
            /** Format: date-time */
            periodFrom: string;
            /** Format: date-time */
            periodTo: string;
            /** Format: date-time */
            reviewedAt: string;
            /** Format: int64 */
            reviewerId: number;
            reviewerName: string;
            reviewerRole: string;
            serverAccessChecked: boolean;
        };
        AccessReviewRequest: {
            /** Format: date-time */
            from?: null | string;
            opinion: string;
            serverAccessChecked: boolean;
            /** Format: date-time */
            to?: null | string;
        };
        AccessReviewSummary: {
            actions: components["schemas"]["ReviewActionCounts"];
            anomalies: components["schemas"]["AnomalyCount"][];
            /** Format: int64 */
            blockedAccessCount: number;
            blockedAccesses: components["schemas"]["BlockedAccess"][];
            bulkViews: components["schemas"]["BulkView"][];
            exports: components["schemas"]["PersonalDataExportRecord"][];
            foreignIpChecked: boolean;
            foreignIps: components["schemas"]["IpLoginStat"][];
            /** Format: date-time */
            from: string;
            /** Format: int32 */
            listLimit: number;
            loginsByIp: components["schemas"]["IpLoginStat"][];
            newIps: components["schemas"]["NewIpLogin"][];
            offHoursLogins: components["schemas"]["OffHoursLogin"][];
            offHoursPersonalData: components["schemas"]["OffHoursPersonalData"][];
            passkeyAnomalies: components["schemas"]["PasskeyAnomaly"][];
            /** Format: date-time */
            previousReviewedAt: null | string;
            repeatedFailures: components["schemas"]["RepeatedFailure"][];
            thresholds: components["schemas"]["AnomalyThresholds"];
            /** Format: date-time */
            to: string;
            unreviewedMonths: string[];
        };
        AccessibilityMark: {
            altText: string;
            /** Format: date */
            certifiedOn: string;
            certifier: string;
            /** Format: int64 */
            daysLeft: number;
            /** Format: date */
            expiresOn: string;
            image: components["schemas"]["ImageDescriptionView"] | null;
            scope: string;
            /** @enum {string} */
            status: "NOT_STARTED" | "SHOWN" | "EXPIRING" | "EXPIRED";
            /** Format: date-time */
            updatedAt: string;
            updatedByName: string;
            /** Format: int64 */
            version: number;
        };
        AccessibilityMarkNotice: {
            /** Format: date */
            certifiedOn: string;
            certifier: string;
            /** Format: date */
            expiresOn: string;
            image: components["schemas"]["PublicImage"];
            scope: string;
        };
        AccessibilityMarkRequest: {
            /** Format: date */
            certifiedOn: string;
            certifier: string;
            /** Format: date */
            expiresOn: string;
            imageFileId: string;
            scope: string;
            /** Format: int64 */
            version?: number | null;
        };
        AccessibilityMarkState: {
            /** Format: int32 */
            alertDaysBefore: number;
            mark: components["schemas"]["AccessibilityMark"] | null;
            /** Format: int32 */
            maxCertifierLength: number;
            /** Format: int32 */
            maxScopeLength: number;
        };
        AccessibilityMarkView: {
            mark: components["schemas"]["AccessibilityMarkNotice"] | null;
        };
        AccountDecisionRequest: {
            /** Format: int64 */
            accountId: number;
            /** @enum {string} */
            decision: "KEEP" | "CHANGE_ROLE" | "SUSPEND";
            reason: string;
            /** Format: int64 */
            roleId?: number | null;
        };
        AccountReviewCurrent: {
            accounts: components["schemas"]["ReviewAccount"][];
            due: boolean;
            /** Format: date */
            dueOn: null | string;
            /** @enum {null|string} */
            dueReason: "DATE_PASSED" | "MAX_INTERVAL" | null;
            /** Format: date-time */
            lastReviewedAt: null | string;
        };
        AccountReviewItem: {
            /** Format: int64 */
            accountId: number;
            /** @enum {string} */
            decision: "KEEP" | "CHANGE_ROLE" | "SUSPEND";
            displayName: string;
            newRoleName: null | string;
            reason: string;
            roleName: string;
            username: string;
        };
        AccountReviewRecord: {
            /** Format: int32 */
            changedCount: number;
            /** Format: int64 */
            id: number;
            items: components["schemas"]["AccountReviewItem"][];
            /** Format: int32 */
            keptCount: number;
            opinion: null | string;
            /** Format: date-time */
            reviewedAt: string;
            /** Format: int64 */
            reviewerId: number;
            reviewerName: string;
            reviewerRole: string;
            /** Format: int32 */
            suspendedCount: number;
        };
        AccountReviewRequest: {
            decisions: components["schemas"]["AccountDecisionRequest"][];
            opinion?: null | string;
        };
        AccountReviewSchedule: {
            customized: boolean;
            dates: string[];
            defaultDates: string[];
            maxInterval: string;
            /** Format: int64 */
            version: number;
        };
        AccountReviewScheduleRequest: {
            dates: string[];
            reason?: null | string;
            /** Format: int64 */
            version?: number | null;
        };
        AccountRoleRequest: {
            reason: string;
            /** Format: int64 */
            roleId: number;
            /** Format: int64 */
            version: number;
        };
        AccountView: {
            displayName: string;
            username: string;
        };
        AddRequest: {
            credential: components["schemas"]["JsonNode"];
            name: string;
        };
        AdminAccount: {
            displayName: string;
            email: null | string;
            emailVerified: boolean;
            /** Format: date */
            expiresOn: null | string;
            /** Format: int64 */
            id: number;
            /** Format: date-time */
            lastLoginAt: null | string;
            /** @enum {null|string} */
            linkMailStatus: "SENDING" | "SENT" | "FAILED" | null;
            /** Format: date-time */
            lockedUntil: null | string;
            /** Format: int32 */
            passkeyCount: number;
            pendingEmail: null | string;
            /** Format: int64 */
            roleId: number;
            roleName: string;
            /** @enum {string} */
            status: "PENDING" | "ACTIVE" | "DISABLED";
            superAdmin: boolean;
            username: string;
            /** Format: int64 */
            version: number;
        };
        AdminPasskey: {
            /** Format: date-time */
            createdAt: null | string;
            current: boolean;
            /** Format: int64 */
            id: number;
            /** Format: date-time */
            lastUsedAt: null | string;
            name: string;
            suspended: boolean;
            synced: boolean;
        };
        AdminThemeState: {
            darkPrimaryColor: null | string;
            /** Format: int64 */
            darkVersion: number | null;
            defaultPrimaryColor: string;
            editable: boolean;
            focusColor: null | string;
            /** Format: int64 */
            focusVersion: number | null;
            logo: components["schemas"]["ImageDescriptionView"] | null;
            logoImage: components["schemas"]["PublicImage"] | null;
            logoVersion: null | string;
            palette: components["schemas"]["Palette"];
            primaryColor: string;
            stylesheetVersion: string;
            /** Format: int64 */
            version: number | null;
        };
        AiCrawlerStatus: {
            /** Format: int32 */
            alertRecipients: number;
            /** Format: date-time */
            changedAt: null | string;
            customized: boolean;
            edgePending: boolean;
            edgeSync: boolean;
            /** @enum {null|string} */
            pendingPolicy: "BLOCK" | "ALLOW" | null;
            /** @enum {string} */
            policy: "BLOCK" | "ALLOW";
        };
        AnomalyCount: {
            /** Format: int64 */
            count: number;
            /** @enum {string} */
            kind: "OFF_HOURS_LOGIN" | "OFF_HOURS_PERSONAL_DATA" | "REPEATED_FAILURE" | "BULK_VIEW" | "NEW_IP" | "FOREIGN_IP" | "PERSONAL_DATA_EXPORT" | "PASSKEY_ANOMALY";
        };
        AnomalyThresholds: {
            /** Format: int32 */
            bulkViewSubjects: number;
            /** Format: int32 */
            repeatedFailureCount: number;
            workHours: components["schemas"]["WorkHoursStatus"];
        };
        AnswersRequest: {
            answers: components["schemas"]["IncidentNoticeAnswers"];
            languages?: null | {
                [key: string]: "WRITE" | "DEFAULT";
            };
            /** Format: int64 */
            version: number;
        };
        AuditActionOption: {
            code: string;
            label: string;
        };
        AuditAdminOption: {
            displayName: string;
            /** Format: int64 */
            id: number;
            username: string;
        };
        AuditCheckEntry: {
            /** Format: date-time */
            answeredAt: null | string;
            /** Format: int64 */
            auditLogId: number;
            followUpOther: null | string;
            followUps: ("NONE" | "TRAINING" | "REVOKE_PERMISSION" | "SUSPEND_ACCOUNT" | "REPORT" | "OTHER")[];
            /** Format: int64 */
            id: number;
            /** @enum {string} */
            kind: "RESULT" | "REQUEST" | "EXPLANATION";
            note: string;
            /** Format: date-time */
            recordedAt: string;
            /** Format: int64 */
            recordedById: number;
            recordedByName: string;
            recordedByRole: string;
            /** Format: int64 */
            requestId: number | null;
            /** Format: int64 */
            subjectAdminId: number | null;
            subjectAdminName: null | string;
            /** @enum {null|string} */
            verdict: "LEGITIMATE" | "MISTAKE" | "IMPROPER" | "INVESTIGATING" | null;
        };
        AuditCheckHistory: {
            /** Format: int64 */
            auditLogId: number;
            entries: components["schemas"]["AuditCheckEntry"][];
            explanationTarget: components["schemas"]["ExplanationTarget"] | null;
            explanationUnavailable: null | string;
        };
        AuditCheckRequest: {
            followUpOther?: null | string;
            followUps?: ("NONE" | "TRAINING" | "REVOKE_PERMISSION" | "SUSPEND_ACCOUNT" | "REPORT" | "OTHER")[] | null;
            note: string;
            /** @enum {string} */
            verdict: "LEGITIMATE" | "MISTAKE" | "IMPROPER" | "INVESTIGATING";
        };
        AuditCheckSummary: {
            /** Format: int32 */
            openRequests: number;
            /** Format: int32 */
            results: number;
            /** @enum {null|string} */
            verdict: "LEGITIMATE" | "MISTAKE" | "IMPROPER" | "INVESTIGATING" | null;
        };
        AuditDetail: {
            children: components["schemas"]["AuditDetail"][];
            coded: boolean;
            key: string;
            label: null | string;
            text: null | string;
            value: unknown | null;
        };
        AuditFilterOptions: {
            actions: components["schemas"]["AuditActionOption"][];
            targetTypes: components["schemas"]["AuditOption"][];
        };
        AuditLogItem: {
            action: string;
            actionLabel: string;
            /** Format: int64 */
            actorId: number | null;
            actorLabel: null | string;
            actorName: null | string;
            /** @enum {string} */
            actorType: "ADMIN" | "MEMBER" | "SYSTEM";
            /** @enum {string} */
            channel: "UI" | "AI_ASSISTANT" | "SYSTEM";
            channelLabel: string;
            check: components["schemas"]["AuditCheckSummary"];
            detail: {
                [key: string]: unknown;
            };
            details: components["schemas"]["AuditDetail"][];
            /** Format: int64 */
            id: number;
            ip: null | string;
            /** Format: date-time */
            occurredAt: string;
            reasonText: null | string;
            subjectRefs: string[];
            subjects: components["schemas"]["AuditSubject"][];
            targetId: null | string;
            targetLabel: null | string;
            targetName: null | string;
            targetSelf: boolean;
            targetType: null | string;
            targetTypeName: null | string;
            userAgent: null | string;
        };
        AuditNoteRequest: {
            note: string;
        };
        AuditOption: {
            code: string;
            label: string;
        };
        AuditSealCheckStatus: {
            /** Format: int32 */
            done: number | null;
            running: boolean;
            /** Format: int32 */
            total: number | null;
        };
        AuditSealItem: {
            /** Format: int64 */
            fromId: number;
            /** Format: date-time */
            lastCheckedAt: null | string;
            /** @enum {null|string} */
            lastResult: "OK" | "MISMATCH" | "PURGED" | "NOT_FOUND" | null;
            /** Format: date-time */
            purgedAt: null | string;
            /** Format: int64 */
            rowCount: number;
            /** Format: date-time */
            sealedAt: string;
            /** Format: int64 */
            seq: number;
            /** Format: int64 */
            toId: number;
        };
        AuditSealList: {
            items: components["schemas"]["AuditSealItem"][];
            retention: string;
        };
        AuditSealVerification: {
            /** @enum {string} */
            result: "OK" | "MISMATCH" | "PURGED" | "NOT_FOUND";
            /** Format: int64 */
            seq: number;
        };
        AuditSubject: {
            id: null | string;
            name: null | string;
            ref: string;
            type: null | string;
            typeName: null | string;
        };
        AuditTargetOption: {
            author: null | string;
            /** Format: date */
            date: null | string;
            detail: null | string;
            /** Format: int64 */
            id: number;
            label: string;
            status: null | string;
            type: string;
        };
        BlockedAccess: {
            adminArea: boolean;
            ip: null | string;
            /** Format: date-time */
            occurredAt: string;
            /** Format: int64 */
            ruleId: number | null;
            /** @enum {string} */
            verdict: "ALLOWED" | "BLOCKED" | "NOT_ALLOW_LISTED" | "NOT_DOMESTIC";
        };
        BlockedScheduleView: {
            /** Format: date-time */
            failedAt: string;
            /** Format: int64 */
            id: number;
            /** Format: int32 */
            imageCount: number;
            menu: string;
            title: null | string;
            type: string;
            typeLabel: string;
        };
        BodyRequest: {
            html: string;
            images?: components["schemas"]["ImageDescriptionRequest"][] | null;
        };
        BulkView: {
            /** Format: int64 */
            adminId: number;
            adminName: null | string;
            /** Format: date */
            date: string;
            /** Format: int64 */
            requests: number;
            /** Format: int64 */
            subjects: number;
        };
        BusinessInfoUpdateRequest: {
            address?: null | string;
            complaintAddress?: null | string;
            email?: null | string;
            hostingProvider?: null | string;
            mailOrderAgency?: null | string;
            mailOrderNumber?: null | string;
            /** @enum {null|string} */
            mailOrderReport?: "REPORTED" | "EXEMPT" | "NOT_YET" | null;
            phone?: null | string;
            /** @enum {null|string} */
            purchaseSafety?: "DEPOSIT" | "INSURANCE" | "NOT_APPLICABLE" | null;
            purchaseSafetyProvider?: null | string;
            purchaseSafetyRegistration?: null | string;
            purchaseSafetyUrl?: null | string;
            registrationNumber?: null | string;
            representative?: null | string;
            version: string;
        };
        BusinessInfoView: {
            address: string;
            /** Format: int32 */
            changeReportDays: number;
            complaintAddress: string;
            email: string;
            hostingProvider: string;
            mailOrderAgency: string;
            mailOrderNumber: string;
            /** @enum {null|string} */
            mailOrderReport: "REPORTED" | "EXEMPT" | "NOT_YET" | null;
            phone: string;
            /** @enum {null|string} */
            purchaseSafety: "DEPOSIT" | "INSURANCE" | "NOT_APPLICABLE" | null;
            purchaseSafetyProvider: string;
            purchaseSafetyRegistration: string;
            purchaseSafetyUrl: string;
            registrationNumber: string;
            representative: string;
            sellsGoods: boolean;
            /** @enum {string} */
            state: "MISSING" | "NOT_REPORTED" | "COMPLETE";
            tradeName: null | string;
            version: string;
        };
        ChangedSlot: {
            /** Format: date-time */
            changedAt: string;
            slot: string;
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
        ChannelView: {
            /** @enum {string} */
            group: "MEMBERS" | "FORM_SUBMITTERS" | "GUEST_COMMENTERS" | "REPORTERS" | "ADMINS" | "OTHER";
            key: string;
            label: string;
            path: string;
        };
        ChildPrivacyCheck: {
            /** Format: int32 */
            checkedPrivacyVersion: number | null;
            /** Format: int32 */
            childVersion: number;
            /** Format: date-time */
            privacyEffectiveFrom: string;
            /** @enum {string} */
            privacyStatus: "DRAFT" | "SCHEDULED" | "CURRENT" | "ARCHIVED";
            /** Format: int32 */
            privacyVersion: number;
        };
        CloseRequest: {
            /** Format: int32 */
            failedMailCount?: number | null;
            lateReason?: null | string;
            mitigation?: null | string;
            noticeCoverageConfirmed?: boolean | null;
            possibilityResultConfirmed?: boolean | null;
            /** Format: int64 */
            version: number;
        };
        ColorRequest: {
            darkPrimaryColor?: null | string;
            /** Format: int64 */
            darkVersion?: number | null;
            focusColor?: null | string;
            /** Format: int64 */
            focusVersion?: number | null;
            primaryColor: string;
            /** Format: int64 */
            version?: number | null;
        };
        Colors: {
            fill: string;
            focus: string;
            link: string;
            onFill: string;
            onPrimary: string;
            primary: string;
            selected: string;
        };
        ConsentPeriod: {
            /** Format: date-time */
            agreedAt: string;
            version: string;
            /** Format: date-time */
            withdrawnAt: null | string;
        };
        Contact: {
            department: null | string;
            email: null | string;
            phone: null | string;
        };
        ContentEntryView: {
            /** Format: int64 */
            contentId: number;
            label: string;
            /** @enum {string} */
            result: "ERASED" | "HELD" | "KEPT";
            type: string;
        };
        ContentLocalesView: {
            disabled: string[];
            locales: string[];
        };
        ContentRefRequest: {
            /** Format: int64 */
            id: number;
            type: string;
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
        CopiedImageView: {
            alt: string;
            /** @enum {null|string} */
            altState: "DESCRIBED" | "DECORATIVE" | "REQUESTED" | null;
            fileId: string;
            /** Format: int32 */
            height: number;
            longDescription: string;
            name: string;
            /** Format: date-time */
            previewExpiresAt: string;
            previewUrl: string;
            /** Format: int64 */
            sizeBytes: number;
            /** Format: int32 */
            width: number;
        };
        CopyResultView: {
            copy: components["schemas"]["CopiedImageView"] | null;
            sourceFileId: string;
        };
        CountResponse: {
            /** Format: int32 */
            count: number;
        };
        CreateRequest: {
            displayName: string;
            email: string;
            /** Format: date */
            expiresOn?: null | string;
            reason: string;
            /** Format: int64 */
            roleId: number;
            username: string;
        };
        CredentialRequest: {
            credential: components["schemas"]["JsonNode"];
        };
        DeleteRequest: {
            reason: string;
        };
        DescribeRequest: {
            context?: null | string;
            refs?: string[] | null;
            /** Format: int64 */
            requestId?: number | null;
        };
        DescribeView: {
            items: components["schemas"]["SubjectView"][];
            missing: string[];
        };
        DeviceLink: {
            /** Format: date-time */
            expiresAt: string;
            url: string;
        };
        DeviceRegisterRequest: {
            credential: components["schemas"]["JsonNode"];
            name: string;
            token: string;
        };
        DocumentRuleView: {
            extensions: string[];
            /** Format: int64 */
            maxBytes: number;
            ownerType: string;
            role: string;
        };
        DocumentRulesView: {
            rules: components["schemas"]["DocumentRuleView"][];
        };
        DomesticOnlyRequest: {
            enabled: boolean;
            reason: string;
        };
        DormantAccount: {
            displayName: string;
            /** Format: int64 */
            id: number;
            /** @enum {string} */
            kind: "DORMANT" | "SETUP_EXPIRED";
            /** Format: date-time */
            lastLoginAt: null | string;
            roleName: string;
            /** Format: date-time */
            since: string;
            /** @enum {string} */
            status: "PENDING" | "ACTIVE" | "DISABLED";
            superAdmin: boolean;
            username: string;
            /** Format: int64 */
            version: number;
        };
        DormantAccountList: {
            autoSuspend: boolean;
            /** Format: int32 */
            dormantDays: number;
            items: components["schemas"]["DormantAccount"][];
        };
        DormantKeepRecord: {
            /** Format: int64 */
            accountId: number;
            /** Format: date-time */
            decidedAt: string;
            decidedByName: string;
            decidedByRole: string;
            displayName: string;
            /** Format: int64 */
            id: number;
            /** Format: date-time */
            nextNoticeAt: string;
            reason: string;
            roleName: string;
        };
        DormantKeepRequest: {
            reason: string;
        };
        DraftText: {
            blocks: {
                [key: string]: string;
            };
            edited: string[];
            subject: string;
            untranslated: string[];
        };
        EmailField: {
            label: string;
            name: string;
        };
        EmailRequest: {
            email: string;
        };
        Entry: {
            /** @enum {null|string} */
            aiAssist: "WRITING" | "TRANSLATION" | null;
            /** Format: int64 */
            id: number;
            locale: string;
            /** @enum {string} */
            status: "DRAFT" | "SCHEDULED" | "PUBLISHED" | "HIDDEN";
            title: string;
        };
        ExemptionCandidate: {
            displayName: string;
            /** Format: int64 */
            id: number;
            roleName: string;
        };
        ExemptionView: {
            /** Format: int64 */
            adminId: number;
            adminName: string;
            /** Format: date-time */
            endedAt: null | string;
            endedByName: null | string;
            /** Format: int64 */
            id: number;
            reason: string;
            /** Format: date-time */
            startedAt: string;
            startedByName: string;
        };
        ExpiryRequest: {
            /** Format: date */
            expiresOn?: null | string;
            reason: string;
            /** Format: int64 */
            version: number;
        };
        ExplanationRequestView: {
            actionLabel: null | string;
            /** Format: date-time */
            answeredAt: null | string;
            /** Format: int64 */
            auditLogId: number;
            explanation: null | string;
            /** Format: date-time */
            occurredAt: null | string;
            request: string;
            /** Format: int64 */
            requestId: number;
            /** Format: date-time */
            requestedAt: string;
            requestedByName: string;
            targetName: null | string;
        };
        ExplanationTarget: {
            /** Format: int64 */
            adminId: number;
            displayName: string;
        };
        ExposureAllowedValue: {
            /** Format: date-time */
            createdAt: string;
            description: string;
            /** Format: int64 */
            id: number;
            value: string;
        };
        ExposureAllowedValueRequest: {
            description: string;
            value: string;
        };
        ExposureContentView: {
            body: string;
            subjectRef: string;
            title: null | string;
        };
        ExposureDeleteRequest: {
            reason: string;
            /** Format: int64 */
            version: number;
        };
        ExposureDeletionView: {
            locked: null | string;
            menu: null | string;
            notice: string;
            notifiesAuthor: boolean;
            /** @enum {string} */
            purgeCheck: "FREE" | "REASON_REQUIRED";
            restorable: boolean;
        };
        ExposureDismissRequest: {
            note: string;
            /** Format: int64 */
            version: number;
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
        ExposureFindingView: {
            adminEditable: boolean;
            adminPath: null | string;
            /** Format: date-time */
            authorEditedAt: null | string;
            /** Format: date-time */
            checkedAt: string;
            contentClosed: boolean;
            contentViewable: boolean;
            deletion: components["schemas"]["ExposureDeletionView"] | null;
            findings: components["schemas"]["ExposureFinding"][];
            /** Format: date-time */
            firstFoundAt: string;
            /** Format: date-time */
            handledAt: null | string;
            handledByName: null | string;
            /** Format: date-time */
            hideDeadline: null | string;
            hideable: boolean;
            /** Format: int64 */
            id: number;
            label: null | string;
            listed: boolean;
            note: null | string;
            origin: string;
            /** Format: int32 */
            overdueDays: number | null;
            recheck: components["schemas"]["ExposureFinding"][] | null;
            /** Format: int32 */
            remainingDays: number | null;
            status: string;
            /** Format: int64 */
            targetId: number;
            targetType: string;
            /** @enum {string} */
            topGrade: "CERTAIN" | "SUSPECT";
            trashed: boolean;
            /** Format: int64 */
            version: number;
        };
        ExposureOverview: {
            /** Format: int32 */
            authorEditedCount: number;
            /** Format: int32 */
            hiddenCount: number;
            /** Format: int32 */
            hideDeadlineAlertDays: number;
            /** Format: int32 */
            hideDeadlineSoonCount: number;
            /** Format: int32 */
            hideMaxDays: number;
            /** Format: int32 */
            hideOverdueCount: number;
            /** Format: date-time */
            lastFullScanAt: null | string;
            /** Format: int32 */
            listMinRows: number;
            types: string[];
        };
        ExposureUnhideView: {
            finding: components["schemas"]["ExposureFindingView"] | null;
            /** @enum {string} */
            outcome: "FINISHED" | "FOUND" | "NOT_CHECKED";
        };
        ExposureVersionRequest: {
            /** Format: int64 */
            version: number;
        };
        FailedRecipient: {
            addressChanged: boolean;
            email: string;
            /** Format: int32 */
            recordCount: number;
            records: components["schemas"]["FailedRecord"][];
        };
        FailedRecipients: {
            forgotten: boolean;
            people: components["schemas"]["PageResponseFailedRecipient"];
            /** Format: int32 */
            unmatched: number;
        };
        FailedRecord: {
            /** Format: date */
            date: null | string;
            /** Format: int64 */
            id: number;
            label: null | string;
            parent: null | string;
            ref: string;
            type: string;
        };
        FeatureView: {
            key: string;
            label: string;
        };
        FileView: {
            contentType: string;
            /** Format: date-time */
            createdAt: string;
            fileId: string;
            /** Format: int32 */
            height: number | null;
            /** @enum {string} */
            kind: "IMAGE" | "DOCUMENT";
            name: string;
            /** Format: int32 */
            ownerCount: number;
            /** Format: int64 */
            sizeBytes: number;
            statuses: string[];
            temporary: boolean;
            /** Format: int32 */
            width: number | null;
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
        FormChoice: {
            emailFields: components["schemas"]["EmailField"][];
            fixedField: null | string;
            key: string;
            label: string;
        };
        FormConsentRequest: {
            collection: boolean;
            fourteenOrOlder: boolean;
            policyVersion?: null | string;
            transfer: boolean;
        };
        FormListColumn: {
            label: string;
            name: string;
            /** @enum {string} */
            type: "TEXT" | "MULTILINE" | "EMAIL" | "PHONE" | "SELECT" | "CHECKBOX" | "DATE" | "NUMBER";
        };
        FormListTitleHiddenRequest: {
            hidden: boolean;
        };
        FormListValue: {
            /** @enum {null|string} */
            hidden: "PERSONAL_DATA" | "ADMIN" | null;
            name: string;
            value: null | string;
        };
        FormNoticePreview: {
            /** Format: int32 */
            mailCount: number;
            notice: components["schemas"]["ChannelPreview"] | null;
            /** Format: int32 */
            postingMinimumDays: number;
            /** Format: int32 */
            submissionCount: number;
            /** Format: int32 */
            unknownContactCount: number;
        };
        FormNoticeRequest: {
            /** Format: int64 */
            draftVersion?: number | null;
            expectedCounts?: components["schemas"]["LocaleCount"][] | null;
            previewHash?: null | string;
            target?: components["schemas"]["FormNoticeTargetRequest"] | null;
            /** Format: int64 */
            version: number;
        };
        FormNoticeTargetRequest: {
            forms?: components["schemas"]["FormSelection"][] | null;
            /** Format: date-time */
            from?: null | string;
            previousNoticeOnly?: boolean | null;
            statuses?: ("RECEIVED" | "IN_PROGRESS" | "ANSWERED" | "CLOSED")[] | null;
            /** Format: date-time */
            until?: null | string;
        };
        FormPurgeRequest: {
            /** @enum {null|string} */
            cause?: "DATA_SUBJECT_REQUEST" | "PURPOSE_ACHIEVED" | "OTHER" | null;
            reason?: null | string;
        };
        FormReceipt: {
            /** Format: date-time */
            receivedAt: string;
        };
        FormReply: {
            body: string;
            /** Format: date-time */
            repliedAt: string;
            /** Format: int64 */
            repliedBy: number;
            repliedByName: null | string;
            /** Format: date-time */
            updatedAt: null | string;
            /** Format: int64 */
            updatedBy: number | null;
            updatedByName: null | string;
        };
        FormReplyLinkRequest: {
            token: string;
        };
        FormReplyRequest: {
            body: string;
            notifyAgain: boolean;
            /** Format: int64 */
            version: number;
        };
        FormReplyResendRequest: {
            email: string;
        };
        FormSelection: {
            emailField: null | string;
            formKey: string;
        };
        FormStatusRequest: {
            /** @enum {string} */
            status: "RECEIVED" | "IN_PROGRESS" | "ANSWERED" | "CLOSED";
            /** Format: int64 */
            version: number;
        };
        FormSubmissionDetail: {
            consentText: null | string;
            /** Format: date-time */
            consentedAt: null | string;
            formKey: string;
            /** Format: date-time */
            handledAt: null | string;
            /** Format: int64 */
            handledBy: number | null;
            handledByName: null | string;
            hideableListColumns: string[];
            /** Format: int64 */
            id: number;
            listAutoHidden: boolean;
            listTitleHidden: boolean;
            locale: string;
            memberSubmitted: boolean;
            policyVersion: null | string;
            /** Format: date-time */
            purgeAt: string;
            /** @enum {string} */
            purgeCheck: "FREE" | "REASON_REQUIRED";
            /** Format: date-time */
            receivedAt: string;
            reply: components["schemas"]["FormReply"] | null;
            replyable: boolean;
            /** @enum {string} */
            status: "RECEIVED" | "IN_PROGRESS" | "ANSWERED" | "CLOSED";
            values: components["schemas"]["FormSubmissionValue"][];
            /** Format: int64 */
            version: number;
        };
        FormSubmissionRequest: {
            consent?: components["schemas"]["FormConsentRequest"] | null;
            /** Format: uuid */
            idempotencyKey?: null | string;
            values: {
                [key: string]: unknown;
            };
            website?: null | string;
        };
        FormSubmissionSummary: {
            /** Format: date-time */
            handledAt: null | string;
            /** Format: int64 */
            id: number;
            listValues: components["schemas"]["FormListValue"][];
            /** Format: date-time */
            purgeAt: string;
            /** Format: date-time */
            receivedAt: string;
            /** @enum {string} */
            status: "RECEIVED" | "IN_PROGRESS" | "ANSWERED" | "CLOSED";
            /** Format: int64 */
            version: number;
        };
        FormSubmissionValue: {
            label: string;
            name: string;
            personalData: boolean;
            /** @enum {null|string} */
            type: "TEXT" | "MULTILINE" | "EMAIL" | "PHONE" | "SELECT" | "CHECKBOX" | "DATE" | "NUMBER" | null;
            value: string;
        };
        FormSummary: {
            /** Format: int64 */
            answered: number;
            /** Format: int64 */
            closed: number;
            /** Format: int64 */
            inProgress: number;
            key: string;
            label: string;
            listColumns: components["schemas"]["FormListColumn"][];
            menu: string;
            personalData: boolean;
            preContract: boolean;
            /** Format: int64 */
            received: number;
            replyable: boolean;
            retention: string;
        };
        GroupFieldView: {
            kind: string;
            label: string;
            name: string;
            options: components["schemas"]["OptionView"][] | null;
        };
        GroupPreview: {
            /** Format: int32 */
            count: number;
            summary: string;
        };
        GroupPreviewRequest: {
            /** Format: date */
            asOf?: null | string;
            condition?: null | {
                [key: string]: string;
            };
            context?: null | string;
            /** Format: int64 */
            recipientId?: number | null;
            type?: null | string;
        };
        HoldAccessRequestView: {
            /** Format: date */
            answeredOn: null | string;
            /** @enum {string} */
            channel: "ONLINE" | "EMAIL" | "PHONE" | "LETTER" | "VISIT" | "OTHER" | "UNRECORDED";
            closed: boolean;
            /** Format: date */
            deadline: string;
            editableHere: boolean;
            /** Format: int64 */
            id: number;
            note: null | string;
            /** Format: date */
            requestedOn: string;
        };
        HolidayCheckRequest: {
            /** Format: int32 */
            year: number;
        };
        HolidayList: {
            holidayOffHours: boolean;
            holidays: components["schemas"]["HolidayView"][];
            /** Format: int32 */
            rulesLastYear: number;
            /** Format: date */
            today: string;
            yearCheck: components["schemas"]["HolidayYearCheck"] | null;
        };
        HolidayView: {
            /** Format: date-time */
            createdAt: string;
            createdByName: null | string;
            /** Format: date */
            date: string;
            /** Format: int64 */
            id: number;
            /** @enum {string} */
            kind: "PUBLIC" | "SUBSTITUTE" | "ELECTION" | "TEMPORARY" | "ORGANIZATION";
            name: string;
            removable: boolean;
            /** @enum {string} */
            source: "KASL" | "ADMIN";
        };
        HolidayYearCheck: {
            /** Format: date-time */
            checkedAt: null | string;
            checkedByName: null | string;
            /** Format: int32 */
            year: number;
        };
        ImageCopiesView: {
            items: components["schemas"]["CopyResultView"][];
        };
        ImageCopyRequest: {
            items: components["schemas"]["Item"][];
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
        ImageSlotChange: {
            /** Format: date-time */
            changedAt: string;
            slot: string;
        };
        ImageSlotsView: {
            available: boolean;
            changedSlots: components["schemas"]["ChangedSlot"][];
            limits: components["schemas"]["LimitsView"];
            slots: components["schemas"]["SlotView"][];
        };
        IncidentNoticeAnswers: {
            contact: components["schemas"]["Contact"] | null;
            /** @enum {null|string} */
            incidentType: "LEAK" | "LOSS" | "THEFT" | "DAMAGE" | null;
            leakedItems: {
                [key: string]: components["schemas"]["LeakedItemsAnswer"];
            };
            measures: ("BLOCKED" | "PATCHED" | "RETRIEVED" | "DELETED_CONFIRMED" | "PASSWORD_RESET" | "SESSIONS_ENDED" | "POLICE" | "NONE_YET")[];
            measuresOther: null | string;
            notLeakedHow: null | string;
            /** @enum {null|string} */
            passwordState: "HASHED" | "PLAIN" | "UNKNOWN" | null;
            remedy: null | string;
            update: null | string;
            whenAndHow: null | string;
            whenAndHowUnknown: boolean;
        };
        IncidentNoticeDraft: {
            answers: components["schemas"]["IncidentNoticeAnswers"];
            /** Format: int64 */
            basisNoticeId: number | null;
            /** Format: date-time */
            createdAt: string;
            /** @enum {string} */
            incidentKind: "BREACH" | "POSSIBILITY";
            /** @enum {string} */
            kind: "BREACH" | "POSSIBILITY" | "FOLLOW_UP" | "NOT_LEAKED";
            languages: {
                [key: string]: "WRITE" | "DEFAULT";
            };
            postingBuiltFrom: null | string;
            /** @enum {null|string} */
            purpose: "UPDATE" | "CORRECTION" | null;
            texts: {
                [key: string]: {
                    [key: string]: components["schemas"]["DraftText"];
                };
            };
            /** Format: date-time */
            updatedAt: string;
            updatedByName: string;
            /** Format: int64 */
            version: number;
        };
        IncidentNoticeDraftView: {
            contactWarnings: components["schemas"]["TextBlocks"][];
            draft: components["schemas"]["IncidentNoticeDraft"] | null;
            groupsWithoutMail: ("MEMBERS" | "FORM_SUBMITTERS" | "GUEST_COMMENTERS" | "REPORTERS" | "ADMINS" | "OTHER")[];
            headings: {
                [key: string]: {
                    [key: string]: string;
                };
            };
            known: components["schemas"]["Known"];
            locales: components["schemas"]["LocaleView"][];
            missing: components["schemas"]["TextBlocks"][];
            outdated: components["schemas"]["TextBlocks"][];
            postingStale: boolean;
            previousGroups: ("MEMBERS" | "FORM_SUBMITTERS" | "GUEST_COMMENTERS" | "REPORTERS" | "ADMINS" | "OTHER")[];
            problems: string[];
            /** Format: int32 */
            sentBeforeLastEdit: number;
            /** Format: int32 */
            sentWithThisDraft: number;
        };
        IncidentProfile: {
            /** Format: int64 */
            intrusionReportDeadlineHours: number;
            /** Format: int64 */
            noticeDeadlineHours: number;
            /** Format: int32 */
            postingMinDays: number;
            /** Format: int64 */
            reportDeadlineHours: number;
            /** Format: int32 */
            reportMinSubjects: number;
            /** Format: int32 */
            retentionYears: number;
        };
        IncidentRequest: {
            affectedGroups?: ("MEMBERS" | "FORM_SUBMITTERS" | "GUEST_COMMENTERS" | "REPORTERS" | "ADMINS" | "OTHER")[] | null;
            /** Format: date-time */
            breachConfirmedAt?: null | string;
            /** @enum {null|string} */
            externalIntrusion?: "YES" | "NO" | "UNKNOWN" | null;
            /** Format: int64 */
            intrusionIncidentId?: number | null;
            intrusionReportNote?: null | string;
            /** @enum {null|string} */
            intrusionReportStatus?: "REPORTED" | "PENDING" | "COVERED" | "NOT_APPLICABLE" | null;
            /** Format: date-time */
            intrusionReportedAt?: null | string;
            /** @enum {null|string} */
            kind?: "BREACH" | "POSSIBILITY" | null;
            /** Format: date-time */
            knownAt?: null | string;
            knownHow?: null | string;
            lateReason?: null | string;
            occurredNote?: null | string;
            reportNote?: null | string;
            /** @enum {null|string} */
            reportStatus?: "REPORTED" | "PENDING" | "NOT_REQUIRED" | "MITIGATED" | null;
            /** Format: date-time */
            reportedAt?: null | string;
            /** @enum {null|string} */
            sensitiveOrUnique?: "YES" | "NO" | "UNKNOWN" | null;
            /** Format: int32 */
            subjectEstimate?: number | null;
            title?: null | string;
            /** Format: int64 */
            version: number;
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
        InternalPlanCurrent: {
            current: components["schemas"]["InternalPlanView"] | null;
            /** Format: date-time */
            omittedAt: null | string;
        };
        InternalPlanOmission: {
            /** @enum {string} */
            entity: "SMALL_BUSINESS" | "INDIVIDUAL" | "ORGANIZATION";
            /** Format: date-time */
            recordedAt: string;
            recordedByName: string;
        };
        InternalPlanOmissionRequest: {
            /** @enum {null|string} */
            entity?: "SMALL_BUSINESS" | "INDIVIDUAL" | "ORGANIZATION" | null;
            underTenThousand: boolean;
        };
        InternalPlanOmissionView: {
            omission: components["schemas"]["InternalPlanOmission"] | null;
            /** @enum {string} */
            organizationType: "NONPROFIT" | "COMMERCIAL";
            planExists: boolean;
        };
        InternalPlanView: {
            /** Format: date-time */
            effectiveFrom: string;
            /** Format: kasl-rendered-html */
            renderedHtml: RenderedHtml;
            /** Format: int32 */
            version: number;
        };
        IntrusionForm: {
            cause: null | string;
            damage: null | string;
            followUpReportNote: null | string;
            /** Format: date-time */
            knownAt: null | string;
            knownHow: null | string;
            lateReason: null | string;
            occurredNote: null | string;
            /** @enum {null|string} */
            outage: "YES" | "NO" | null;
            /** Format: date-time */
            outageFrom: null | string;
            /** Format: date-time */
            outageUntil: null | string;
            prevention: null | string;
            /** Format: date */
            reliefExtendedUntil: null | string;
            reliefNote: null | string;
            /** @enum {null|string} */
            reliefStatus: "SUBMITTED" | "PENDING" | "NOT_SUBMITTED" | null;
            /** Format: date */
            reliefSubmittedOn: null | string;
            reportNote: null | string;
            /** @enum {null|string} */
            reportStatus: "REPORTED" | "PENDING" | "COVERED" | "NOT_APPLICABLE" | null;
            /** Format: date-time */
            reportedAt: null | string;
            response: null | string;
            title: null | string;
            /** @enum {null|string} */
            userInfoImpact: "NONE" | "PERSONAL" | "OTHER" | "UNKNOWN" | null;
            userInfoNote: null | string;
            userNoticeNote: null | string;
            /** @enum {null|string} */
            userNoticeStatus: "NOTIFIED" | "PENDING" | "COVERED" | "NOT_REQUIRED" | null;
            /** Format: date-time */
            userNoticedAt: null | string;
        };
        IntrusionIncidentView: {
            closeBlockers: ("OCCURRED_NOTE" | "CAUSE" | "DAMAGE" | "RESPONSE" | "OUTAGE_UNTIL" | "USER_INFO_IMPACT" | "PRIVACY_INCIDENT_MISSING" | "REPORT" | "LATE_REASON" | "USER_NOTICE" | "RELIEF" | "PREVENTION" | "PRIVACY_INCIDENT_OPEN")[];
            /** Format: date-time */
            closedAt: null | string;
            /** Format: date-time */
            createdAt: string;
            createdByName: string;
            /** Format: int64 */
            id: number;
            noticeTargets: ("OUTAGE" | "USER_INFO")[];
            privacyIncidents: components["schemas"]["LinkedPrivacyIncident"][];
            /** Format: date */
            reliefDeadline: null | string;
            /** Format: date-time */
            reportDeadline: string;
            /** @enum {string} */
            status: "OPEN" | "CLOSED";
            /** Format: date-time */
            updatedAt: null | string;
            updatedByName: null | string;
            values: components["schemas"]["IntrusionValues"];
            /** Format: int64 */
            version: number;
        };
        IntrusionLinkRequest: {
            privacyIncident: components["schemas"]["PrivacyIncidentRef"];
            /** Format: int64 */
            version: number;
        };
        IntrusionOpenRequest: {
            privacyIncident?: components["schemas"]["PrivacyIncidentRef"] | null;
            values: components["schemas"]["IntrusionForm"];
        };
        IntrusionProfile: {
            /** Format: int64 */
            noticeMinOutageHours: number;
            /** Format: int32 */
            reliefDeadlineDays: number;
            /** Format: int32 */
            reliefMaxExtensionDays: number;
            /** Format: int64 */
            reportDeadlineHours: number;
            /** Format: int32 */
            retentionYears: number;
        };
        IntrusionUpdateRequest: {
            values: components["schemas"]["IntrusionForm"];
            /** Format: int64 */
            version: number;
        };
        IntrusionValues: {
            cause: null | string;
            damage: null | string;
            followUpReportNote: null | string;
            /** Format: date-time */
            knownAt: string;
            knownHow: string;
            lateReason: null | string;
            occurredNote: null | string;
            /** @enum {string} */
            outage: "YES" | "NO";
            /** Format: date-time */
            outageFrom: null | string;
            /** Format: date-time */
            outageUntil: null | string;
            prevention: null | string;
            /** Format: date */
            reliefExtendedUntil: null | string;
            reliefNote: null | string;
            /** @enum {null|string} */
            reliefStatus: "SUBMITTED" | "PENDING" | "NOT_SUBMITTED" | null;
            /** Format: date */
            reliefSubmittedOn: null | string;
            reportNote: null | string;
            /** @enum {string} */
            reportStatus: "REPORTED" | "PENDING" | "COVERED" | "NOT_APPLICABLE";
            /** Format: date-time */
            reportedAt: null | string;
            response: null | string;
            title: string;
            /** @enum {string} */
            userInfoImpact: "NONE" | "PERSONAL" | "OTHER" | "UNKNOWN";
            userInfoNote: null | string;
            userNoticeNote: null | string;
            /** @enum {string} */
            userNoticeStatus: "NOTIFIED" | "PENDING" | "COVERED" | "NOT_REQUIRED";
            /** Format: date-time */
            userNoticedAt: null | string;
        };
        IntrusionVersionRequest: {
            /** Format: int64 */
            version: number;
        };
        Investigation: {
            accessHandling: null | string;
            choiceReason: null | string;
            /** @enum {null|string} */
            consentNotice: "NONE" | "GENERIC" | null;
            /** @enum {null|string} */
            disclosure: "HIDE_WHILE_HELD" | "HIDE_AFTER_RELEASE" | "NOTIFY" | null;
            noticePlan: null | string;
            releaseContactRequested: boolean;
            scope: null | string;
        };
        IpAccessCheckRequest: {
            /** @enum {string} */
            change: "ADD_RULE" | "REMOVE_RULE" | "SET_DOMESTIC_ONLY";
            enabled?: boolean | null;
            /** Format: date-time */
            expiresAt?: null | string;
            /** @enum {null|string} */
            kind?: "ALLOW_ONLY" | "ALLOW_EXCEPTION" | "BLOCK" | null;
            range?: null | string;
            /** Format: int64 */
            ruleId?: number | null;
            /** @enum {null|string} */
            scope?: "ADMIN" | "SITE" | null;
        };
        IpAccessCheckView: {
            currentIp: string;
            /** @enum {string} */
            verdict: "ALLOWED" | "BLOCKED" | "NOT_ALLOW_LISTED" | "NOT_DOMESTIC";
            wouldBlock: boolean;
        };
        IpAccessStatusView: {
            /** Format: date-time */
            allowOnlyEndsAt: null | string;
            /** Format: int32 */
            allowOnlyRules: number;
            currentIp: string;
            currentIpDomestic: boolean | null;
            domesticOnly: boolean;
            domesticOnlyEnforced: boolean;
            krList: components["schemas"]["KrIpListView"];
        };
        IpLoginStat: {
            /** Format: int64 */
            accounts: number;
            domestic: boolean | null;
            /** Format: int64 */
            failures: number;
            ip: string;
            /** Format: date-time */
            lastSeenAt: string;
            /** Format: int64 */
            logins: number;
        };
        IpRuleRemoveRequest: {
            reason: string;
        };
        IpRuleRequest: {
            /** Format: date-time */
            expiresAt?: null | string;
            /** @enum {string} */
            kind: "ALLOW_ONLY" | "ALLOW_EXCEPTION" | "BLOCK";
            range: string;
            reason: string;
            /** @enum {null|string} */
            scope?: "ADMIN" | "SITE" | null;
        };
        IpRuleView: {
            /** Format: date-time */
            createdAt: string;
            /** Format: int64 */
            createdBy: number | null;
            expired: boolean;
            /** Format: date-time */
            expiresAt: null | string;
            /** Format: int64 */
            id: number;
            /** @enum {string} */
            kind: "ALLOW_ONLY" | "ALLOW_EXCEPTION" | "BLOCK";
            range: string;
            reason: string;
            /** @enum {string} */
            scope: "ADMIN" | "SITE";
        };
        Item: {
            alt: null | string;
            fileId: string;
            longDescription: null | string;
        };
        JsonNode: unknown;
        KindChoice: {
            /** @enum {string} */
            kind: "BREACH" | "POSSIBILITY" | "FOLLOW_UP" | "NOT_LEAKED";
            /** @enum {null|string} */
            purpose: "UPDATE" | "CORRECTION" | null;
        };
        KindCount: {
            /** Format: int64 */
            count: number;
            label: string;
            type: string;
            /** @enum {string} */
            unit: "PEOPLE" | "RECORDS";
        };
        KindView: {
            canGroup: boolean;
            groupFields: components["schemas"]["GroupFieldView"][];
            label: string;
            type: string;
        };
        KindsView: {
            items: components["schemas"]["KindView"][];
        };
        Known: {
            /** Format: date-time */
            breachConfirmedAt: null | string;
            contactKnown: boolean;
            groups: ("MEMBERS" | "FORM_SUBMITTERS" | "GUEST_COMMENTERS" | "REPORTERS" | "ADMINS" | "OTHER")[];
            intrusionReported: boolean;
            kindChoices: components["schemas"]["KindChoice"][];
            /** Format: date-time */
            knownAt: string;
            occurredNote: null | string;
            officer: components["schemas"]["OfficerContact"];
            possible: boolean;
            previousNotice: components["schemas"]["PreviousNotice"] | null;
            processorName: null | string;
            reported: boolean;
            siteName: string;
        };
        KrIpListView: {
            available: boolean;
            configured: boolean;
            /** Format: date-time */
            fileModifiedAt: null | string;
            /** Format: int32 */
            ipv4Ranges: number;
            /** Format: int32 */
            ipv6Ranges: number;
            lastUpdate: components["schemas"]["KrIpUpdateView"] | null;
            /** Format: date-time */
            loadedAt: null | string;
            /** @enum {null|string} */
            problem: "NOT_CONFIGURED" | "MISSING" | "EMPTY" | "INVALID" | "TOO_LARGE" | "UNREADABLE" | null;
        };
        KrIpUpdateView: {
            /** Format: date-time */
            finishedAt: null | string;
            message: null | string;
            /** Format: date-time */
            nextExpectedBy: null | string;
            overdue: boolean;
            /** Format: int32 */
            ranges: number | null;
            /** Format: date-time */
            startedAt: null | string;
            /** @enum {string} */
            state: "RUNNING" | "OK" | "FAILED" | "REJECTED" | "UNREADABLE";
        };
        LaunchChecklistView: {
            /** Format: int32 */
            deferred: number;
            /** Format: int32 */
            done: number;
            next: null | string;
            steps: components["schemas"]["LaunchStepView"][];
            /** Format: int32 */
            total: number;
        };
        LaunchStepDeferralView: {
            /** Format: date-time */
            at: string;
            by: string;
        };
        LaunchStepView: {
            basis: null | string;
            code: string;
            deferrable: boolean;
            deferred: components["schemas"]["LaunchStepDeferralView"] | null;
            /** @enum {string} */
            duty: "REQUIRED" | "REQUIRED_UNLESS_EXEMPT" | "RECOMMENDED";
            label: string;
            link: null | string;
            /** Format: int64 */
            linkId: number | null;
            /** Format: int32 */
            order: number;
            reason: string;
            /** @enum {string} */
            state: "DONE" | "OPEN" | "WAITING" | "UNKNOWN";
            stateNote: null | string;
        };
        LeakedItemsAnswer: {
            items: ("NAME" | "LOGIN_ID" | "NICKNAME" | "EMAIL" | "PASSWORD" | "MOBILE" | "HOME_PHONE" | "WORK_PHONE" | "BIRTH_DATE" | "ADDRESS" | "INQUIRY" | "ATTACHMENT" | "COMMENT" | "IP" | "RRN" | "PASSPORT" | "DRIVER_LICENSE" | "ALIEN_REGISTRATION" | "BANK_ACCOUNT" | "CARD" | "MORE_UNKNOWN" | "UNKNOWN")[];
            others: string[];
            sameAsFirst: boolean;
        };
        LegalNotices: {
            childProtectionReporter: boolean;
            cisoDuty: boolean;
            communicationsSecrecyBasis: boolean;
            damageGuaranteeDuty: boolean;
            illegalFilmingReview: boolean;
            preventiveMeasureDuty: boolean;
            provider: boolean;
            /** @enum {null|string} */
            providerAnswersConflict: "TELECOM" | "COMMERCIAL" | null;
            sensitive: boolean;
        };
        LegalProfileView: {
            childProtectionFacilities: ("NONE" | "KINDERGARTEN" | "CHILDCARE" | "SCHOOL" | "EDUCATION_OFFICE_FACILITY" | "ACADEMY" | "SPORTS_ORGANIZATION" | "MEDICAL" | "CHILD_WELFARE" | "DISABILITY_WELFARE" | "SINGLE_PARENT_WELFARE" | "YOUTH_ACTIVITY" | "YOUTH_COUNSELING" | "OUT_OF_SCHOOL_YOUTH" | "YOUTH_REHABILITATION" | "PROSTITUTION_VICTIM_SUPPORT" | "DOMESTIC_VIOLENCE_SUPPORT" | "SEXUAL_VIOLENCE_SUPPORT" | "ENTERTAINMENT_AGENCY")[];
            /** @enum {string} */
            ciso: "REPORT" | "DESIGNATE" | "NOT_PROVIDER";
            /** @enum {string} */
            damageGuarantee: "REQUIRED" | "EXEMPT" | "BELOW";
            notices: components["schemas"]["LegalNotices"];
            /** @enum {string} */
            organizationType: "NONPROFIT" | "COMMERCIAL";
            /** @enum {string} */
            preventiveMeasureOperator: "YES" | "NO";
            sales: components["schemas"]["SalesView"] | null;
            /** @enum {string} */
            sensitiveMembership: "YES" | "NO";
            /** @enum {string} */
            telecomBusiness: "YES" | "NO";
        };
        LimitsView: {
            /** Format: int64 */
            jpegPixels: number;
            /** Format: int64 */
            maxBytes: number;
            /** Format: int64 */
            pngPixels: number;
            /** Format: int64 */
            progressiveJpegPixels: number;
        };
        LinkedPrivacyIncident: {
            /** Format: int64 */
            id: number;
            /** @enum {string} */
            status: "OPEN" | "CLOSED";
            title: string;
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
        LocaleSlot: {
            entry: components["schemas"]["Entry"] | null;
            locale: string;
            original: boolean;
            source: boolean;
            trashed: boolean;
        };
        LocaleView: {
            isDefault: boolean;
            label: string;
            tag: string;
        };
        LoginRecord: {
            /** Format: date-time */
            at: string;
            ip: null | string;
            /** @enum {null|string} */
            reason: "NO_CHALLENGE" | "MALFORMED" | "UNKNOWN_KEY" | "OTHER_ACCOUNT" | "ACCOUNT_DISABLED" | "ACCOUNT_PENDING" | "ACCOUNT_EXPIRED" | "LOCKED" | "PASSKEY_SUSPENDED" | "USER_HANDLE" | "CHALLENGE" | "ORIGIN" | "RP_ID" | "USER_VERIFICATION" | "SIGNATURE" | "SIGN_COUNT" | "OTHER" | null;
            success: boolean;
        };
        LogoRemoveRequest: {
            version?: null | string;
        };
        LogoRequest: {
            logo: components["schemas"]["ImageDescriptionRequest"];
            version?: null | string;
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
        MailOrder: {
            agency: null | string;
            exempt: boolean;
            number: null | string;
        };
        MailPreview: {
            from: null | string;
            hash: string;
            subject: string;
            text: string;
        };
        MaintenanceNotice: {
            /** Format: date-time */
            endsAt: string;
            reason: null | string;
            /** Format: date-time */
            startsAt: string;
        };
        MaintenanceNoticeView: {
            notice: components["schemas"]["MaintenanceNotice"] | null;
        };
        MaintenanceSchedule: {
            ended: boolean;
            /** Format: date-time */
            endsAt: string;
            reasons: {
                [key: string]: string;
            };
            /** Format: date-time */
            startsAt: string;
            /** Format: date-time */
            updatedAt: string;
            updatedByName: string;
            /** Format: int64 */
            version: number;
        };
        MaintenanceScheduleRequest: {
            /** Format: date-time */
            endsAt: string;
            reasons?: null | {
                [key: string]: string;
            };
            /** Format: date-time */
            startsAt: string;
            /** Format: int64 */
            version?: number | null;
        };
        MaintenanceScheduleState: {
            /** Format: int64 */
            leadTimeMinutes: number;
            schedule: components["schemas"]["MaintenanceSchedule"] | null;
        };
        ManualNoticeRequest: {
            audience?: null | string;
            channel?: null | string;
            /** Format: int64 */
            draftVersion?: number | null;
            /** @enum {null|string} */
            kind?: "BREACH" | "POSSIBILITY" | "FOLLOW_UP" | "NOT_LEAKED" | null;
            manualMethod?: null | string;
            /** Format: date-time */
            noticedAt?: null | string;
            postingLocation?: null | string;
            /** Format: date */
            postingUntil?: null | string;
            /** @enum {null|string} */
            purpose?: "UPDATE" | "CORRECTION" | null;
            /** Format: int32 */
            recipientCount?: number | null;
            /** @enum {null|string} */
            source?: "DRAFT" | "OTHER" | null;
            text?: null | string;
            variant?: null | string;
            /** Format: int64 */
            version: number;
        };
        Me: {
            /** Format: int64 */
            credentialId: number | null;
            displayName: string;
            email: null | string;
            emailVerified: boolean;
            /** Format: int64 */
            id: number;
            menus: components["schemas"]["MenuView"][];
            /** Format: int32 */
            passkeyCount: number;
            pendingEmail: null | string;
            permissions: string[];
            /** Format: int32 */
            recoveryCodesRemaining: number;
            role: components["schemas"]["MeRole"];
            session: components["schemas"]["SessionView"];
            superAdmin: boolean;
            superAdminFeatures: components["schemas"]["FeatureView"][];
            trash: boolean;
            username: string;
        };
        MeRole: {
            /** Format: int64 */
            id: number;
            name: string;
        };
        MenuCatalog: {
            menus: components["schemas"]["MenuItem"][];
            superAdminOnlyMenus: string[];
            unassignedMenus: string[];
        };
        MenuItem: {
            actions: ("VIEW" | "CREATE" | "UPDATE" | "DELETE" | "EXPORT")[];
            /** @enum {string} */
            group: "CONTENT" | "ENGAGEMENT" | "PRIVACY" | "SECURITY" | "SETTINGS";
            key: string;
            label: string;
            /** Format: int32 */
            order: number;
            personalData: boolean;
            /** @enum {string} */
            zone: "CORE" | "SITE";
        };
        MenuView: {
            actions: ("VIEW" | "CREATE" | "UPDATE" | "DELETE" | "EXPORT")[];
            /** @enum {string} */
            group: "CONTENT" | "ENGAGEMENT" | "PRIVACY" | "SECURITY" | "SETTINGS";
            key: string;
            label: string;
            /** Format: int32 */
            order: number;
            personalData: boolean;
            /** @enum {string} */
            zone: "CORE" | "SITE";
        };
        NewIpLogin: {
            /** Format: int64 */
            adminId: number;
            adminName: string;
            /** Format: date-time */
            firstSeenAt: string;
            ip: string;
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
        NoticeComponent: {
            license: string;
            name: string;
            texts: string[];
            version: string;
        };
        NoticeContent: {
            subject: null | string;
            text: string;
        };
        NoticeData: {
            browser: components["schemas"]["ThirdPartyNotices"] | null;
            server: components["schemas"]["ThirdPartyNotices"] | null;
        };
        NoticeDataSource: {
            description: string;
            name: string;
            provider: string;
            texts: string[];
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
        NoticeText: {
            id: string;
            kind: string;
            owners: string[];
            text: string;
        };
        OffHoursLogin: {
            /** Format: int64 */
            adminId: number | null;
            adminName: null | string;
            ip: null | string;
            /** Format: date-time */
            occurredAt: string;
        };
        OffHoursPersonalData: {
            action: string;
            /** Format: int64 */
            adminId: number | null;
            adminName: null | string;
            /** Format: int64 */
            auditLogId: number;
            ip: null | string;
            menu: null | string;
            /** Format: date-time */
            occurredAt: string;
            /** Format: int32 */
            subjects: number;
        };
        OfficerContact: {
            department: null | string;
            email: null | string;
            noDepartment: boolean;
            officerName: null | string;
            phone: null | string;
        };
        OperatorTaskView: {
            /** Format: date-time */
            dueBy: null | string;
            job: string;
            label: string;
            /** Format: date-time */
            lastDoneAt: null | string;
            message: null | string;
            /** @enum {null|string} */
            problem: "FAILED" | "OVERDUE" | "UNREADABLE" | "MISSING" | null;
            problemLabel: null | string;
            /** @enum {null|string} */
            result: "RUNNING" | "OK" | "FAILED" | "REJECTED" | "UNREADABLE" | null;
        };
        OptionView: {
            label: string;
            value: string;
        };
        Original: {
            bodyHtml: string;
            /** Format: int64 */
            id: number;
            images: components["schemas"]["ImageDescriptionView"][];
            locale: string;
            /** Format: kasl-rendered-html */
            renderedHtml: RenderedHtml;
            title: string;
            type: string;
        };
        OutsideContinuousItem: {
            /** @enum {string} */
            basisArticle: "WARRANT" | "A17_1_1" | "A17_1_2" | "A17_4" | "A18_2";
            /** Format: int32 */
            basisItem: number | null;
            check: components["schemas"]["RecipientCheckRecord"] | null;
            consentOutsideNote: null | string;
            /** Format: date */
            endedOn: null | string;
            items: string;
            purpose: string;
            recipient: string;
            /** Format: int64 */
            recipientId: number;
            /** Format: date */
            startedOn: string;
        };
        Overview: {
            /** Format: uuid */
            groupId: null | string;
            /** Format: int64 */
            id: number;
            locale: string;
            locales: components["schemas"]["LocaleSlot"][];
            /** Format: int64 */
            originalId: number;
            originalLocale: string;
            sameAsOriginal: ("TITLE" | "BODY" | "IMAGES")[];
            translatable: boolean;
            type: string;
        };
        PageResponseAccessReviewRecord: {
            items: components["schemas"]["AccessReviewRecord"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponseAccountReviewRecord: {
            items: components["schemas"]["AccountReviewRecord"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponseAdminAccount: {
            items: components["schemas"]["AdminAccount"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponseAuditLogItem: {
            items: components["schemas"]["AuditLogItem"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponseAuditTargetOption: {
            items: components["schemas"]["AuditTargetOption"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponseExposureFindingView: {
            items: components["schemas"]["ExposureFindingView"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponseFailedRecipient: {
            items: components["schemas"]["FailedRecipient"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponseFormSubmissionSummary: {
            items: components["schemas"]["FormSubmissionSummary"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponseIntrusionIncidentView: {
            items: components["schemas"]["IntrusionIncidentView"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponseIpRuleView: {
            items: components["schemas"]["IpRuleView"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponseLoginRecord: {
            items: components["schemas"]["LoginRecord"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponsePlanReviewRecord: {
            items: components["schemas"]["PlanReviewRecord"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponsePolicyDocumentSummary: {
            items: components["schemas"]["PolicyDocumentSummary"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponsePrivacyIncident: {
            items: components["schemas"]["PrivacyIncident"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponsePrivacyProvision: {
            items: components["schemas"]["PrivacyProvision"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponsePrivacyRequestSummary: {
            items: components["schemas"]["PrivacyRequestSummary"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponsePrivacyTrainingRecord: {
            items: components["schemas"]["PrivacyTrainingRecord"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponseRedirectRuleView: {
            items: components["schemas"]["RedirectRuleView"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponseRetentionHoldCandidateView: {
            items: components["schemas"]["RetentionHoldCandidateView"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponseRetentionHoldView: {
            items: components["schemas"]["RetentionHoldView"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponseSubjectView: {
            items: components["schemas"]["SubjectView"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponseTradeRecordSummaryView: {
            items: components["schemas"]["TradeRecordSummaryView"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponseTrashedItem: {
            items: components["schemas"]["TrashedItem"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponseUsageNoticeRecord: {
            items: components["schemas"]["UsageNoticeRecord"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalItems: number;
            /** Format: int32 */
            totalPages: number;
        };
        Palette: {
            color: string;
            dark: components["schemas"]["Colors"];
            darkColor: null | string;
            focusColor: null | string;
            focusSuggestion: null | string;
            light: components["schemas"]["Colors"];
            notes: string[];
            problems: components["schemas"]["Problem"][];
            suggestion: null | string;
        };
        PasskeyAnomaly: {
            /** Format: int64 */
            adminId: number | null;
            adminName: null | string;
            /** Format: date-time */
            occurredAt: string;
        };
        PasskeyOptions: {
            publicKey: {
                [key: string]: unknown;
            };
        };
        PersonalDataExportRecord: {
            /** Format: int64 */
            adminId: number | null;
            adminName: null | string;
            menu: null | string;
            /** Format: date-time */
            occurredAt: string;
            reason: null | string;
            /** Format: int32 */
            subjects: number;
        };
        PlanAccountView: {
            /** Format: date-time */
            createdAt: string;
            /** Format: date-time */
            lastLoginAt: null | string;
            name: string;
            personalData: boolean;
            roleName: string;
        };
        PlanActionRequest: {
            doneBy?: null | string;
            /** Format: date */
            doneOn?: null | string;
            evidence?: null | string;
            /** @enum {null|string} */
            kind?: "DONE" | "DUE_CHANGED" | "REOPENED" | null;
            /** Format: date */
            newDueOn?: null | string;
            note?: null | string;
        };
        PlanActionView: {
            doneBy: null | string;
            /** Format: date */
            doneOn: null | string;
            evidence: null | string;
            /** Format: int64 */
            id: number;
            /** @enum {string} */
            kind: "DONE" | "DUE_CHANGED" | "REOPENED";
            /** Format: date */
            newDueOn: null | string;
            note: string;
            /** Format: date-time */
            recordedAt: string;
            recordedByName: string;
            recordedByRole: string;
        };
        PlanCheckLast: {
            action: null | string;
            /** Format: date */
            actionDueOn: null | string;
            followUp: components["schemas"]["PlanFollowUp"];
            /** Format: int64 */
            itemId: number;
            key: string;
            memo: null | string;
            numbers: number[];
            /** Format: date */
            reviewedOn: string;
            title: string;
        };
        PlanCheckRequest: {
            action?: null | string;
            /** Format: date */
            actionDueOn?: null | string;
            key?: null | string;
            memo?: null | string;
            notTrue: boolean;
        };
        PlanCheckView: {
            key: string;
            last: components["schemas"]["PlanCheckLast"] | null;
            numbers: number[];
            sections: components["schemas"]["PlanSectionView"][];
            sectionsShown: boolean;
            text: string;
            title: string;
        };
        PlanChecklistForm: {
            accounts: components["schemas"]["PlanAccountView"][];
            checkedText: string;
            groups: components["schemas"]["PlanGroupView"][];
            /** Format: int32 */
            planVersion: number;
            revision: string;
        };
        PlanFollowUp: {
            canRecord: boolean;
            /** Format: date */
            doneOn: null | string;
            /** Format: date */
            dueOn: string;
            /** Format: date */
            originalDueOn: string;
            /** Format: int64 */
            overdueDays: number | null;
            records: components["schemas"]["PlanActionView"][];
            /** @enum {string} */
            state: "DONE" | "IN_PROGRESS" | "OVERDUE" | "CARRIED";
        };
        PlanFollowUpCounts: {
            /** Format: int32 */
            carried: number;
            /** Format: int32 */
            done: number;
            /** Format: int32 */
            inProgress: number;
            /** Format: int32 */
            overdue: number;
        };
        PlanGroupRequest: {
            /** @enum {null|string} */
            answer?: "ALL_TRUE" | "SOME_NOT" | null;
            checks?: components["schemas"]["PlanCheckRequest"][] | null;
            key?: null | string;
        };
        PlanGroupView: {
            checks: components["schemas"]["PlanCheckView"][];
            key: string;
            notices: string[];
            title: string;
            values: components["schemas"]["PlanValueView"][];
        };
        PlanItemCounts: {
            /** Format: int32 */
            compliant: number;
            /** Format: int32 */
            insufficient: number;
            /** Format: int32 */
            notApplicable: number;
        };
        PlanOmissionView: {
            recordedByName: string;
            /** Format: date */
            recordedOn: string;
        };
        PlanReviewDetail: {
            items: components["schemas"]["PlanReviewItemView"][];
            /** Format: date */
            previousReviewedOn: null | string;
            review: components["schemas"]["PlanReviewRecord"];
        };
        PlanReviewForm: {
            /** Format: int32 */
            actionDueLimitYears: number;
            checklist: components["schemas"]["PlanChecklistForm"] | null;
            followUps: components["schemas"]["PlanCheckLast"][];
            lastReview: components["schemas"]["PlanReviewRef"] | null;
            omission: components["schemas"]["PlanOmissionView"] | null;
            /** @enum {string} */
            state: "READY" | "OMITTED" | "NO_PLAN";
        };
        PlanReviewItemView: {
            action: null | string;
            /** Format: date */
            actionDueOn: null | string;
            basis: string;
            checkKey: string;
            checkText: string;
            followUp: components["schemas"]["PlanFollowUp"] | null;
            /** Format: int64 */
            id: number;
            key: string;
            memo: null | string;
            /** Format: int32 */
            number: number;
            /** @enum {null|string} */
            previousStatus: "COMPLIANT" | "INSUFFICIENT" | "NOT_APPLICABLE" | null;
            /** @enum {string} */
            status: "COMPLIANT" | "INSUFFICIENT" | "NOT_APPLICABLE";
            title: string;
        };
        PlanReviewRecord: {
            checklistRevision: string;
            counts: components["schemas"]["PlanItemCounts"];
            followUpCounts: components["schemas"]["PlanFollowUpCounts"];
            /** Format: int64 */
            id: number;
            /** Format: int32 */
            planVersion: number;
            /** Format: date-time */
            reviewedAt: string;
            /** Format: date */
            reviewedOn: string;
            /** Format: int64 */
            reviewerId: number;
            reviewerName: string;
            reviewerRole: string;
            summary: null | string;
        };
        PlanReviewRef: {
            checklistRevision: string;
            /** Format: int64 */
            id: number;
            /** Format: date */
            reviewedOn: string;
        };
        PlanReviewRequest: {
            checkedText?: null | string;
            checklistRevision?: null | string;
            groups?: components["schemas"]["PlanGroupRequest"][] | null;
            /** Format: date */
            reviewedOn?: null | string;
            summary?: null | string;
        };
        PlanSectionView: {
            /** Format: int32 */
            number: number;
            /** Format: kasl-rendered-html */
            renderedHtml: RenderedHtml;
            title: string;
        };
        PlanValueView: {
            key: string;
            label: string;
            link: null | string;
            text: string;
        };
        PlanValues: {
            /** Format: int32 */
            adminAccounts: number;
            allowOnly: boolean | null;
            domesticOnly: boolean | null;
            incidentReport: boolean | null;
            incidentReportReason: null | string;
            sessionIdleTimeout: null | string;
            trainingInterval: null | string;
            trainingMethods: string[];
            trainingStart: null | string;
            workHours: null | string;
        };
        PolicyAnswer: {
            fields: {
                [key: string]: unknown;
            };
            reason: null | string;
        };
        PolicyAnswersUpdateRequest: {
            answers: {
                [key: string]: components["schemas"]["PolicyAnswer"];
            };
            /** @enum {string} */
            kind: "PRIVACY_POLICY" | "INTERNAL_PLAN" | "CHILD_PRIVACY" | "TERMS";
            /** Format: int64 */
            version: number;
        };
        PolicyApproval: {
            /** Format: date */
            approvedOn: string;
            name: string;
            reference: null | string;
            title: null | string;
        };
        PolicyApprovalRequest: {
            /** Format: date */
            approvedOn: string;
            name: string;
            reference?: null | string;
            title: string;
        };
        PolicyComparison: {
            /** @enum {string} */
            kind: "PRIVACY_POLICY" | "INTERNAL_PLAN" | "CHILD_PRIVACY" | "TERMS";
            previous: components["schemas"]["PolicyComparisonSide"] | null;
            target: components["schemas"]["PolicyComparisonSide"];
        };
        PolicyComparisonSide: {
            /** Format: date-time */
            effectiveFrom: null | string;
            /** Format: int64 */
            id: number;
            /** Format: kasl-rendered-html */
            renderedHtml: RenderedHtml;
            /** @enum {string} */
            status: "DRAFT" | "SCHEDULED" | "CURRENT" | "ARCHIVED";
            /** Format: int32 */
            version: number;
        };
        PolicyComposeRequest: {
            /** Format: int64 */
            lockVersion: number;
        };
        PolicyContactsUpdateRequest: {
            accessByOfficer?: boolean | null;
            accessContact?: null | string;
            accessDepartment?: null | string;
            nameChange?: null | string;
            noDepartment?: boolean | null;
            officerDepartment?: null | string;
            officerEmail?: null | string;
            officerName?: null | string;
            officerPhone?: null | string;
            officerTitle?: null | string;
            processorName?: null | string;
            version: string;
        };
        PolicyContactsView: {
            accessContact: string;
            accessDepartment: string;
            configuredProcessorName: null | string;
            missingRecommended: string[];
            missingRequired: string[];
            noDepartment: boolean;
            officerDepartment: string;
            officerEmail: string;
            officerName: string;
            officerPhone: string;
            officerTitle: string;
            organizationType: string;
            processorName: null | string;
            processorNameInEffect: boolean;
            processorNameStored: boolean;
            version: string;
        };
        PolicyDocumentDetail: {
            approval: components["schemas"]["PolicyApproval"] | null;
            bodyHtml: string;
            composed: boolean;
            /** Format: date-time */
            createdAt: string;
            /** Format: int64 */
            createdBy: number | null;
            currentProcessorName: null | string;
            /** Format: date-time */
            effectiveFrom: null | string;
            /** Format: date-time */
            effectiveTo: null | string;
            enforcement: components["schemas"]["PolicyEnforcementRecord"] | null;
            facts: components["schemas"]["PolicyFactView"][];
            /** Format: int64 */
            id: number;
            /** @enum {string} */
            kind: "PRIVACY_POLICY" | "INTERNAL_PLAN" | "CHILD_PRIVACY" | "TERMS";
            /** Format: int64 */
            lockVersion: number;
            majorChange: boolean;
            missingContacts: string[];
            outdated: boolean;
            pending: components["schemas"]["PolicyPendingVersion"] | null;
            /** Format: int32 */
            placeholders: number;
            /** Format: int32 */
            previousVersion: number | null;
            processorName: null | string;
            processorNameMissing: boolean;
            reconsentRequired: boolean;
            renameFrom: null | string;
            /** Format: kasl-rendered-html */
            renderedHtml: RenderedHtml;
            /** @enum {string} */
            status: "DRAFT" | "SCHEDULED" | "CURRENT" | "ARCHIVED";
            /** @enum {null|string} */
            termsAudience: "MEMBERS" | "GUESTS" | "BUYERS" | "BOTH" | null;
            /** Format: date-time */
            updatedAt: string;
            /** Format: int32 */
            version: number;
        };
        PolicyDocumentSummary: {
            approval: components["schemas"]["PolicyApproval"] | null;
            changedSettings: string[];
            /** Format: date-time */
            createdAt: string;
            /** Format: date-time */
            effectiveFrom: null | string;
            /** Format: date-time */
            effectiveTo: null | string;
            /** Format: int64 */
            id: number;
            /** @enum {string} */
            kind: "PRIVACY_POLICY" | "INTERNAL_PLAN" | "CHILD_PRIVACY" | "TERMS";
            /** Format: int64 */
            lockVersion: number;
            majorChange: boolean;
            readiness: components["schemas"]["PolicyDraftReadiness"] | null;
            reconsentRequired: boolean;
            /** @enum {string} */
            status: "DRAFT" | "SCHEDULED" | "CURRENT" | "ARCHIVED";
            /** Format: date-time */
            updatedAt: string;
            /** Format: int32 */
            version: number;
        };
        PolicyDraftReadiness: {
            blockers: ("PLACEHOLDERS" | "EMPTY_BODY" | "OVERSEAS_ANSWERS")[];
            /** Format: int32 */
            placeholders: number;
        };
        PolicyDraftRequest: {
            /** @enum {string} */
            kind: "PRIVACY_POLICY" | "INTERNAL_PLAN" | "CHILD_PRIVACY" | "TERMS";
            /** @enum {null|string} */
            source?: "PREVIOUS" | "BLANK" | "ANSWERS" | null;
        };
        PolicyEnforceBlocker: {
            places: components["schemas"]["PolicyFillInPlace"][];
            /** @enum {string} */
            type: "PLACEHOLDERS" | "EMPTY_BODY" | "OVERSEAS_ANSWERS";
        };
        PolicyEnforceItem: {
            id: string;
            /** @enum {string} */
            result: "SAME" | "KEPT" | "NOT_APPLICABLE" | "ASK";
        };
        PolicyEnforceProcessorName: {
            inBody: boolean;
            name: string;
        };
        PolicyEnforceQuestion: {
            details: string[];
            facts: components["schemas"]["PolicyFactView"][];
            id: string;
            item: null | string;
            options: ("CONFIRMED" | "ELSEWHERE" | "NOT_APPLICABLE")[];
            /** @enum {null|string} */
            reason: "MISSING" | "EMPTIED" | "COLUMN" | "COUNTRY" | "NOT_EMPHASIZED" | "EDITED" | "OLD_NAME" | "NEW" | "REMOVED" | null;
            /** @enum {string} */
            type: "ITEM" | "PROCESSOR_NAME" | "FACTS" | "STALE" | "SECTION" | "GUEST_SECTION" | "AGENCY_MISMATCH" | "OVERSEAS_MATCH";
        };
        PolicyEnforceRecordAnswer: {
            /** @enum {string} */
            answer: "CONFIRMED" | "ELSEWHERE" | "NOT_APPLICABLE";
            details: string[];
            item: null | string;
            /** @enum {string} */
            type: "ITEM" | "PROCESSOR_NAME" | "FACTS" | "STALE" | "SECTION" | "GUEST_SECTION" | "AGENCY_MISMATCH" | "OVERSEAS_MATCH";
        };
        PolicyEnforceRequest: {
            adverseChange?: boolean | null;
            answers?: null | {
                [key: string]: "CONFIRMED" | "ELSEWHERE" | "NOT_APPLICABLE";
            };
            approval?: components["schemas"]["PolicyApprovalRequest"] | null;
            bodyConfirmed?: boolean | null;
            changeReason?: null | string;
            earlyReason?: null | string;
            /** Format: date */
            effectiveDate: string;
            /** Format: int64 */
            lockVersion: number;
            majorChange?: boolean | null;
            reconsentRequired?: boolean | null;
            reviewToken: string;
        };
        PolicyEnforcementRecord: {
            answers: components["schemas"]["PolicyEnforceRecordAnswer"][];
            items: components["schemas"]["PolicyEnforceItem"][];
            processorName: components["schemas"]["PolicyEnforceProcessorName"] | null;
        };
        PolicyEnforcementView: {
            /** Format: date */
            adverseEarliestEffectiveDate: null | string;
            approvalRequired: boolean;
            blockers: components["schemas"]["PolicyEnforceBlocker"][];
            /** Format: int64 */
            id: number;
            items: components["schemas"]["PolicyEnforceItem"][];
            /** @enum {string} */
            kind: "PRIVACY_POLICY" | "INTERNAL_PLAN" | "CHILD_PRIVACY" | "TERMS";
            /** Format: int64 */
            lockVersion: number;
            /** Format: date */
            majorRecommendedEffectiveDate: null | string;
            noticeRequired: boolean;
            overseas: components["schemas"]["PolicyOverseasView"] | null;
            /** Format: int32 */
            previousVersion: number | null;
            processorName: components["schemas"]["PolicyEnforceProcessorName"] | null;
            questions: components["schemas"]["PolicyEnforceQuestion"][];
            /** Format: date */
            recommendedEffectiveDate: string;
            /** Format: kasl-rendered-html */
            renderedHtml: RenderedHtml;
            replacesCurrent: boolean;
            reviewToken: string;
            /** @enum {null|string} */
            termsAudience: "MEMBERS" | "GUESTS" | "BUYERS" | "BOTH" | null;
            /** Format: int32 */
            version: number;
        };
        PolicyExampleChoice: {
            help: string;
            label: string;
            options: components["schemas"]["PolicyExampleOption"][];
        };
        PolicyExampleNote: {
            column: string;
            text: string;
        };
        PolicyExampleOption: {
            cells: {
                [key: string]: string;
            };
            id: string;
            label: string;
        };
        PolicyFactView: {
            changed: boolean;
            currentValue: null | string;
            currentValueLabel: null | string;
            key: string;
            label: string;
            value: null | string;
            valueLabel: null | string;
        };
        PolicyField: {
            columns: components["schemas"]["PolicyFieldColumn"][];
            id: string;
            kind: string;
            /** Format: int32 */
            max: number;
            options: string[];
            required: boolean;
            showWhen: components["schemas"]["PolicyShowWhen"] | null;
        };
        PolicyFieldColumn: {
            alsoWhen: components["schemas"]["PolicyShowWhen"] | null;
            auto: null | string;
            id: string;
            kind: string;
            /** Format: int32 */
            max: number;
            options: string[];
            required: boolean;
            showWhen: components["schemas"]["PolicyShowWhen"] | null;
        };
        PolicyFillInPlace: {
            /** Format: int32 */
            count: number;
            /** Format: int32 */
            firstIndex: number;
            heading: string;
        };
        PolicyKindsView: {
            childPrivacyCheck: components["schemas"]["ChildPrivacyCheck"] | null;
            guestCommentsBlocked: boolean;
            kinds: ("PRIVACY_POLICY" | "INTERNAL_PLAN" | "CHILD_PRIVACY" | "TERMS")[];
            privacyGaps: ("GUEST_COMMENTS" | "VISITOR_AI")[];
            /** @enum {null|string} */
            termsAudience: "MEMBERS" | "GUESTS" | "BUYERS" | "BOTH" | null;
        };
        PolicyKnownTrustee: {
            name: string;
            question: null | string;
            unless: null | string;
        };
        PolicyKnownValues: {
            accessContactMissing: boolean;
            accessLogDays: null | string;
            accessRequest: null | string;
            aiProvider: null | string;
            aiRecipient: null | string;
            aiRetention: null | string;
            aiTraining: null | string;
            backupDays: null | string;
            officer: null | string;
            officerTitleMissing: boolean;
            plan: components["schemas"]["PlanValues"] | null;
            privacyRecords: null | string;
            processorName: null | string;
            reportRecords: null | string;
            terms: components["schemas"]["TermsValues"] | null;
            trustees: components["schemas"]["PolicyKnownTrustee"][];
        };
        PolicyMissingItems: {
            questions: components["schemas"]["PolicyMissingQuestion"][];
            settings: ("PROCESSOR_NAME" | "SITE_NAME" | "BUSINESS_INFO" | "OFFICER" | "OFFICER_CONTACT" | "OFFICER_NAME" | "ACCESS_NOTICE" | "RECIPIENT_RETENTION" | "RECIPIENT_FACTORS" | "PAYMENT_RECIPIENT")[];
        };
        PolicyMissingQuestion: {
            field: null | string;
            id: string;
            /** @enum {string} */
            kind: "PRIVACY_POLICY" | "INTERNAL_PLAN" | "CHILD_PRIVACY" | "TERMS";
            state: string;
        };
        PolicyOverseasForm: {
            consent: boolean;
            name: string;
        };
        PolicyOverseasTransfer: {
            contact: string;
            country: string;
            purpose: string;
            recipient: string;
            retention: string;
            use: string;
            whenHow: string;
        };
        PolicyOverseasView: {
            answered: boolean;
            forms: components["schemas"]["PolicyOverseasForm"][];
            transfers: components["schemas"]["PolicyOverseasTransfer"][];
        };
        PolicyPendingVersion: {
            /** Format: int32 */
            changedFacts: number;
            /** Format: date-time */
            effectiveFrom: null | string;
            /** Format: int64 */
            id: number;
            /** @enum {string} */
            status: "DRAFT" | "SCHEDULED" | "CURRENT" | "ARCHIVED";
            /** Format: int32 */
            version: number;
        };
        PolicyPreviewRequest: {
            answers: {
                [key: string]: components["schemas"]["PolicyAnswer"];
            };
            full: boolean;
            /** @enum {string} */
            kind: "PRIVACY_POLICY" | "INTERNAL_PLAN" | "CHILD_PRIVACY" | "TERMS";
        };
        PolicyPreviewView: {
            html: null | string;
            questions: components["schemas"]["PolicyQuestionPreview"][];
        };
        PolicyQuestion: {
            added: boolean;
            answer: components["schemas"]["PolicyAnswer"] | null;
            changes: number[];
            derivedAnswer: components["schemas"]["PolicyAnswer"] | null;
            derivedFrom: null | string;
            examples: components["schemas"]["PolicyVendorExamples"][];
            fields: components["schemas"]["PolicyField"][];
            id: string;
            kinds: ("PRIVACY_POLICY" | "INTERNAL_PLAN" | "CHILD_PRIVACY" | "TERMS")[];
            lawGap: boolean;
            /** Format: int32 */
            rev: number;
            state: string;
        };
        PolicyQuestionPreview: {
            fixed: string[];
            id: string;
            missing: string[];
            paragraphs: string[];
        };
        PolicyQuestionsView: {
            /** @enum {string} */
            kind: "PRIVACY_POLICY" | "INTERNAL_PLAN" | "CHILD_PRIVACY" | "TERMS";
            known: components["schemas"]["PolicyKnownValues"];
            planAgency: null | string;
            questions: components["schemas"]["PolicyQuestion"][];
            /** Format: date-time */
            updatedAt: null | string;
            /** Format: int64 */
            version: number;
        };
        PolicyRenameView: {
            bodyHtml: string;
            /** Format: int32 */
            count: number;
            from: string;
            /** Format: kasl-rendered-html */
            renderedHtml: RenderedHtml;
            to: string;
        };
        PolicySection: {
            differs: boolean;
            edited: boolean;
            heading: string;
            /** Format: int32 */
            placeholders: number;
            /** Format: kasl-rendered-html */
            regeneratedHtml: null | RenderedHtml;
            /** Format: kasl-rendered-html */
            renderedHtml: RenderedHtml;
            /** @enum {string} */
            state: "PRESENT" | "MISSING" | "RETIRED" | "OWN";
        };
        PolicySectionRequest: {
            heading: string;
            /** Format: int64 */
            lockVersion: number;
        };
        PolicySectionsView: {
            /** Format: int64 */
            id: number;
            /** Format: int64 */
            lockVersion: number;
            numbersDiffer: boolean;
            /** Format: kasl-rendered-html */
            regeneratedHtml: RenderedHtml;
            /** Format: kasl-rendered-html */
            renderedHtml: RenderedHtml;
            sections: components["schemas"]["PolicySection"][];
        };
        PolicyShowWhen: {
            field: string;
            negate: boolean;
            question: null | string;
            values: string[];
        };
        PolicyUpdateRequest: {
            bodyHtml: string;
            /** Format: int64 */
            lockVersion: number;
        };
        PolicyVendorExample: {
            cells: {
                [key: string]: string;
            };
            /** Format: date */
            checkedOn: string;
            choice: components["schemas"]["PolicyExampleChoice"] | null;
            id: string;
            label: string;
            notes: components["schemas"]["PolicyExampleNote"][];
            sources: string[];
            vendor: string;
        };
        PolicyVendorExamples: {
            field: string;
            items: components["schemas"]["PolicyVendorExample"][];
            /** Format: int32 */
            maxRows: number;
        };
        PopupZoneCard: {
            href: null | string;
            /** Format: int64 */
            id: number;
            image: components["schemas"]["PublicImage"] | null;
            newWindow: boolean;
            /** @enum {string} */
            placement: "TOP" | "LEFT" | "RIGHT" | "CONTENT";
            text: null | string;
            title: string;
        };
        PopupZoneItemRequest: {
            /** Format: date-time */
            endsAt?: null | string;
            href?: null | string;
            image?: components["schemas"]["ImageDescriptionRequest"] | null;
            locale?: null | string;
            newWindow: boolean;
            /** @enum {string} */
            placement: "TOP" | "LEFT" | "RIGHT" | "CONTENT";
            /** Format: date-time */
            startsAt: string;
            text?: null | string;
            title: string;
            /** Format: int64 */
            version?: number | null;
        };
        PopupZoneItemView: {
            /** Format: date-time */
            endsAt: null | string;
            href: null | string;
            /** Format: int64 */
            id: number;
            image: components["schemas"]["ImageDescriptionView"] | null;
            locale: string;
            newWindow: boolean;
            placed: boolean;
            /** @enum {string} */
            placement: "TOP" | "LEFT" | "RIGHT" | "CONTENT";
            /** Format: int32 */
            sortOrder: number;
            /** Format: date-time */
            startsAt: string;
            /** @enum {string} */
            state: "SCHEDULED" | "ACTIVE" | "ENDED";
            text: null | string;
            title: string;
            /** Format: int64 */
            version: number;
        };
        PopupZoneOrderRequest: {
            ids: number[];
        };
        PostingRequest: {
            /** Format: int64 */
            version: number;
        };
        PreviewTokenRequest: {
            token?: null | string;
        };
        PreviewUrl: {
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
        PreviousNotice: {
            /** @enum {string} */
            kind: "BREACH" | "POSSIBILITY" | "FOLLOW_UP" | "NOT_LEAKED";
            /** Format: date-time */
            sentAt: string;
        };
        PrivacyDecisionRequest: {
            actionNote?: null | string;
            contents?: components["schemas"]["ContentRefRequest"][] | null;
            holdReason?: null | string;
            identityCheck?: null | string;
            objectionMethod?: null | string;
            /** @enum {null|string} */
            outcome?: "DONE" | "PARTIAL" | "REFUSED" | "NO_DATA" | "WITHDRAWN" | "UNVERIFIED" | null;
            recipientChecks?: components["schemas"]["RecipientCheckRequest"][] | null;
            /** @enum {null|string} */
            refusalBasis?: "A35_4_1" | "A35_4_2" | "A35_4_3" | "A36_1" | "A37_2_1" | "A37_2_2" | "A37_2_3" | "A37_2_4" | "OTHER_LAW" | "WITHDRAWN_KEPT" | null;
            refusalNote?: null | string;
            /** @enum {null|string} */
            representativeProof?: "POWER_OF_ATTORNEY" | "LEGAL_REPRESENTATION_DOCUMENT" | "OTHER" | null;
            representativeProofNote?: null | string;
            unlistedChecks?: components["schemas"]["UnlistedCheckRequest"][] | null;
            /** Format: int64 */
            version: number;
            /** @enum {null|string} */
            withdrawnChoice?: "IDENTIFIABLE" | "UNVERIFIED" | "KEEP" | null;
            withdrawnReason?: null | string;
        };
        PrivacyDeferRequest: {
            /** Format: date */
            notifiedOn?: null | string;
            objectionMethod?: null | string;
            reason?: null | string;
            /** Format: int64 */
            version: number;
        };
        PrivacyDismissRequest: {
            reason?: null | string;
            /** Format: int64 */
            version: number;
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
        PrivacyIncidentRef: {
            /** Format: int64 */
            id: number;
            /** Format: int64 */
            version: number;
        };
        PrivacyNoticeRequest: {
            method?: null | string;
            /** Format: date */
            notifiedOn?: null | string;
            /** Format: int64 */
            version: number;
        };
        PrivacyProvision: {
            /** @enum {null|string} */
            basisArticle: "WARRANT" | "A17_1_1" | "A17_1_2" | "A17_4" | "A18_2" | null;
            /** Format: int32 */
            basisItem: number | null;
            basisJudgement: {
                [key: string]: string;
            };
            choiceReason: null | string;
            /** Format: date-time */
            createdAt: string;
            createdByName: string;
            form: null | string;
            hiddenBasis: null | string;
            /** Format: int64 */
            holdId: number | null;
            /** Format: int64 */
            id: number;
            items: string;
            legalBasisNote: null | string;
            limitationRequest: null | string;
            periodNote: null | string;
            /** Format: date */
            providedOn: null | string;
            purpose: string;
            recipientContact: null | string;
            /** Format: int64 */
            recipientId: number | null;
            recipientOrg: string;
            /** Format: int32 */
            recipientRevision: number | null;
            /** @enum {null|string} */
            requestType: "WARRANT" | "VOLUNTARY" | null;
            /** Format: date */
            requestedOn: null | string;
            requester: null | string;
            scopes: components["schemas"]["Scope"][];
            /** Format: int64 */
            seriesOf: number | null;
            /** @enum {string} */
            status: "PROVIDED" | "WARRANT_REQUESTED" | "REFUSED";
            /** Format: date-time */
            updatedAt: null | string;
            updatedByName: null | string;
            /** @enum {string} */
            useType: "PURPOSE_OUT_USE" | "THIRD_PARTY";
            /** Format: int64 */
            version: number;
            /** @enum {null|string} */
            visibility: "SHOWN" | "HIDDEN" | null;
        };
        PrivacyRequestDetail: {
            actionNote: null | string;
            /** @enum {string} */
            channel: "ONLINE" | "EMAIL" | "PHONE" | "LETTER" | "VISIT" | "OTHER" | "UNRECORDED";
            /** Format: date-time */
            closedAt: null | string;
            contents: components["schemas"]["ContentEntryView"][];
            /** Format: date-time */
            createdAt: string;
            createdByName: string;
            /** Format: date */
            deferredNotifiedOn: null | string;
            deferredReason: null | string;
            dismissible: boolean;
            /** Format: date */
            dueOn: string;
            /** Format: int64 */
            holdId: number | null;
            /** Format: int64 */
            id: number;
            identityCheck: null | string;
            kinds: ("ACCESS" | "CORRECTION" | "DELETION" | "SUSPENSION" | "CONSENT_WITHDRAWAL" | "OTHER")[];
            noticeMethod: null | string;
            /** Format: date */
            notifiedOn: null | string;
            objectionMethod: null | string;
            onlineUnverified: boolean;
            /** @enum {null|string} */
            outcome: "DONE" | "PARTIAL" | "REFUSED" | "NO_DATA" | "WITHDRAWN" | "UNVERIFIED" | null;
            /** Format: date */
            receivedOn: string;
            recipientChecks: components["schemas"]["RecipientCheckRecord"][];
            /** @enum {null|string} */
            refusalBasis: "A35_4_1" | "A35_4_2" | "A35_4_3" | "A36_1" | "A37_2_1" | "A37_2_2" | "A37_2_3" | "A37_2_4" | "OTHER_LAW" | "WITHDRAWN_KEPT" | null;
            refusalNote: null | string;
            /** @enum {string} */
            relation: "SELF" | "LEGAL_REPRESENTATIVE" | "OTHER_LEGAL_REPRESENTATIVE" | "DELEGATE";
            /** @enum {null|string} */
            representativeProof: "POWER_OF_ATTORNEY" | "LEGAL_REPRESENTATION_DOCUMENT" | "OTHER" | null;
            representativeProofNote: null | string;
            requestDetail: null | string;
            requesterContact: null | string;
            requesterName: null | string;
            /** @enum {string} */
            state: "OPEN" | "DUE_SOON" | "OVERDUE" | "DEFERRED" | "CLOSED";
            subject: null | string;
            subjectRefs: string[];
            superAdminRequired: boolean;
            unlistedChecks: components["schemas"]["UnlistedCheckRecord"][];
            /** @enum {null|string} */
            unverifiedReason: "NO_RESPONSE" | "INSUFFICIENT" | "MISMATCH" | null;
            /** Format: date-time */
            updatedAt: null | string;
            updatedByName: null | string;
            verificationRequests: components["schemas"]["VerificationRequest"][];
            /** Format: int64 */
            version: number;
            /** @enum {null|string} */
            withdrawnChoice: "IDENTIFIABLE" | "UNVERIFIED" | "KEEP" | null;
            withdrawnContent: boolean;
            withdrawnReason: null | string;
        };
        PrivacyRequestEntryRequest: {
            actionNote?: null | string;
            /** @enum {null|string} */
            channel?: "ONLINE" | "EMAIL" | "PHONE" | "LETTER" | "VISIT" | "OTHER" | "UNRECORDED" | null;
            identityCheck?: null | string;
            kinds?: ("ACCESS" | "CORRECTION" | "DELETION" | "SUSPENSION" | "CONSENT_WITHDRAWAL" | "OTHER")[] | null;
            /** Format: int64 */
            memberId?: number | null;
            /** Format: date */
            receivedOn?: null | string;
            /** @enum {null|string} */
            relation?: "SELF" | "LEGAL_REPRESENTATIVE" | "OTHER_LEGAL_REPRESENTATIVE" | "DELEGATE" | null;
            /** @enum {null|string} */
            representativeProof?: "POWER_OF_ATTORNEY" | "LEGAL_REPRESENTATION_DOCUMENT" | "OTHER" | null;
            representativeProofNote?: null | string;
            requestDetail?: null | string;
            requesterContact?: null | string;
            requesterName?: null | string;
            subjectRefs?: string[] | null;
            /** Format: int64 */
            version: number;
            withdrawnContent?: boolean | null;
        };
        PrivacyRequestProfile: {
            /** Format: int32 */
            alertDaysBefore: number;
            /** Format: int32 */
            contentLimit: number;
            /** Format: int32 */
            deadlineDays: number;
            refusalBases: components["schemas"]["RefusalBasisView"][];
            /** Format: int32 */
            retentionYears: number;
            /** Format: date */
            today: string;
            /** Format: int32 */
            verificationRequestsMax: number;
            withdrawnContentTypes: components["schemas"]["WithdrawnTypeView"][];
        };
        PrivacyRequestReceipt: {
            /** Format: date */
            dueOn: string;
            /** Format: int64 */
            id: number | null;
            /** Format: date */
            receivedOn: string;
        };
        PrivacyRequestSubmitRequest: {
            kinds?: ("ACCESS" | "CORRECTION" | "DELETION" | "SUSPENSION" | "CONSENT_WITHDRAWAL" | "OTHER")[] | null;
            /** @enum {null|string} */
            relation?: "SELF" | "LEGAL_REPRESENTATIVE" | "OTHER_LEGAL_REPRESENTATIVE" | "DELEGATE" | null;
            requestDetail?: null | string;
            requesterContact?: null | string;
            requesterName?: null | string;
            website?: null | string;
        };
        PrivacyRequestSummary: {
            /** @enum {string} */
            channel: "ONLINE" | "EMAIL" | "PHONE" | "LETTER" | "VISIT" | "OTHER" | "UNRECORDED";
            /** Format: date */
            dueOn: string;
            /** Format: int64 */
            holdId: number | null;
            /** Format: int64 */
            id: number;
            kinds: ("ACCESS" | "CORRECTION" | "DELETION" | "SUSPENSION" | "CONSENT_WITHDRAWAL" | "OTHER")[];
            onlineUnverified: boolean;
            /** @enum {null|string} */
            outcome: "DONE" | "PARTIAL" | "REFUSED" | "NO_DATA" | "WITHDRAWN" | "UNVERIFIED" | null;
            /** Format: date */
            receivedOn: string;
            /** @enum {string} */
            relation: "SELF" | "LEGAL_REPRESENTATIVE" | "OTHER_LEGAL_REPRESENTATIVE" | "DELEGATE";
            /** @enum {string} */
            state: "OPEN" | "DUE_SOON" | "OVERDUE" | "DEFERRED" | "CLOSED";
            superAdminRequired: boolean;
        };
        PrivacyTrainingOverview: {
            /** @enum {string} */
            duty: "REQUIRED" | "DEPENDS" | "RECOMMENDED";
            people: components["schemas"]["PrivacyTrainingPerson"][];
            schedule: components["schemas"]["PrivacyTrainingSchedule"];
        };
        PrivacyTrainingPerson: {
            /** Format: int64 */
            accountId: number;
            displayName: string;
            /** Format: date */
            dueOn: null | string;
            handlesPersonalData: boolean;
            /** Format: date */
            lastTrainedOn: null | string;
            roleName: string;
            /** @enum {null|string} */
            state: "FIRST_OVERDUE" | "OVERDUE" | "NO_RECORD" | "FIRST_NEEDED" | "FIRST_SOON" | "SOON" | "DONE" | null;
            username: string;
        };
        PrivacyTrainingRecord: {
            attendees: string[];
            /** Format: int64 */
            id: number;
            otherAudience: null | string;
            /** Format: date-time */
            recordedAt: string;
            /** Format: int64 */
            recordedById: number;
            recordedByName: string;
            recordedByRole: string;
            summary: string;
            /** Format: date */
            trainedOn: string;
        };
        PrivacyTrainingRequest: {
            accountIds?: number[] | null;
            otherAudience?: null | string;
            summary: string;
            /** Format: date */
            trainedOn?: null | string;
        };
        PrivacyTrainingSchedule: {
            /** @enum {string} */
            firstTraining: "BEFORE_ACCESS" | "WITHIN_7_DAYS" | "WITHIN_30_DAYS";
            /** @enum {string} */
            interval: "YEARLY" | "HALF_YEARLY";
            methods: ("ONLINE" | "HANDOUT" | "IN_PERSON" | "EXTERNAL")[];
        };
        PrivacyTrainingScheduleRequest: {
            /** @enum {string} */
            firstTraining: "BEFORE_ACCESS" | "WITHIN_7_DAYS" | "WITHIN_30_DAYS";
            /** @enum {string} */
            interval: "YEARLY" | "HALF_YEARLY";
            methods: ("ONLINE" | "HANDOUT" | "IN_PERSON" | "EXTERNAL")[];
        };
        PrivacyUnverifiedRequest: {
            acknowledged?: boolean | null;
            closingNote?: null | string;
            noticeMethod?: null | string;
            /** Format: date */
            notifiedOn?: null | string;
            objectionMethod?: null | string;
            /** @enum {null|string} */
            reason?: "NO_RESPONSE" | "INSUFFICIENT" | "MISMATCH" | null;
            verificationRequests?: components["schemas"]["VerificationRequestEntry"][] | null;
            /** Format: int64 */
            version: number;
        };
        Problem: {
            code: string;
            /** Format: double */
            ratio: number;
            /** Format: double */
            required: number;
        };
        ProvisionBasisView: {
            /** @enum {string} */
            article: "WARRANT" | "A17_1_1" | "A17_1_2" | "A17_4" | "A18_2";
            contract: boolean;
            /** Format: int32 */
            item: number | null;
            judgementFields: string[];
            listOnly: boolean;
            noteRequired: boolean;
            publicOnly: boolean;
            selectable: boolean;
        };
        ProvisionItem: {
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
        ProvisionProfile: {
            bases: components["schemas"]["ProvisionBasisView"][];
            consentKinds: string[];
            /** Format: int32 */
            retentionYears: number;
            /** Format: date */
            today: string;
        };
        ProvisionRecipient: {
            /** @enum {string} */
            basisArticle: "WARRANT" | "A17_1_1" | "A17_1_2" | "A17_4" | "A18_2";
            /** Format: int32 */
            basisItem: number | null;
            basisJudgement: {
                [key: string]: string;
            };
            basisReason: string;
            consentOutsideNote: null | string;
            /** @enum {null|string} */
            consentSource: "MEMBER_ITEM" | "OUTSIDE" | null;
            contact: null | string;
            /** Format: date-time */
            createdAt: string;
            createdByName: string;
            /** @enum {string} */
            delivery: "PER_ROUND" | "CONTINUOUS";
            deliveryReason: string;
            endReason: null | string;
            /** Format: date */
            endedOn: null | string;
            hiddenBasis: null | string;
            /** Format: int64 */
            id: number;
            items: string;
            legalBasisNote: null | string;
            name: string;
            overseas: boolean;
            purpose: string;
            recipientRetention: null | string;
            refusalDisadvantage: null | string;
            /** Format: int32 */
            revision: number;
            /** Format: int32 */
            roundCount: number;
            /** Format: date */
            startedOn: string;
            subjectType: null | string;
            /** Format: date-time */
            updatedAt: null | string;
            updatedByName: null | string;
            /** Format: int64 */
            version: number;
            /** @enum {string} */
            visibility: "SHOWN" | "HIDDEN";
        };
        ProvisionRequest: {
            /** @enum {null|string} */
            basisArticle?: "WARRANT" | "A17_1_1" | "A17_1_2" | "A17_4" | "A18_2" | null;
            /** Format: int32 */
            basisItem?: number | null;
            choiceReason?: null | string;
            form?: null | string;
            hiddenBasis?: null | string;
            items?: null | string;
            legalBasisNote?: null | string;
            limitationRequest?: null | string;
            periodNote?: null | string;
            /** Format: date */
            providedOn?: null | string;
            purpose?: null | string;
            reason?: null | string;
            recipientContact?: null | string;
            /** Format: int64 */
            recipientId?: number | null;
            recipientOrg?: null | string;
            /** @enum {null|string} */
            requestType?: "WARRANT" | "VOLUNTARY" | null;
            /** Format: date */
            requestedOn?: null | string;
            requester?: null | string;
            scopes?: components["schemas"]["ScopeRequest"][] | null;
            /** Format: int64 */
            seriesOf?: number | null;
            /** @enum {null|string} */
            status?: "PROVIDED" | "WARRANT_REQUESTED" | "REFUSED" | null;
            /** @enum {null|string} */
            useType?: "PURPOSE_OUT_USE" | "THIRD_PARTY" | null;
            /** Format: int64 */
            version: number;
            /** @enum {null|string} */
            visibility?: "SHOWN" | "HIDDEN" | null;
        };
        PublicBusinessInfo: {
            address: string;
            complaintAddress: null | string;
            email: string;
            hostingProvider: string;
            mailOrder: components["schemas"]["MailOrder"] | null;
            phone: string;
            purchaseSafety: components["schemas"]["SafePurchase"] | null;
            registrationNumber: string;
            representative: string;
            tradeName: null | string;
        };
        PublicBusinessInfoView: {
            info: components["schemas"]["PublicBusinessInfo"] | null;
        };
        PublicChildPrivacyCurrent: {
            /** Format: date-time */
            effectiveFrom: string;
            /** Format: kasl-rendered-html */
            renderedHtml: RenderedHtml;
            /** Format: int32 */
            version: number;
        };
        PublicChildPrivacyView: {
            current: components["schemas"]["PublicChildPrivacyCurrent"] | null;
        };
        PublicFormField: {
            help: null | string;
            label: string;
            max: null | string;
            /** Format: int32 */
            maxLength: number;
            min: null | string;
            name: string;
            options: components["schemas"]["PublicFormOption"][];
            required: boolean;
            /** @enum {string} */
            type: "TEXT" | "MULTILINE" | "EMAIL" | "PHONE" | "SELECT" | "CHECKBOX" | "DATE" | "NUMBER";
        };
        PublicFormOption: {
            label: string;
            value: string;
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
        PublicFormView: {
            alternativeContact: null | string;
            collectionConsentRequired: boolean;
            fields: components["schemas"]["PublicFormField"][];
            key: string;
            label: string;
            personalItems: string[];
            policyUrl: string;
            policyVersion: null | string;
            privacyPolicyPending: boolean;
            purpose: string;
            replyable: boolean;
            retention: string;
            transfer: components["schemas"]["PublicFormTransfer"] | null;
        };
        PublicImage: {
            alt: string;
            focalPoint: components["schemas"]["FocalPoint"] | null;
            /** Format: int32 */
            height: number;
            longDescription: null | string;
            url: string;
            variants: components["schemas"]["Variant"][];
            /** Format: int32 */
            width: number;
        };
        PublicPolicyComparisonSide: {
            /** Format: date-time */
            effectiveFrom: string;
            /** Format: kasl-rendered-html */
            renderedHtml: RenderedHtml;
            /** @enum {string} */
            status: "DRAFT" | "SCHEDULED" | "CURRENT" | "ARCHIVED";
            /** Format: int32 */
            version: number;
        };
        PublicPolicyComparisonView: {
            previous: components["schemas"]["PublicPolicyComparisonSide"];
            target: components["schemas"]["PublicPolicyComparisonSide"];
        };
        PublicPolicyPeriod: {
            /** Format: date-time */
            effectiveFrom: string;
            /** Format: date-time */
            effectiveTo: string;
            /** Format: int32 */
            version: number;
        };
        PublicPolicyUpcoming: {
            changeReason: null | string;
            /** Format: date-time */
            effectiveFrom: string;
            majorChange: boolean;
            reconsentRequired: boolean;
            /** Format: int32 */
            version: number;
        };
        PublicPolicyVersionView: {
            changeReason: null | string;
            /** Format: int32 */
            currentVersion: number | null;
            /** Format: date-time */
            effectiveFrom: string;
            /** Format: date-time */
            effectiveTo: null | string;
            majorChange: boolean;
            /** Format: int32 */
            previousVersion: number | null;
            processorName: null | string;
            reconsentRequired: boolean;
            /** Format: kasl-rendered-html */
            renderedHtml: RenderedHtml;
            /** @enum {string} */
            status: "DRAFT" | "SCHEDULED" | "CURRENT" | "ARCHIVED";
            /** Format: int32 */
            version: number;
        };
        PublicPolicyView: {
            /** Format: date-time */
            effectiveFrom: string;
            previousVersions: components["schemas"]["PublicPolicyPeriod"][];
            processorName: null | string;
            /** Format: kasl-rendered-html */
            renderedHtml: RenderedHtml;
            upcoming: components["schemas"]["PublicPolicyUpcoming"] | null;
            /** Format: int32 */
            version: number;
        };
        PublicPrivacyRequestProfile: {
            /** Format: int32 */
            deadlineDays: number;
            /** Format: int32 */
            retentionYears: number;
        };
        PublicTermsView: {
            current: components["schemas"]["PublicPolicyView"] | null;
        };
        ReasonRequest: {
            reason: string;
            /** Format: int64 */
            version?: number | null;
        };
        RebuildRequest: {
            /** Format: date */
            asOf?: null | string;
            condition?: null | {
                [key: string]: string;
            };
            /** Format: int32 */
            confirmedCount?: number | null;
            reason?: null | string;
            /** Format: int64 */
            version: number;
        };
        RecentActivity: {
            action: string;
            actionLabel: string;
            actorLabel: null | string;
            /** @enum {string} */
            actorType: "ADMIN" | "MEMBER" | "SYSTEM";
            /** Format: int64 */
            id: number;
            /** Format: date-time */
            occurredAt: string;
            targetTypeName: null | string;
        };
        RecipientCheckRecord: {
            /** Format: date-time */
            checkedAt: string;
            checkedByName: string;
            included: boolean;
            /** Format: int64 */
            recipientId: number;
            recipientName: string;
        };
        RecipientCheckRequest: {
            included?: boolean | null;
            /** Format: int64 */
            recipientId: number;
        };
        RecipientEndRequest: {
            /** Format: date */
            endedOn?: null | string;
            reason?: null | string;
            /** Format: int64 */
            version: number;
        };
        RecipientRequest: {
            /** @enum {null|string} */
            basisArticle?: "WARRANT" | "A17_1_1" | "A17_1_2" | "A17_4" | "A18_2" | null;
            /** Format: int32 */
            basisItem?: number | null;
            basisJudgement?: null | {
                [key: string]: string;
            };
            basisReason?: null | string;
            consentOutsideNote?: null | string;
            /** @enum {null|string} */
            consentSource?: "MEMBER_ITEM" | "OUTSIDE" | null;
            contact?: null | string;
            /** @enum {null|string} */
            delivery?: "PER_ROUND" | "CONTINUOUS" | null;
            deliveryReason?: null | string;
            hiddenBasis?: null | string;
            items?: null | string;
            legalBasisNote?: null | string;
            name?: null | string;
            overseas?: boolean | null;
            purpose?: null | string;
            reason?: null | string;
            recipientRetention?: null | string;
            refusalDisadvantage?: null | string;
            refusalDisadvantageExists?: boolean | null;
            /** Format: date */
            startedOn?: null | string;
            subjectType?: null | string;
            thirdPartyConfirmed?: boolean | null;
            /** Format: int64 */
            version: number;
            /** @enum {null|string} */
            visibility?: "SHOWN" | "HIDDEN" | null;
        };
        RecoveryCodeStatus: {
            low: boolean;
            /** Format: int32 */
            remaining: number;
        };
        RecoveryCodesResponse: {
            codes: string[];
        };
        RecoveryExtension: {
            /** Format: date-time */
            expiresAt: string;
            /** Format: int64 */
            expiresInSeconds: number;
            /** Format: int32 */
            extensionsLeft: number;
        };
        RecoveryRegisterRequest: {
            credential: components["schemas"]["JsonNode"];
            name: string;
        };
        RecoveryRegisterResponse: {
            recoveryCodes: string[];
        };
        RecoveryRequest: {
            code: string;
            username: string;
        };
        RecoverySessionResponse: {
            account: components["schemas"]["AccountView"];
            /** Format: date-time */
            expiresAt: string;
            /** Format: int64 */
            expiresInSeconds: number;
            /** Format: int32 */
            extensionsLeft: number;
        };
        RedirectRequest: {
            newPath: string;
            note?: null | string;
            oldPath: string;
            prefix?: boolean | null;
        };
        RedirectRuleView: {
            /** Format: date-time */
            createdAt: string;
            /** Format: int64 */
            createdBy: number | null;
            /** Format: int64 */
            id: number;
            newPath: string;
            newPathKnown: boolean;
            note: null | string;
            oldPath: string;
            oldPathLive: boolean;
            prefix: boolean;
            source: string;
        };
        RefusalBasisView: {
            /** @enum {string} */
            basis: "A35_4_1" | "A35_4_2" | "A35_4_3" | "A36_1" | "A37_2_1" | "A37_2_2" | "A37_2_3" | "A37_2_4" | "OTHER_LAW" | "WITHDRAWN_KEPT";
            kinds: ("ACCESS" | "CORRECTION" | "DELETION" | "SUSPENSION" | "CONSENT_WITHDRAWAL" | "OTHER")[];
            publicOnly: boolean;
        };
        RegenerateRequest: {
            block?: null | string;
            locale: string;
            variant: string;
            /** Format: int64 */
            version: number;
        };
        RegisterRequest: {
            credential: components["schemas"]["JsonNode"];
            email?: null | string;
            name: string;
            token: string;
        };
        RelatedTradeRecordView: {
            /** Format: date */
            completedOn: string;
            /** Format: date */
            expiresOn: string;
            /** Format: int64 */
            id: number;
            kinds: string[];
        };
        RenameRequest: {
            name: string;
        };
        ReopenRequest: {
            /** Format: int64 */
            version: number;
        };
        RepeatedFailure: {
            /** Format: date */
            date: string;
            /** Format: int64 */
            failures: number;
            ip: string;
        };
        RequestedPost: {
            /** Format: int64 */
            id: number;
            /** Format: int32 */
            imageCount: number;
            title: string;
            type: string;
            typeName: string;
        };
        ResetRequest: {
            /** Format: int64 */
            darkVersion?: number | null;
            /** Format: int64 */
            focusVersion?: number | null;
            /** Format: int64 */
            version?: number | null;
        };
        RetentionAccessRequest: {
            /** Format: date */
            answeredOn?: null | string;
            /** @enum {null|string} */
            channel?: "ONLINE" | "EMAIL" | "PHONE" | "LETTER" | "VISIT" | "OTHER" | "UNRECORDED" | null;
            note?: null | string;
            /** Format: date */
            requestedOn: string;
        };
        RetentionAgencyNoticeRequest: {
            agencyNote?: null | string;
            /** Format: date */
            agencyNotifiedOn: string;
            /** Format: int64 */
            version: number;
        };
        RetentionHoldCandidateView: {
            author: null | string;
            /** Format: date */
            date: null | string;
            detail: null | string;
            /** Format: int64 */
            id: number;
            label: string;
            status: null | string;
            type: string;
        };
        RetentionHoldExtendRequest: {
            /** Format: date */
            expiresOn: string;
            reason: string;
            /** Format: int64 */
            version: number;
        };
        RetentionHoldReleaseRequest: {
            reason: string;
            /** Format: int64 */
            version: number;
        };
        RetentionHoldRequest: {
            accessHandling?: null | string;
            /** @enum {string} */
            basis: "COURT_ORDER" | "STATUTORY" | "OTHER";
            choiceReason?: null | string;
            consentItems?: ("MARKETING" | "SENSITIVE" | "OPTIONAL")[] | null;
            /** @enum {null|string} */
            consentNotice?: "NONE" | "GENERIC" | null;
            /** @enum {null|string} */
            disclosure?: "HIDE_WHILE_HELD" | "HIDE_AFTER_RELEASE" | "NOTIFY" | null;
            /** Format: date */
            expiresOn: string;
            /** Format: date */
            issuedOn?: null | string;
            legalBasis?: null | string;
            /** Format: date-time */
            logFrom?: null | string;
            logIp?: null | string;
            /** Format: date-time */
            logTo?: null | string;
            noticeAnswer?: null | string;
            noticePermitted?: boolean | null;
            noticePlan?: null | string;
            noticeRecord?: null | string;
            /** Format: date */
            periodFrom?: null | string;
            /** Format: date */
            periodTo?: null | string;
            reason: string;
            /** @enum {null|string} */
            reasonType?: "INVESTIGATION" | "LITIGATION" | "MEDIATION_COMPLAINT" | "RIGHTS_INFRINGEMENT" | null;
            reference?: null | string;
            releaseContactRequested?: boolean | null;
            scope?: null | string;
            secrecy?: boolean | null;
            /** Format: int64 */
            targetId?: number | null;
            targetType: string;
        };
        RetentionHoldTypeView: {
            label: string;
            memberScope: boolean;
            type: string;
        };
        RetentionHoldView: {
            accessRequests: components["schemas"]["HoldAccessRequestView"][];
            active: boolean;
            agencyNoticeNote: null | string;
            /** Format: date */
            agencyNotifiedOn: null | string;
            /** @enum {string} */
            basis: "COURT_ORDER" | "STATUTORY" | "OTHER";
            basisLabel: string;
            consentItems: ("MARKETING" | "SENSITIVE" | "OPTIONAL")[];
            /** Format: date-time */
            createdAt: string;
            createdByName: string;
            /** Format: date */
            expiresOn: string;
            extendable: boolean;
            /** Format: date-time */
            extendedAt: null | string;
            /** Format: int64 */
            id: number;
            investigation: components["schemas"]["Investigation"];
            /** Format: date */
            issuedOn: null | string;
            legalBasis: null | string;
            /** Format: date-time */
            logFrom: null | string;
            logIp: null | string;
            /** Format: date-time */
            logTo: null | string;
            noticeAnswer: null | string;
            noticeExpectedAfterEnd: boolean;
            noticeMissing: boolean;
            noticePermitted: boolean;
            noticeRecord: null | string;
            noticeSendable: boolean;
            /** Format: date-time */
            noticeSentAt: null | string;
            noticeSentByName: null | string;
            /** Format: date */
            periodFrom: null | string;
            /** Format: date */
            periodTo: null | string;
            provisions: components["schemas"]["PrivacyProvision"][];
            reason: string;
            /** @enum {null|string} */
            reasonType: "INVESTIGATION" | "LITIGATION" | "MEDIATION_COMPLAINT" | "RIGHTS_INFRINGEMENT" | null;
            reference: null | string;
            /** Format: date-time */
            releasedAt: null | string;
            releasedByName: null | string;
            secrecy: boolean | null;
            /** Format: int64 */
            targetId: number;
            targetType: string;
            targetTypeLabel: string;
            /** Format: int64 */
            version: number;
        };
        RetentionNoticePreview: {
            subject: string;
            text: string;
            to: string;
        };
        RetentionNoticeRequest: {
            answer?: null | string;
            permitted: boolean;
            record?: null | string;
            /** Format: int64 */
            version: number;
        };
        RetentionProfileView: {
            /** Format: date */
            maxExpiresOn: string;
            /** @enum {string} */
            operatorKind: "COMMERCIAL" | "NON_PROFIT" | "UNKNOWN";
            /** Format: date */
            otherDefaultExpiresOn: string;
            preservationRequestWarning: boolean;
        };
        RetentionProvisionRequest: {
            /** Format: int32 */
            basisItem?: number | null;
            choiceReason?: null | string;
            hiddenBasis?: null | string;
            items?: null | string;
            legalBasisNote?: null | string;
            limitationRequest?: null | string;
            /** Format: date */
            providedOn?: null | string;
            purpose?: null | string;
            recipient?: null | string;
            recipientContact?: null | string;
            /** @enum {null|string} */
            requestType?: "WARRANT" | "VOLUNTARY" | null;
            scopes?: components["schemas"]["ScopeForm"][] | null;
            /** @enum {null|string} */
            visibility?: "SHOWN" | "HIDDEN" | null;
        };
        RetentionSnapshotContent: {
            fields: components["schemas"]["RetentionSnapshotField"][];
            files: components["schemas"]["RetentionSnapshotFileView"][];
            snapshot: components["schemas"]["RetentionSnapshotView"];
        };
        RetentionSnapshotCount: {
            /** Format: int64 */
            count: number;
            label: string;
            type: string;
        };
        RetentionSnapshotField: {
            label: string;
            value: string;
        };
        RetentionSnapshotFileContent: {
            blurFirst: boolean;
            content: string;
            contentType: string;
            /** Format: int64 */
            id: number;
            name: string;
            /** Format: int64 */
            targetId: number;
            targetType: string;
        };
        RetentionSnapshotFileView: {
            contentType: string;
            /** Format: int64 */
            id: number;
            name: string;
            sha256: string;
            /** Format: int64 */
            sizeBytes: number;
        };
        RetentionSnapshotPreview: {
            /** Format: int64 */
            bytes: number;
            counts: components["schemas"]["RetentionSnapshotCount"][];
            /** Format: int32 */
            files: number;
            snapshots: boolean;
        };
        RetentionSnapshotView: {
            /** Format: date-time */
            capturedAt: string;
            /** Format: int32 */
            fieldCount: number;
            /** Format: int64 */
            fileBytes: number;
            /** Format: int32 */
            fileCount: number;
            /** Format: int64 */
            id: number;
            /** Format: int64 */
            memberId: number | null;
            restricted: boolean;
            /** Format: int64 */
            targetId: number;
            targetType: string;
            targetTypeLabel: string;
            /** @enum {string} */
            via: "DIRECT" | "MEMBER";
            /** Format: date-time */
            writtenAt: null | string;
        };
        RetentionVersionRequest: {
            /** Format: int64 */
            version: number;
        };
        ReviewAccount: {
            /** Format: date-time */
            createdAt: string;
            displayName: string;
            /** Format: date */
            expiresOn: null | string;
            /** Format: int64 */
            id: number;
            /** Format: date-time */
            lastLoginAt: null | string;
            /** Format: int32 */
            passkeyCount: number;
            /** Format: int64 */
            roleId: number;
            roleName: string;
            /** @enum {string} */
            status: "PENDING" | "ACTIVE" | "DISABLED";
            superAdmin: boolean;
            username: string;
        };
        ReviewActionCounts: {
            /** Format: int64 */
            ipBlocks: number;
            /** Format: int64 */
            roleChanges: number;
            /** Format: int64 */
            suspensions: number;
        };
        ReviewAlertView: {
            /** Format: int32 */
            count: number | null;
            /** Format: date */
            dueOn: null | string;
            kind: string;
            label: string;
            link: null | string;
            menu: null | string;
            message: string;
            reason: string;
        };
        ReviewRetentionChange: {
            after: null | string;
            before: null | string;
            /** Format: date-time */
            changedAt: string;
            setting: string;
        };
        ReviewRetentionView: {
            /** Format: int32 */
            accountReviewFloorYears: number;
            /** Format: int32 */
            accountReviewYears: number;
            /** Format: int32 */
            auditLogYears: number;
            /** Format: int32 */
            chosenYears: number;
            lastChange: components["schemas"]["ReviewRetentionChange"] | null;
            reason: null | string;
        };
        RoleRequest: {
            description?: null | string;
            name: string;
            permissions: string[];
            reason: string;
            /** Format: int64 */
            version?: number | null;
        };
        RoleView: {
            /** Format: int64 */
            accountCount: number;
            description: null | string;
            /** Format: int64 */
            id: number;
            name: string;
            orphanedPermissions: string[];
            permissions: string[];
            system: boolean;
            /** Format: int64 */
            version: number;
        };
        SafePurchase: {
            provider: string;
            registrationNumber: null | string;
            url: string;
        };
        SalesValues: {
            buyers: string;
            contact: null | string;
            escrow: null | string;
            kinds: string[];
            recurring: string;
        };
        SalesView: {
            guestBuyers: boolean;
            kinds: ("NONE" | "GOODS" | "DIGITAL" | "SERVICE")[];
            nonprofit: boolean;
            /** @enum {string} */
            recurring: "NONE" | "PRORATED_REFUND" | "PERIOD_END_OR_REFUND";
        };
        ScaleDutyRecord: {
            /** Format: date */
            checkedOn: string;
            /** @enum {string} */
            duty: "DAMAGE_GUARANTEE" | "CISO";
            /** Format: int64 */
            id: number;
            /** Format: date-time */
            recordedAt: string;
            recordedByName: string;
            recordedByRole: string;
            /** @enum {string} */
            status: "DONE" | "NOT_YET";
        };
        ScaleDutyRequest: {
            /** @enum {null|string} */
            duty?: "DAMAGE_GUARANTEE" | "CISO" | null;
            /** @enum {null|string} */
            status?: "DONE" | "NOT_YET" | null;
        };
        ScaleDutyView: {
            /** @enum {string} */
            duty: "DAMAGE_GUARANTEE" | "CISO";
            last: components["schemas"]["ScaleDutyRecord"] | null;
        };
        Scope: {
            /** Format: date */
            asOf: null | string;
            condition: {
                [key: string]: string;
            };
            conditionSummary: null | string;
            /** Format: int32 */
            countAtRecord: number | null;
            /** Format: int32 */
            countNow: number;
            description: null | string;
            /** Format: int64 */
            id: number;
            /** @enum {string} */
            method: "PICKED" | "GROUP" | "UNLISTED";
            sourceLocation: null | string;
            subjectRefs: string[];
            subjectType: null | string;
        };
        ScopeForm: {
            /** Format: int32 */
            approxCount: number | null;
            /** Format: date */
            asOf: null | string;
            condition: null | {
                [key: string]: string;
            };
            /** Format: int32 */
            confirmedCount: number | null;
            description: null | string;
            /** Format: int64 */
            id: number | null;
            /** @enum {null|string} */
            method: "PICKED" | "GROUP" | "UNLISTED" | null;
            sourceLocation: null | string;
            subjectRefs: string[] | null;
            subjectType: null | string;
        };
        ScopeRequest: {
            /** Format: int32 */
            approxCount?: number | null;
            /** Format: date */
            asOf?: null | string;
            condition?: null | {
                [key: string]: string;
            };
            /** Format: int32 */
            confirmedCount?: number | null;
            description?: null | string;
            /** Format: int64 */
            id?: number | null;
            /** @enum {null|string} */
            method?: "PICKED" | "GROUP" | "UNLISTED" | null;
            sourceLocation?: null | string;
            subjectRefs?: string[] | null;
            subjectType?: null | string;
        };
        SeriesItem: {
            /** Format: int64 */
            id: number;
            /** Format: date */
            providedOn: null | string;
        };
        SeriesView: {
            items: components["schemas"]["SeriesItem"][];
        };
        SessionView: {
            /** Format: date-time */
            idleExpiresAt: string;
            /** Format: int64 */
            idleTimeoutSeconds: number;
            /** Format: date-time */
            lastActivityAt: string;
            /** Format: date-time */
            loginAt: string;
            /** Format: date-time */
            maxExpiresAt: string;
            /** Format: int64 */
            maxLifetimeSeconds: number;
            /** Format: date-time */
            now: string;
            /** Format: date-time */
            reauthValidUntil: null | string;
            /** Format: int64 */
            reauthValiditySeconds: number;
        };
        SettingBasisItem: {
            article: string;
            href: string;
            law: string;
            summary: string;
        };
        SettingCell: {
            locale: null | string;
            stored: boolean;
            summary: null | string;
            /** Format: date-time */
            updatedAt: null | string;
            value: unknown;
            /** Format: int64 */
            version: number;
        };
        SettingFormItem: {
            basis: string[];
            help: null | string;
            id: string;
            inactive: null | string;
            title: string;
        };
        SettingFormRequest: {
            reason?: null | string;
            values: {
                [key: string]: unknown;
            };
            versions: {
                [key: string]: number;
            };
        };
        SettingGroupItem: {
            id: string;
            /** Format: int32 */
            order: number;
            title: string;
        };
        SettingItem: {
            basis: components["schemas"]["SettingBasisItem"] | null;
            defaultValue: unknown;
            form: components["schemas"]["SettingFormItem"] | null;
            format: string;
            group: components["schemas"]["SettingGroupItem"];
            help: null | string;
            key: string;
            label: string;
            localized: boolean;
            /** Format: int64 */
            max: number | null;
            /** Format: int64 */
            min: number | null;
            moreHelp: null | string;
            optionLabels: {
                [key: string]: string;
            };
            options: string[];
            permission: null | string;
            readOnly: boolean;
            required: boolean;
            requiresReason: boolean;
            requiresReauth: boolean;
            screen: null | string;
            superAdminOnly: boolean;
            unit: null | string;
            values: components["schemas"]["SettingCell"][];
        };
        SettingResetRequest: {
            locale?: null | string;
            reason?: null | string;
            /** Format: int64 */
            version?: number | null;
        };
        SettingUpdateRequest: {
            locale?: null | string;
            reason?: null | string;
            value?: unknown | null;
            /** Format: int64 */
            version?: number | null;
        };
        SetupOptionsResponse: {
            account: components["schemas"]["AccountView"];
            emailRequired: boolean;
            /** @enum {string} */
            kind: "INVITE" | "RESET" | "ADD_DEVICE" | "EMAIL_VERIFY" | "RECOVERY_CONFIRM";
            publicKey: {
                [key: string]: unknown;
            };
        };
        SetupRegisterResponse: {
            emailVerificationSent: boolean;
            recoveryCodes: string[];
        };
        SiteHolidayRequest: {
            /** Format: date */
            date: string;
            /** @enum {string} */
            kind: "PUBLIC" | "SUBSTITUTE" | "ELECTION" | "TEMPORARY" | "ORGANIZATION";
            name: string;
        };
        SlotView: {
            aspect: null | string;
            aspectMax: null | string;
            aspectMin: null | string;
            /** Format: int32 */
            displayWidth: number;
            format: string;
            /** Format: int32 */
            maxHeight: number | null;
            name: string;
            /** Format: int32 */
            recommendedWidth: number;
            rule: string;
            /** Format: int32 */
            storeHeight: number;
            /** Format: int32 */
            storeWidth: number;
            variants: number[];
        };
        StartRequest: {
            /** @enum {null|string} */
            kind?: "BREACH" | "POSSIBILITY" | "FOLLOW_UP" | "NOT_LEAKED" | null;
            /** @enum {null|string} */
            purpose?: "UPDATE" | "CORRECTION" | null;
            /** Format: int64 */
            version?: number | null;
        };
        SubjectView: {
            /** Format: date */
            date: null | string;
            /** Format: int64 */
            id: number;
            label: string;
            parent: null | string;
            ref: string;
            secondary: null | string;
            status: null | string;
            type: string;
        };
        SuperAdminOnlyRequest: {
            reason: string;
            superAdminOnly: boolean;
        };
        SystemInfo: {
            kaslVersion: null | string;
            noticesAvailable: boolean;
            releaseCommit: null | string;
            releaseTag: null | string;
            siteVersion: null | string;
        };
        TerminatedResponse: {
            /** Format: int32 */
            terminated: number;
        };
        TermsValues: {
            approvalRetention: null | string;
            /** @enum {string} */
            audience: "MEMBERS" | "GUESTS" | "BUYERS" | "BOTH";
            comments: boolean;
            dormantPurge: null | string;
            guestComments: boolean;
            sales: components["schemas"]["SalesValues"] | null;
            signupMode: null | string;
            siteName: null | string;
            under14: null | string;
            uploads: boolean;
        };
        TestSendRequest: {
            locale: string;
            variant: string;
            /** Format: int64 */
            version: number;
        };
        TextBlocks: {
            blocks: string[];
            locale: string;
            variant: string;
        };
        TextPreview: {
            contactWarnings: string[];
            /** Format: int64 */
            draftVersion: number;
            missing: string[];
            preview: components["schemas"]["MailPreview"];
        };
        TextPreviewRequest: {
            blocks?: null | {
                [key: string]: string;
            };
            locale: string;
            subject?: null | string;
            variant: string;
        };
        TextsRequest: {
            alsoOtherGroups?: string[] | null;
            blocks?: null | {
                [key: string]: string;
            };
            locale: string;
            subject?: null | string;
            variant: string;
            /** Format: int64 */
            version: number;
        };
        ThirdPartyNotices: {
            components: components["schemas"]["NoticeComponent"][];
            dataSources: components["schemas"]["NoticeDataSource"][];
            texts: components["schemas"]["NoticeText"][];
        };
        TokenRequest: {
            token: string;
        };
        TradeRecordDetailView: {
            address: null | string;
            bases: string[];
            /** Format: date */
            completedOn: string;
            email: null | string;
            /** Format: date */
            expiresOn: string;
            fields: components["schemas"]["TradeRecordFieldView"][];
            held: boolean;
            /** Format: int64 */
            id: number;
            kinds: string[];
            name: null | string;
            phone: null | string;
            reference: string;
            related: components["schemas"]["RelatedTradeRecordView"][];
            /** Format: date */
            separatedOn: string;
        };
        TradeRecordFieldView: {
            label: string;
            value: string;
        };
        TradeRecordSummaryView: {
            /** Format: date */
            completedOn: string;
            /** Format: date */
            expiresOn: string;
            /** Format: int64 */
            id: number;
            kinds: string[];
            name: null | string;
            reference: string;
        };
        TranslationDraftRequest: {
            aiTranslated?: boolean | null;
            body?: components["schemas"]["BodyRequest"] | null;
            locale: string;
            title?: null | string;
        };
        TrashPurgeRequest: {
            reason?: null | string;
        };
        TrashRestoreRequest: {
            slug?: null | string;
        };
        TrashedItem: {
            /** Format: date-time */
            deletedAt: string;
            /** Format: int64 */
            deletedBy: number | null;
            deletedByName: null | string;
            /** Format: int64 */
            id: number;
            locale: null | string;
            publishable: boolean;
            /** Format: date-time */
            purgeAt: string;
            /** @enum {string} */
            purgeCheck: "FREE" | "REASON_REQUIRED";
            /** Format: date-time */
            purgeHeldAt: null | string;
            title: string;
            type: string;
            typeLabel: string;
        };
        TrashedType: {
            /** Format: int64 */
            count: number;
            type: string;
            typeLabel: string;
        };
        UnassignedMenu: {
            /** @enum {string} */
            group: "CONTENT" | "ENGAGEMENT" | "PRIVACY" | "SECURITY" | "SETTINGS";
            key: string;
            label: string;
            personalData: boolean;
        };
        UnlistedCheckRecord: {
            /** Format: date-time */
            checkedAt: string;
            checkedByName: string;
            included: boolean;
            /** Format: int64 */
            provisionId: number;
            recipientOrg: string;
        };
        UnlistedCheckRequest: {
            included?: boolean | null;
            /** Format: int64 */
            provisionId: number;
        };
        UnlistedItem: {
            check: components["schemas"]["UnlistedCheckRecord"] | null;
            provision: components["schemas"]["ProvisionItem"];
            /** Format: int64 */
            provisionId: number;
            sources: components["schemas"]["UnlistedSource"][];
            /** @enum {string} */
            useType: "PURPOSE_OUT_USE" | "THIRD_PARTY";
        };
        UnlistedSource: {
            description: string;
            sourceLocation: string;
        };
        UpdateRequest: {
            displayName: string;
            email?: null | string;
            /** Format: date */
            expiresOn?: null | string;
            reason: string;
            /** Format: int64 */
            version: number;
        };
        UploadedDocument: {
            fileId: string;
            name: string;
            /** Format: int64 */
            sizeBytes: number;
        };
        UploadedImage: {
            fileId: string;
            /** Format: int32 */
            height: number;
            name: string;
            /** Format: date-time */
            previewExpiresAt: string;
            previewUrl: string;
            /** Format: int64 */
            sizeBytes: number;
            small: boolean;
            /** Format: int32 */
            width: number;
        };
        UsageNoticeChannelView: {
            key: string;
            label: string;
            path: string;
        };
        UsageNoticeForm: {
            answers: components["schemas"]["UsageNoticeTargetAnswer"][];
            channels: components["schemas"]["UsageNoticeChannelView"][];
            /** Format: int64 */
            countedTotal: number;
            counts: components["schemas"]["KindCount"][];
            /** @enum {null|string} */
            currentTarget: "TARGET" | "NOT_TARGET" | null;
            internalPlanOmitted: boolean;
            /** @enum {null|string} */
            lastTarget: "TARGET" | "NOT_TARGET" | null;
            /** Format: int32 */
            year: number;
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
        UsageNoticeRequest: {
            /** @enum {null|string} */
            method?: "WRITTEN" | "EMAIL" | "PHONE" | "SMS" | "POPUP" | "OTHER" | null;
            /** Format: date */
            noticedOn?: null | string;
            /** Format: int32 */
            recipientCount: number;
            summary: string;
        };
        UsageNoticeTargetAnswer: {
            /** Format: int64 */
            countedTotal: number;
            /** Format: int32 */
            forYear: number;
            /** Format: int64 */
            id: number;
            /** Format: date-time */
            recordedAt: string;
            recordedByName: string;
            recordedByRole: string;
            /** @enum {string} */
            target: "TARGET" | "NOT_TARGET";
        };
        UsageNoticeTargetRequest: {
            /** Format: int32 */
            forYear: number;
            /** @enum {null|string} */
            target?: "TARGET" | "NOT_TARGET" | null;
        };
        Variant: {
            url: string;
            /** Format: int32 */
            width: number;
        };
        VerificationRequest: {
            /** @enum {string} */
            channel: "PHONE" | "TEXT_MESSAGE" | "EMAIL" | "LETTER" | "VISIT" | "OTHER";
            method: string;
            /** Format: date */
            requestedOn: string;
        };
        VerificationRequestEntry: {
            /** @enum {null|string} */
            channel: "PHONE" | "TEXT_MESSAGE" | "EMAIL" | "LETTER" | "VISIT" | "OTHER" | null;
            method: null | string;
            /** Format: date */
            requestedOn: null | string;
        };
        VideoProviderView: {
            id: string;
            label: string;
            urlPatterns: string[];
        };
        WeeklyCountView: {
            /** Format: int64 */
            count: number;
            key: string;
            label: string;
            link: string;
        };
        WeeklyCountsView: {
            items: components["schemas"]["WeeklyCountView"][];
            /** Format: date-time */
            since: string;
        };
        WithdrawnContentView: {
            erasable: boolean;
            erased: boolean;
            /** Format: int64 */
            id: number;
            label: string;
            publicPath: null | string;
            /** @enum {string} */
            retention: "FREE" | "REASON_REQUIRED";
            title: string;
            type: string;
            /** Format: date-time */
            writtenAt: string;
        };
        WithdrawnTypeView: {
            label: string;
            type: string;
        };
        WorkDay: {
            /** @enum {string} */
            day: "MONDAY" | "TUESDAY" | "WEDNESDAY" | "THURSDAY" | "FRIDAY" | "SATURDAY" | "SUNDAY";
            end: string;
            start: string;
        };
        WorkDayView: {
            /** @enum {string} */
            day: "MONDAY" | "TUESDAY" | "WEDNESDAY" | "THURSDAY" | "FRIDAY" | "SATURDAY" | "SUNDAY";
            end: string;
            start: string;
        };
        WorkHoursExemptionRequest: {
            /** Format: int64 */
            adminId: number;
            reason: string;
        };
        WorkHoursPage: {
            candidates: components["schemas"]["ExemptionCandidate"][];
            current: components["schemas"]["WorkHoursVersion"];
            exemptions: components["schemas"]["ExemptionView"][];
            /** Format: date */
            lastEffectiveOn: string;
            /** Format: date */
            today: string;
            versions: components["schemas"]["WorkHoursVersion"][];
        };
        WorkHoursRequest: {
            days: components["schemas"]["WorkDay"][];
            /** Format: date */
            effectiveOn: string;
            enabled: boolean;
            holidaysOff: boolean;
            reason?: null | string;
        };
        WorkHoursStatus: {
            changedInPeriod: boolean;
            days: components["schemas"]["WorkDayView"][];
            disabledInPeriod: boolean;
            enabled: boolean;
            /** Format: int32 */
            exemptedAccounts: number;
            holidaysOff: boolean;
            reason: null | string;
        };
        WorkHoursVersion: {
            /** Format: date-time */
            createdAt: string;
            createdByName: null | string;
            current: boolean;
            days: components["schemas"]["WorkDayView"][];
            /** Format: date-time */
            effectiveFrom: string;
            enabled: boolean;
            holidaysOff: boolean;
            /** Format: int64 */
            id: number;
            reason: null | string;
            removable: boolean;
            /** @enum {string} */
            source: "CONFIG" | "ADMIN";
        };
    };
    responses: never;
    parameters: never;
    requestBodies: never;
    headers: never;
    pathItems: never;
}
export type $defs = Record<string, never>;
export interface operations {
    list_10: {
        parameters: {
            query?: {
                kind?: "ALLOW_ONLY" | "ALLOW_EXCEPTION" | "BLOCK" | null;
                includeExpired?: boolean;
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
                    "application/json": components["schemas"]["PageResponseIpRuleView"];
                };
            };
        };
    };
    add_1: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["IpRuleRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["IpRuleView"];
                };
            };
        };
    };
    check_1: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["IpAccessCheckRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["IpAccessCheckView"];
                };
            };
        };
    };
    setDomesticOnly: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["DomesticOnlyRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["IpAccessStatusView"];
                };
            };
        };
    };
    status_1: {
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
                    "application/json": components["schemas"]["IpAccessStatusView"];
                };
            };
        };
    };
    remove_2: {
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
                "application/json": components["schemas"]["IpRuleRemoveRequest"];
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
    accessibilityMark: {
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
                    "application/json": components["schemas"]["AccessibilityMarkState"];
                };
            };
        };
    };
    saveAccessibilityMark: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["AccessibilityMarkRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AccessibilityMark"];
                };
            };
        };
    };
    deleteAccessibilityMark: {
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
    list_9: {
        parameters: {
            query?: {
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
                    "application/json": components["schemas"]["PageResponseAdminAccount"];
                };
            };
        };
    };
    create_3: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CreateRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AdminAccount"];
                };
            };
        };
    };
    activeSuperAdminCount: {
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
                    "application/json": components["schemas"]["CountResponse"];
                };
            };
        };
    };
    get_9: {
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
                    "application/json": components["schemas"]["AdminAccount"];
                };
            };
        };
    };
    update_10: {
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
                "application/json": components["schemas"]["UpdateRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AdminAccount"];
                };
            };
        };
    };
    changeExpiry: {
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
                "application/json": components["schemas"]["ExpiryRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AdminAccount"];
                };
            };
        };
    };
    resendInvite: {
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
                "application/json": components["schemas"]["ReasonRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AdminAccount"];
                };
            };
        };
    };
    revokeLinks: {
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
                "application/json": components["schemas"]["ReasonRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CountResponse"];
                };
            };
        };
    };
    issueResetLink: {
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
                "application/json": components["schemas"]["ReasonRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AdminAccount"];
                };
            };
        };
    };
    resume_2: {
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
                "application/json": components["schemas"]["ReasonRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AdminAccount"];
                };
            };
        };
    };
    changeRole: {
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
                "application/json": components["schemas"]["AccountRoleRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AdminAccount"];
                };
            };
        };
    };
    terminateSessions: {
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
                "application/json": components["schemas"]["ReasonRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CountResponse"];
                };
            };
        };
    };
    suspend_1: {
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
                "application/json": components["schemas"]["ReasonRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AdminAccount"];
                };
            };
        };
    };
    adminTheme: {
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
                    "application/json": components["schemas"]["AdminThemeState"];
                };
            };
        };
    };
    check: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ColorRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["Palette"];
                };
            };
        };
    };
    changeColor: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ColorRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AdminThemeState"];
                };
            };
        };
    };
    resetColor: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: {
            content: {
                "application/json": components["schemas"]["ResetRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AdminThemeState"];
                };
            };
        };
    };
    saveLogo: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["LogoRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AdminThemeState"];
                };
            };
        };
    };
    removeLogo: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: {
            content: {
                "application/json": components["schemas"]["LogoRemoveRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AdminThemeState"];
                };
            };
        };
    };
    explanations: {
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
                    "application/json": components["schemas"]["ExplanationRequestView"][];
                };
            };
        };
    };
    explain: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                requestId: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["AuditNoteRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AuditCheckEntry"];
                };
            };
        };
    };
    list_16: {
        parameters: {
            query?: {
                from?: null | string;
                to?: null | string;
                actorType?: "ADMIN" | "MEMBER" | "SYSTEM" | null;
                actorId?: number | null;
                channel?: "UI" | "AI_ASSISTANT" | "SYSTEM" | null;
                action?: string[] | null;
                targetType?: null | string;
                targetId?: null | string;
                subjectRef?: null | string;
                ip?: null | string;
                q?: null | string;
                actor?: null | string;
                target?: null | string;
                subject?: null | string;
                offHours?: boolean | null;
                checked?: boolean | null;
                verdict?: "LEGITIMATE" | "MISTAKE" | "IMPROPER" | "INVESTIGATING" | null;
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
                    "application/json": components["schemas"]["PageResponseAuditLogItem"];
                };
            };
        };
    };
    admins: {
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
                    "application/json": components["schemas"]["AuditAdminOption"][];
                };
            };
        };
    };
    filterOptions: {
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
                    "application/json": components["schemas"]["AuditFilterOptions"];
                };
            };
        };
    };
    seals: {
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
                    "application/json": components["schemas"]["AuditSealList"];
                };
            };
        };
    };
    verifyAllStatus: {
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
                    "application/json": components["schemas"]["AuditSealCheckStatus"];
                };
            };
        };
    };
    startVerifyAll: {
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
                    "application/json": components["schemas"]["AuditSealCheckStatus"];
                };
            };
        };
    };
    verify: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                seq: number;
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
                    "application/json": components["schemas"]["AuditSealVerification"];
                };
            };
        };
    };
    targetSearchTypes: {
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
    searchTargets_1: {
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
                    "application/json": components["schemas"]["PageResponseAuditTargetOption"];
                };
            };
        };
    };
    target_1: {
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
                    "application/json": components["schemas"]["AuditTargetOption"];
                };
            };
        };
    };
    history: {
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
                    "application/json": components["schemas"]["AuditCheckHistory"];
                };
            };
        };
    };
    record_2: {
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
                "application/json": components["schemas"]["AuditCheckRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AuditCheckEntry"];
                };
            };
        };
    };
    requestExplanation: {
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
                "application/json": components["schemas"]["AuditNoteRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AuditCheckEntry"];
                };
            };
        };
    };
    verifyEmail: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["TokenRequest"];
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
    keepalive: {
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
                    "application/json": components["schemas"]["SessionView"];
                };
            };
        };
    };
    loginOptions: {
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
                    "application/json": components["schemas"]["PasskeyOptions"];
                };
            };
        };
    };
    loginVerify: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CredentialRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["Me"];
                };
            };
        };
    };
    logout: {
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
    me: {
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
                    "application/json": components["schemas"]["Me"];
                };
            };
        };
    };
    reauthOptions: {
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
                    "application/json": components["schemas"]["PasskeyOptions"];
                };
            };
        };
    };
    reauthVerify: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CredentialRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SessionView"];
                };
            };
        };
    };
    confirm_1: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["TokenRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RecoverySessionResponse"];
                };
            };
        };
    };
    extend_1: {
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
                    "application/json": components["schemas"]["RecoveryExtension"];
                };
            };
        };
    };
    options_2: {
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
                    "application/json": components["schemas"]["SetupOptionsResponse"];
                };
            };
        };
    };
    register_4: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["RecoveryRegisterRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RecoveryRegisterResponse"];
                };
            };
        };
    };
    request: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["RecoveryRequest"];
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
    businessInfo: {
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
                    "application/json": components["schemas"]["BusinessInfoView"];
                };
            };
        };
    };
    saveBusinessInfo: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["BusinessInfoUpdateRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["BusinessInfoView"];
                };
            };
        };
    };
    view_1: {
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
                    "application/json": components["schemas"]["ContentLocalesView"];
                };
            };
        };
    };
    blockedSchedules: {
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
                    "application/json": components["schemas"]["BlockedScheduleView"][];
                };
            };
        };
    };
    imageSlotChanges: {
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
                    "application/json": components["schemas"]["ImageSlotChange"][];
                };
            };
        };
    };
    checklist: {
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
                    "application/json": components["schemas"]["LaunchChecklistView"];
                };
            };
        };
    };
    menuAlerts: {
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
                    "application/json": components["schemas"]["ReviewAlertView"][];
                };
            };
        };
    };
    operatorTasks: {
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
                    "application/json": components["schemas"]["OperatorTaskView"][];
                };
            };
        };
    };
    recentActivity: {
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
                    "application/json": components["schemas"]["RecentActivity"][];
                };
            };
        };
    };
    reviewAlerts: {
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
                    "application/json": components["schemas"]["ReviewAlertView"][];
                };
            };
        };
    };
    unassignedMenus: {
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
                    "application/json": components["schemas"]["UnassignedMenu"][];
                };
            };
        };
    };
    weeklyCounts: {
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
                    "application/json": components["schemas"]["WeeklyCountsView"];
                };
            };
        };
    };
    describe: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["DescribeRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["DescribeView"];
                };
            };
        };
    };
    groupPreview: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["GroupPreviewRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["GroupPreview"];
                };
            };
        };
    };
    kinds_1: {
        parameters: {
            query?: {
                context?: null | string;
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
                    "application/json": components["schemas"]["KindsView"];
                };
            };
        };
    };
    search_1: {
        parameters: {
            query?: {
                context?: null | string;
                type?: null | string;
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
                    "application/json": components["schemas"]["PageResponseSubjectView"];
                };
            };
        };
    };
    options_1: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["TokenRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SetupOptionsResponse"];
                };
            };
        };
    };
    register_3: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["DeviceRegisterRequest"];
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
    documentRules: {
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
                    "application/json": components["schemas"]["DocumentRulesView"];
                };
            };
        };
    };
    videoProviders: {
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
                    "application/json": components["schemas"]["VideoProviderView"][];
                };
            };
        };
    };
    exposureOverview: {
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
                    "application/json": components["schemas"]["ExposureOverview"];
                };
            };
        };
    };
    exposureAllowedValues: {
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
                    "application/json": components["schemas"]["ExposureAllowedValue"][];
                };
            };
        };
    };
    addExposureAllowedValue: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ExposureAllowedValueRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ExposureAllowedValue"];
                };
            };
        };
    };
    removeExposureAllowedValue: {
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
    exposureFindings: {
        parameters: {
            query?: {
                status?: null | string;
                grade?: "CERTAIN" | "SUSPECT" | null;
                kind?: "RESIDENT_NUMBER" | "FOREIGNER_NUMBER" | "PASSPORT_NUMBER" | "DRIVER_LICENSE" | "CARD_NUMBER" | "ACCOUNT_NUMBER" | "PHONE" | "EMAIL" | null;
                hideDeadline?: "SOON" | "OVERDUE" | null;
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
                    "application/json": components["schemas"]["PageResponseExposureFindingView"];
                };
            };
        };
    };
    exposureContent: {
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
                    "application/json": components["schemas"]["ExposureContentView"];
                };
            };
        };
    };
    deleteExposure: {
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
                "application/json": components["schemas"]["ExposureDeleteRequest"];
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
    dismissExposure: {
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
                "application/json": components["schemas"]["ExposureDismissRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ExposureFindingView"];
                };
            };
        };
    };
    hideExposure: {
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
                "application/json": components["schemas"]["ExposureVersionRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ExposureFindingView"];
                };
            };
        };
    };
    keepHiddenExposure: {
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
                "application/json": components["schemas"]["ExposureVersionRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ExposureFindingView"];
                };
            };
        };
    };
    unhideExposure: {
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
                "application/json": components["schemas"]["ExposureVersionRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ExposureUnhideView"];
                };
            };
        };
    };
    uploadDocument: {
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
                    ownerType?: null | string;
                    role?: null | string;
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
                    "application/json": components["schemas"]["UploadedDocument"];
                };
            };
        };
    };
    uploadImage: {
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
                    "application/json": components["schemas"]["UploadedImage"];
                };
            };
        };
    };
    copy: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ImageCopyRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ImageCopiesView"];
                };
            };
        };
    };
    get_12: {
        parameters: {
            query?: {
                ownerType?: null | string;
                ownerId?: number | null;
            };
            header?: never;
            path: {
                id: string;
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
                    "application/json": components["schemas"]["FileView"];
                };
            };
        };
    };
    delete_4: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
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
    previewUrl: {
        parameters: {
            query?: {
                width?: number | null;
            };
            header?: never;
            path: {
                id: string;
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
                    "application/json": components["schemas"]["PreviewUrl"];
                };
            };
        };
    };
    forms_1: {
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
                    "application/json": components["schemas"]["FormSummary"][];
                };
            };
        };
    };
    list_15: {
        parameters: {
            query?: {
                status?: "RECEIVED" | "IN_PROGRESS" | "ANSWERED" | "CLOSED" | null;
                page?: number;
                size?: number;
            };
            header?: never;
            path: {
                key: string;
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
                    "application/json": components["schemas"]["PageResponseFormSubmissionSummary"];
                };
            };
        };
    };
    get_11: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                key: string;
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
                    "application/json": components["schemas"]["FormSubmissionDetail"];
                };
            };
        };
    };
    purge: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                key: string;
                id: number;
            };
            cookie?: never;
        };
        requestBody?: {
            content: {
                "application/json": components["schemas"]["FormPurgeRequest"];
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
    hideListTitle: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                key: string;
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["FormListTitleHiddenRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["FormSubmissionDetail"];
                };
            };
        };
    };
    reply: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                key: string;
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["FormReplyRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["FormSubmissionDetail"];
                };
            };
        };
    };
    changeStatus: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                key: string;
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["FormStatusRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["FormSubmissionDetail"];
                };
            };
        };
    };
    requested: {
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
                    "application/json": components["schemas"]["RequestedPost"][];
                };
            };
        };
    };
    slots: {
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
                    "application/json": components["schemas"]["ImageSlotsView"];
                };
            };
        };
    };
    list_8: {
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
                    "application/json": components["schemas"]["PageResponseIntrusionIncidentView"];
                };
            };
        };
    };
    open_1: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["IntrusionOpenRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["IntrusionIncidentView"];
                };
            };
        };
    };
    profile_5: {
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
                    "application/json": components["schemas"]["IntrusionProfile"];
                };
            };
        };
    };
    get_8: {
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
                    "application/json": components["schemas"]["IntrusionIncidentView"];
                };
            };
        };
    };
    update_9: {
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
                "application/json": components["schemas"]["IntrusionUpdateRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["IntrusionIncidentView"];
                };
            };
        };
    };
    close_1: {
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
                "application/json": components["schemas"]["IntrusionVersionRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["IntrusionIncidentView"];
                };
            };
        };
    };
    link: {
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
                "application/json": components["schemas"]["IntrusionLinkRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["IntrusionIncidentView"];
                };
            };
        };
    };
    reopen_1: {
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
                "application/json": components["schemas"]["IntrusionVersionRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["IntrusionIncidentView"];
                };
            };
        };
    };
    defer_1: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                code: string;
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
                    "application/json": components["schemas"]["LaunchChecklistView"];
                };
            };
        };
    };
    resume_1: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                code: string;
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
                    "application/json": components["schemas"]["LaunchChecklistView"];
                };
            };
        };
    };
    get_10: {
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
                    "application/json": components["schemas"]["LegalProfileView"];
                };
            };
        };
    };
    notices_1: {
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
                    "application/json": components["schemas"]["LegalNotices"];
                };
            };
        };
    };
    scaleDuties: {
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
                    "application/json": components["schemas"]["ScaleDutyView"][];
                };
            };
        };
    };
    saveScaleDuty: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ScaleDutyRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ScaleDutyRecord"];
                };
            };
        };
    };
    maintenanceSchedule: {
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
                    "application/json": components["schemas"]["MaintenanceScheduleState"];
                };
            };
        };
    };
    saveMaintenanceSchedule: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["MaintenanceScheduleRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["MaintenanceSchedule"];
                };
            };
        };
    };
    deleteMaintenanceSchedule: {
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
    deviceLink: {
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
                    "application/json": components["schemas"]["DeviceLink"];
                };
            };
        };
    };
    changeEmail: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["EmailRequest"];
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
    loginHistory: {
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
                    "application/json": components["schemas"]["PageResponseLoginRecord"];
                };
            };
        };
    };
    list_14: {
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
                    "application/json": components["schemas"]["AdminPasskey"][];
                };
            };
        };
    };
    addOptions: {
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
                    "application/json": components["schemas"]["PasskeyOptions"];
                };
            };
        };
    };
    addRegister: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["AddRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AdminPasskey"];
                };
            };
        };
    };
    delete_3: {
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
    rename: {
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
                "application/json": components["schemas"]["RenameRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AdminPasskey"];
                };
            };
        };
    };
    resume: {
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
                    "application/json": components["schemas"]["AdminPasskey"];
                };
            };
        };
    };
    suspend: {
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
                    "application/json": components["schemas"]["AdminPasskey"];
                };
            };
        };
    };
    recoveryCodeStatus: {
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
                    "application/json": components["schemas"]["RecoveryCodeStatus"];
                };
            };
        };
    };
    regenerateRecoveryCodes: {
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
                    "application/json": components["schemas"]["RecoveryCodesResponse"];
                };
            };
        };
    };
    terminateOtherSessions: {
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
                    "application/json": components["schemas"]["TerminatedResponse"];
                };
            };
        };
    };
    get_7: {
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
                    "application/json": components["schemas"]["PolicyContactsView"];
                };
            };
        };
    };
    update_8: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PolicyContactsUpdateRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PolicyContactsView"];
                };
            };
        };
    };
    list_7: {
        parameters: {
            query: {
                kind: "PRIVACY_POLICY" | "INTERNAL_PLAN" | "CHILD_PRIVACY" | "TERMS";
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
                    "application/json": components["schemas"]["PageResponsePolicyDocumentSummary"];
                };
            };
        };
    };
    create_2: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PolicyDraftRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PolicyDocumentDetail"];
                };
            };
        };
    };
    confirmChildPrivacyChecked: {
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
                    "application/json": components["schemas"]["PolicyKindsView"];
                };
            };
        };
    };
    currentInternalPlan: {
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
                    "application/json": components["schemas"]["InternalPlanCurrent"];
                };
            };
        };
    };
    current: {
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
                    "application/json": components["schemas"]["InternalPlanOmissionView"];
                };
            };
        };
    };
    record: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["InternalPlanOmissionRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["InternalPlanOmissionView"];
                };
            };
        };
    };
    cancel: {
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
                    "application/json": components["schemas"]["InternalPlanOmissionView"];
                };
            };
        };
    };
    markInternalPlanRead: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                version: number;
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
    kinds: {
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
                    "application/json": components["schemas"]["PolicyKindsView"];
                };
            };
        };
    };
    get_6: {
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
                    "application/json": components["schemas"]["PolicyDocumentDetail"];
                };
            };
        };
    };
    update_7: {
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
                "application/json": components["schemas"]["PolicyUpdateRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PolicyDocumentDetail"];
                };
            };
        };
    };
    delete_2: {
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
    cancelSchedule: {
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
                    "application/json": components["schemas"]["PolicyDocumentDetail"];
                };
            };
        };
    };
    compare: {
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
                    "application/json": components["schemas"]["PolicyComparison"];
                };
            };
        };
    };
    compose: {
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
                "application/json": components["schemas"]["PolicyComposeRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PolicyDocumentDetail"];
                };
            };
        };
    };
    enforce: {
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
                "application/json": components["schemas"]["PolicyEnforceRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PolicyDocumentDetail"];
                };
            };
        };
    };
    enforcement: {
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
                    "application/json": components["schemas"]["PolicyEnforcementView"];
                };
            };
        };
    };
    processorRename: {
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
                    "application/json": components["schemas"]["PolicyRenameView"];
                };
            };
        };
    };
    sections: {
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
                    "application/json": components["schemas"]["PolicySectionsView"];
                };
            };
        };
    };
    regenerateSection: {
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
                "application/json": components["schemas"]["PolicySectionRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PolicyDocumentDetail"];
                };
            };
        };
    };
    removeSection: {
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
                "application/json": components["schemas"]["PolicySectionRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PolicyDocumentDetail"];
                };
            };
        };
    };
    get_5: {
        parameters: {
            query: {
                kind: "PRIVACY_POLICY" | "INTERNAL_PLAN" | "CHILD_PRIVACY" | "TERMS";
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
                    "application/json": components["schemas"]["PolicyQuestionsView"];
                };
            };
        };
    };
    update_6: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PolicyAnswersUpdateRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PolicyQuestionsView"];
                };
            };
        };
    };
    missing: {
        parameters: {
            query: {
                kind: "PRIVACY_POLICY" | "INTERNAL_PLAN" | "CHILD_PRIVACY" | "TERMS";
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
                    "application/json": components["schemas"]["PolicyMissingItems"];
                };
            };
        };
    };
    preview_3: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PolicyPreviewRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PolicyPreviewView"];
                };
            };
        };
    };
    list_6: {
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
                    "application/json": components["schemas"]["PopupZoneItemView"][];
                };
            };
        };
    };
    create_1: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PopupZoneItemRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PopupZoneItemView"];
                };
            };
        };
    };
    reorder: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PopupZoneOrderRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PopupZoneItemView"][];
                };
            };
        };
    };
    placements: {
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
                    "application/json": ("TOP" | "LEFT" | "RIGHT" | "CONTENT")[];
                };
            };
        };
    };
    get_4: {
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
                    "application/json": components["schemas"]["PopupZoneItemView"];
                };
            };
        };
    };
    update_5: {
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
                "application/json": components["schemas"]["PopupZoneItemRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PopupZoneItemView"];
                };
            };
        };
    };
    delete_1: {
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
    list_5: {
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
                    "application/json": components["schemas"]["PageResponsePrivacyIncident"];
                };
            };
        };
    };
    open: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["IncidentRequest"];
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
    channels: {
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
                    "application/json": components["schemas"]["ChannelView"][];
                };
            };
        };
    };
    forms: {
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
                    "application/json": components["schemas"]["FormChoice"][];
                };
            };
        };
    };
    profile_4: {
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
                    "application/json": components["schemas"]["IncidentProfile"];
                };
            };
        };
    };
    get_3: {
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
                    "application/json": components["schemas"]["PrivacyIncident"];
                };
            };
        };
    };
    update_4: {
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
                "application/json": components["schemas"]["IncidentRequest"];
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
    close: {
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
                "application/json": components["schemas"]["CloseRequest"];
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
    send: {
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
                "application/json": components["schemas"]["FormNoticeRequest"];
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
    preview_2: {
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
                "application/json": components["schemas"]["FormNoticeTargetRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["FormNoticePreview"];
                };
            };
        };
    };
    view: {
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
                    "application/json": components["schemas"]["IncidentNoticeDraftView"];
                };
            };
        };
    };
    saveAnswers: {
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
                "application/json": components["schemas"]["AnswersRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["IncidentNoticeDraftView"];
                };
            };
        };
    };
    buildPosting: {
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
                "application/json": components["schemas"]["PostingRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["IncidentNoticeDraftView"];
                };
            };
        };
    };
    preview_1: {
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
                "application/json": components["schemas"]["TextPreviewRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["TextPreview"];
                };
            };
        };
    };
    regenerate: {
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
                "application/json": components["schemas"]["RegenerateRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["IncidentNoticeDraftView"];
                };
            };
        };
    };
    start: {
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
                "application/json": components["schemas"]["StartRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["IncidentNoticeDraftView"];
                };
            };
        };
    };
    testSend: {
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
                "application/json": components["schemas"]["TestSendRequest"];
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
    saveTexts: {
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
                "application/json": components["schemas"]["TextsRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["IncidentNoticeDraftView"];
                };
            };
        };
    };
    recordNotice: {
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
                "application/json": components["schemas"]["ManualNoticeRequest"];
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
    failedRecipients: {
        parameters: {
            query?: {
                page?: number;
                size?: number;
            };
            header?: never;
            path: {
                id: number;
                noticeId: number;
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
                    "application/json": components["schemas"]["FailedRecipients"];
                };
            };
        };
    };
    reopen: {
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
                "application/json": components["schemas"]["ReopenRequest"];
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
    list_4: {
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
                    "application/json": components["schemas"]["PageResponsePrivacyProvision"];
                };
            };
        };
    };
    record_1: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ProvisionRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PrivacyProvision"];
                };
            };
        };
    };
    export_1: {
        parameters: {
            query?: {
                from?: null | string;
                to?: null | string;
                reason?: null | string;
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
    noticeReview: {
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
                    "application/json": components["schemas"]["NoticeReview"];
                };
            };
        };
    };
    profile_3: {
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
                    "application/json": components["schemas"]["ProvisionProfile"];
                };
            };
        };
    };
    recipients: {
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
                    "application/json": components["schemas"]["ProvisionRecipient"][];
                };
            };
        };
    };
    registerRecipient: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["RecipientRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ProvisionRecipient"];
                };
            };
        };
    };
    recipient: {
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
                    "application/json": components["schemas"]["ProvisionRecipient"];
                };
            };
        };
    };
    updateRecipient: {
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
                "application/json": components["schemas"]["RecipientRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ProvisionRecipient"];
                };
            };
        };
    };
    endRecipient: {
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
                "application/json": components["schemas"]["RecipientEndRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ProvisionRecipient"];
                };
            };
        };
    };
    get_2: {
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
                    "application/json": components["schemas"]["PrivacyProvision"];
                };
            };
        };
    };
    update_3: {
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
                "application/json": components["schemas"]["ProvisionRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PrivacyProvision"];
                };
            };
        };
    };
    next: {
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
                    "application/json": components["schemas"]["ProvisionRequest"];
                };
            };
        };
    };
    rebuild: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
                scopeId: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["RebuildRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PrivacyProvision"];
                };
            };
        };
    };
    series: {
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
                    "application/json": components["schemas"]["SeriesView"];
                };
            };
        };
    };
    list_3: {
        parameters: {
            query?: {
                state?: null | string;
                subject?: null | string;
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
                    "application/json": components["schemas"]["PageResponsePrivacyRequestSummary"];
                };
            };
        };
    };
    register_2: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PrivacyRequestEntryRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PrivacyRequestDetail"];
                };
            };
        };
    };
    profile_2: {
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
                    "application/json": components["schemas"]["PrivacyRequestProfile"];
                };
            };
        };
    };
    withdrawnContent: {
        parameters: {
            query?: {
                type?: null | string;
                id?: number | null;
                address?: null | string;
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
                    "application/json": components["schemas"]["WithdrawnContentView"];
                };
            };
        };
    };
    get_1: {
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
                    "application/json": components["schemas"]["PrivacyRequestDetail"];
                };
            };
        };
    };
    update_2: {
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
                "application/json": components["schemas"]["PrivacyRequestEntryRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PrivacyRequestDetail"];
                };
            };
        };
    };
    closeUnverified: {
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
                "application/json": components["schemas"]["PrivacyUnverifiedRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PrivacyRequestDetail"];
                };
            };
        };
    };
    decide: {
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
                "application/json": components["schemas"]["PrivacyDecisionRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PrivacyRequestDetail"];
                };
            };
        };
    };
    defer: {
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
                "application/json": components["schemas"]["PrivacyDeferRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PrivacyRequestDetail"];
                };
            };
        };
    };
    dismiss: {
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
                "application/json": components["schemas"]["PrivacyDismissRequest"];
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
    notice_1: {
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
                "application/json": components["schemas"]["PrivacyNoticeRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PrivacyRequestDetail"];
                };
            };
        };
    };
    provisions: {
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
                    "application/json": components["schemas"]["AccessProvisionsView"];
                };
            };
        };
    };
    list_2: {
        parameters: {
            query?: {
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
                    "application/json": components["schemas"]["PageResponseRedirectRuleView"];
                };
            };
        };
    };
    add: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["RedirectRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RedirectRuleView"];
                };
            };
        };
    };
    remove_1: {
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
    list_1: {
        parameters: {
            query?: {
                includeEnded?: boolean;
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
                    "application/json": components["schemas"]["PageResponseRetentionHoldView"];
                };
            };
        };
    };
    register_1: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["RetentionHoldRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RetentionHoldView"];
                };
            };
        };
    };
    accessResponseNotice: {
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
                    "application/json": components["schemas"]["AccessResponseNoticeView"];
                };
            };
        };
    };
    updateAccessResponseNotice: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["AccessResponseNoticeRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AccessResponseNoticeView"];
                };
            };
        };
    };
    preview: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["RetentionHoldRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RetentionSnapshotPreview"];
                };
            };
        };
    };
    profile_1: {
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
                    "application/json": components["schemas"]["RetentionProfileView"];
                };
            };
        };
    };
    searchTargets: {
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
                    "application/json": components["schemas"]["PageResponseRetentionHoldCandidateView"];
                };
            };
        };
    };
    target: {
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
                    "application/json": components["schemas"]["RetentionHoldCandidateView"];
                };
            };
        };
    };
    types_2: {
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
                    "application/json": components["schemas"]["RetentionHoldTypeView"][];
                };
            };
        };
    };
    retentionHold: {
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
                    "application/json": components["schemas"]["RetentionHoldView"];
                };
            };
        };
    };
    accessRequest: {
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
                "application/json": components["schemas"]["RetentionAccessRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RetentionHoldView"];
                };
            };
        };
    };
    agencyNotice: {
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
                "application/json": components["schemas"]["RetentionAgencyNoticeRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RetentionHoldView"];
                };
            };
        };
    };
    extend: {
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
                "application/json": components["schemas"]["RetentionHoldExtendRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RetentionHoldView"];
                };
            };
        };
    };
    notice: {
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
                "application/json": components["schemas"]["RetentionNoticeRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RetentionHoldView"];
                };
            };
        };
    };
    noticePreview: {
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
                    "application/json": components["schemas"]["RetentionNoticePreview"];
                };
            };
        };
    };
    noticeSend: {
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
                "application/json": components["schemas"]["RetentionVersionRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RetentionHoldView"];
                };
            };
        };
    };
    provision: {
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
                "application/json": components["schemas"]["RetentionProvisionRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RetentionHoldView"];
                };
            };
        };
    };
    release: {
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
                "application/json": components["schemas"]["RetentionHoldReleaseRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RetentionHoldView"];
                };
            };
        };
    };
    snapshots: {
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
                    "application/json": components["schemas"]["RetentionSnapshotView"][];
                };
            };
        };
    };
    exportSnapshots: {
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
                    "application/json": string;
                };
            };
        };
    };
    snapshot: {
        parameters: {
            query?: {
                reason?: null | string;
            };
            header?: never;
            path: {
                id: number;
                snapshotId: number;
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
                    "application/json": components["schemas"]["RetentionSnapshotContent"];
                };
            };
        };
    };
    snapshotFile: {
        parameters: {
            query?: {
                reason?: null | string;
            };
            header?: never;
            path: {
                id: number;
                snapshotId: number;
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
                    "application/json": components["schemas"]["RetentionSnapshotFileContent"];
                };
            };
        };
    };
    accessReviews: {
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
                    "application/json": components["schemas"]["PageResponseAccessReviewRecord"];
                };
            };
        };
    };
    saveAccessReview: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["AccessReviewRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AccessReviewRecord"];
                };
            };
        };
    };
    accessSummary: {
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
                    "application/json": components["schemas"]["AccessReviewSummary"];
                };
            };
        };
    };
    accountReviews: {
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
                    "application/json": components["schemas"]["PageResponseAccountReviewRecord"];
                };
            };
        };
    };
    saveAccountReview: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["AccountReviewRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AccountReviewRecord"];
                };
            };
        };
    };
    accountReviewCurrent: {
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
                    "application/json": components["schemas"]["AccountReviewCurrent"];
                };
            };
        };
    };
    accountReviewSchedule: {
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
                    "application/json": components["schemas"]["AccountReviewSchedule"];
                };
            };
        };
    };
    changeAccountReviewSchedule: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["AccountReviewScheduleRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AccountReviewSchedule"];
                };
            };
        };
    };
    dormantAccounts: {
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
                    "application/json": components["schemas"]["DormantAccountList"];
                };
            };
        };
    };
    keepDormantAccount: {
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
                "application/json": components["schemas"]["DormantKeepRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["DormantKeepRecord"];
                };
            };
        };
    };
    export: {
        parameters: {
            query?: {
                from?: null | string;
                to?: null | string;
                kinds?: ("ACCESS_REVIEW" | "ACCOUNT_REVIEW" | "PLAN_REVIEW" | "PRIVACY_TRAINING" | "USAGE_NOTICE" | "SCALE_DUTY" | "DORMANT_KEEP" | "MALWARE_SCAN" | "DESTRUCTION_REGISTER" | "AUDIT_CHECK")[] | null;
                reason?: null | string;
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
    holidays: {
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
                    "application/json": components["schemas"]["HolidayList"];
                };
            };
        };
    };
    addHoliday: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["SiteHolidayRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["HolidayView"];
                };
            };
        };
    };
    confirmHolidayYear: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["HolidayCheckRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["HolidayList"];
                };
            };
        };
    };
    removeHoliday: {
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
    planReviews: {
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
                    "application/json": components["schemas"]["PageResponsePlanReviewRecord"];
                };
            };
        };
    };
    savePlanReview: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PlanReviewRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PlanReviewRecord"];
                };
            };
        };
    };
    planReviewForm: {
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
                    "application/json": components["schemas"]["PlanReviewForm"];
                };
            };
        };
    };
    recordPlanAction: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                itemId: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PlanActionRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PlanFollowUp"];
                };
            };
        };
    };
    planReview: {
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
                    "application/json": components["schemas"]["PlanReviewDetail"];
                };
            };
        };
    };
    retention: {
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
                    "application/json": components["schemas"]["ReviewRetentionView"];
                };
            };
        };
    };
    privacyTrainingOverview: {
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
                    "application/json": components["schemas"]["PrivacyTrainingOverview"];
                };
            };
        };
    };
    privacyTrainings: {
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
                    "application/json": components["schemas"]["PageResponsePrivacyTrainingRecord"];
                };
            };
        };
    };
    savePrivacyTraining: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PrivacyTrainingRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PrivacyTrainingRecord"];
                };
            };
        };
    };
    changePrivacyTrainingSchedule: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PrivacyTrainingScheduleRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PrivacyTrainingSchedule"];
                };
            };
        };
    };
    page: {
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
                    "application/json": components["schemas"]["WorkHoursPage"];
                };
            };
        };
    };
    change: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["WorkHoursRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["WorkHoursVersion"];
                };
            };
        };
    };
    exempt: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["WorkHoursExemptionRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ExemptionView"];
                };
            };
        };
    };
    endExemption: {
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
                    "application/json": components["schemas"]["ExemptionView"];
                };
            };
        };
    };
    remove: {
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
    list: {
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
                    "application/json": components["schemas"]["RoleView"][];
                };
            };
        };
    };
    create: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["RoleRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RoleView"];
                };
            };
        };
    };
    menus: {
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
                    "application/json": components["schemas"]["MenuCatalog"];
                };
            };
        };
    };
    markSuperAdminOnly: {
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
                "application/json": components["schemas"]["SuperAdminOnlyRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["MenuCatalog"];
                };
            };
        };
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
                    "application/json": components["schemas"]["RoleView"];
                };
            };
        };
    };
    update_1: {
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
                "application/json": components["schemas"]["RoleRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RoleView"];
                };
            };
        };
    };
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
                "application/json": components["schemas"]["DeleteRequest"];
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
    list_13: {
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
                    "application/json": components["schemas"]["SettingItem"][];
                };
            };
        };
    };
    confirm: {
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
                    "application/json": components["schemas"]["AiCrawlerStatus"];
                };
            };
        };
    };
    status: {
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
                    "application/json": components["schemas"]["AiCrawlerStatus"];
                };
            };
        };
    };
    updateForm: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                form: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["SettingFormRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SettingItem"][];
                };
            };
        };
    };
    update: {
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
                "application/json": components["schemas"]["SettingUpdateRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SettingItem"];
                };
            };
        };
    };
    reset: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                key: string;
            };
            cookie?: never;
        };
        requestBody?: {
            content: {
                "application/json": components["schemas"]["SettingResetRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SettingItem"];
                };
            };
        };
    };
    options: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["TokenRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SetupOptionsResponse"];
                };
            };
        };
    };
    register: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["RegisterRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SetupRegisterResponse"];
                };
            };
        };
    };
    info: {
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
                    "application/json": components["schemas"]["SystemInfo"];
                };
            };
        };
    };
    notices: {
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
                    "application/json": string;
                };
            };
        };
    };
    noticeData: {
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
                    "application/json": components["schemas"]["NoticeData"];
                };
            };
        };
    };
    tagSuggestions: {
        parameters: {
            query: {
                locale: string;
                q?: null | string;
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
                    "application/json": string[];
                };
            };
        };
    };
    search: {
        parameters: {
            query: {
                q: string;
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
                    "application/json": components["schemas"]["PageResponseTradeRecordSummaryView"];
                };
            };
        };
    };
    open_2: {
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
                    "application/json": components["schemas"]["TradeRecordDetailView"];
                };
            };
        };
    };
    types_1: {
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
    overview: {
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
                    "application/json": components["schemas"]["Overview"];
                };
            };
        };
    };
    createDraft: {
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
                "application/json": components["schemas"]["TranslationDraftRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["Entry"];
                };
            };
        };
    };
    original: {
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
                    "application/json": components["schemas"]["Original"];
                };
            };
        };
    };
    list_12: {
        parameters: {
            query?: {
                type?: null | string;
                locale?: null | string;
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
                    "application/json": components["schemas"]["PageResponseTrashedItem"];
                };
            };
        };
    };
    types: {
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
                    "application/json": components["schemas"]["TrashedType"][];
                };
            };
        };
    };
    purge_1: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                type: string;
                id: number;
            };
            cookie?: never;
        };
        requestBody?: {
            content: {
                "application/json": components["schemas"]["TrashPurgeRequest"];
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
    restore: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                type: string;
                id: number;
            };
            cookie?: never;
        };
        requestBody?: {
            content: {
                "application/json": components["schemas"]["TrashRestoreRequest"];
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
    names: {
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
                    "application/json": {
                        [key: string]: string;
                    };
                };
            };
        };
    };
    usageNotices: {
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
                    "application/json": components["schemas"]["PageResponseUsageNoticeRecord"];
                };
            };
        };
    };
    saveUsageNotice: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["UsageNoticeRequest"];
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
    usageNoticeForm: {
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
                    "application/json": components["schemas"]["UsageNoticeForm"];
                };
            };
        };
    };
    saveUsageNoticeTarget: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["UsageNoticeTargetRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["UsageNoticeTargetAnswer"];
                };
            };
        };
    };
    accessibilityMark_1: {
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
                    "application/json": components["schemas"]["AccessibilityMarkView"];
                };
            };
        };
    };
    publicBusinessInfo: {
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
                    "application/json": components["schemas"]["PublicBusinessInfoView"];
                };
            };
        };
    };
    child: {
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
                    "application/json": components["schemas"]["PublicChildPrivacyView"];
                };
            };
        };
    };
    issue: {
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
    resendLinks: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["FormReplyResendRequest"];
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
    viewReply: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["FormReplyLinkRequest"];
            };
        };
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
    describe_1: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                key: string;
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
                    "application/json": components["schemas"]["PublicFormView"];
                };
            };
        };
    };
    submit_1: {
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
                "application/json": components["schemas"]["FormSubmissionRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["FormReceipt"];
                };
            };
        };
    };
    maintenanceNotice: {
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
                    "application/json": components["schemas"]["MaintenanceNoticeView"];
                };
            };
        };
    };
    exchange: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PreviewTokenRequest"];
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
    list_11: {
        parameters: {
            query?: {
                placement?: "TOP" | "LEFT" | "RIGHT" | "CONTENT" | null;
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
                    "application/json": components["schemas"]["PopupZoneCard"][];
                };
            };
        };
    };
    current_1: {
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
                    "application/json": components["schemas"]["PublicPolicyView"];
                };
            };
        };
    };
    version: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                version: number;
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
                    "application/json": components["schemas"]["PublicPolicyVersionView"];
                };
            };
        };
    };
    comparison: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                version: number;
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
                    "application/json": components["schemas"]["PublicPolicyComparisonView"];
                };
            };
        };
    };
    submit: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PrivacyRequestSubmitRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PrivacyRequestReceipt"];
                };
            };
        };
    };
    profile: {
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
                    "application/json": components["schemas"]["PublicPrivacyRequestProfile"];
                };
            };
        };
    };
    terms: {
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
                    "application/json": components["schemas"]["PublicTermsView"];
                };
            };
        };
    };
    termsVersion: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                version: number;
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
                    "application/json": components["schemas"]["PublicPolicyVersionView"];
                };
            };
        };
    };
    termsComparison: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                version: number;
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
                    "application/json": components["schemas"]["PublicPolicyComparisonView"];
                };
            };
        };
    };
    health: {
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
                    "application/json": {
                        [key: string]: string;
                    };
                };
            };
        };
    };
    page_1: {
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
                    "text/html": string;
                };
            };
        };
    };
}
