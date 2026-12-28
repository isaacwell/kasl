package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.AuditLogQuery;
import dev.isaacwell.kasl.files.MediaUrls;
import dev.isaacwell.kasl.files.StoredFile;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 계약 테스트들이 함께 쓰는 도우미: 요청 보내기, 응답 읽기, 감사 기록 세기, 파일이 방문자에게 제공되는지 보기.
 */
final class ContractSupport {

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    private static final Pattern INITIAL_DATA = Pattern
            .compile("<script type=\"application/json\" id=\"kasl-data\">(.*?)</script>", Pattern.DOTALL);

    private final AdminTestClient admins;

    private final AuditLog auditLog;

    private final MediaUrls mediaUrls;

    ContractSupport(AdminTestClient admins, AuditLog auditLog, MediaUrls mediaUrls) {
        this.admins = admins;
        this.auditLog = auditLog;
        this.mediaUrls = mediaUrls;
    }

    static String json(Map<String, ?> value) {
        return JSON.writeValueAsString(value);
    }

    /** 요청 본문에 버전을 더한다. */
    static Map<String, Object> withVersion(Map<String, Object> request, @Nullable Long version) {
        Map<String, Object> copy = new LinkedHashMap<>(request);
        copy.put("version", version);
        return copy;
    }

    /** 그 메뉴의 동작들을 가진 관리자로 로그인한다. */
    AdminBrowser loginWith(String menu, String... actions) {
        List<String> permissions = new ArrayList<>();
        for (String action : actions) {
            permissions.add(menu + ":" + action);
        }
        return admins.loginWith(permissions.toArray(String[]::new));
    }

    /** 그 메뉴의 조회 없이 다른 동작 하나만 가진 관리자로 로그인한다. */
    AdminBrowser loginWithoutView(String menu, String action) {
        return admins.loginWithoutView(menu, menu + ":" + action);
    }

    /** 응답이 그 상태 코드인지 확인하고 본문을 읽는다. */
    static JsonNode expect(AdminBrowser browser, MockHttpServletResponse response, int status) {
        assertThat(response.getStatus()).as("응답 상태 코드")
                .isEqualTo(status);
        return browser.json(response);
    }

    /** 로그인하지 않은 방문자의 조회. */
    MockHttpServletResponse visit(String path) {
        return admins.newBrowser()
                .get(path);
    }

    JsonNode visitJson(String path) {
        AdminBrowser visitor = admins.newBrowser();
        return expect(visitor, visitor.get(path), 200);
    }

    /** 방문자가 그 파일의 공개 주소를 불렀을 때의 상태 코드. */
    int mediaStatus(StoredFile file) {
        return visit(mediaUrls.url(file.storageKey())).getStatus();
    }

    long auditCount(AuditActionType action, String targetType, long targetId) {
        return auditLog.count(AuditLogQuery.builder()
                .action(action)
                .target(targetType, targetId)
                .build());
    }

    /** 휴지통 목록(최고관리자)에 그 글이 있는지. */
    boolean inTrash(String type, long id) {
        AdminBrowser superAdmin = admins.loginAsSuperAdmin();
        JsonNode page = expect(superAdmin, superAdmin.get("/api/admin/trash?type=" + type + "&size=100"), 200);
        for (JsonNode item : page.get("items")) {
            if (item.get("id")
                    .asLong() == id) {
                return true;
            }
        }
        return false;
    }

    /** 목록 응답의 항목들에 그 id가 있는지. */
    static boolean containsId(JsonNode items, long id) {
        for (JsonNode item : items) {
            if (item.get("id")
                    .asLong() == id) {
                return true;
            }
        }
        return false;
    }

    static List<Long> ids(JsonNode items) {
        List<Long> ids = new ArrayList<>();
        for (JsonNode item : items) {
            ids.add(item.get("id")
                    .asLong());
        }
        return ids;
    }

    static List<String> fieldNames(JsonNode node) {
        return new ArrayList<>(node.propertyNames());
    }

    /** 응답 본문(UTF-8). */
    static String text(MockHttpServletResponse response) {
        try {
            return response.getContentAsString(StandardCharsets.UTF_8);
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 방문자가 받는 첫 HTML(화면 주소의 응답 본문). */
    String visitHtml(String path) {
        try {
            return visit(path).getContentAsString(StandardCharsets.UTF_8);
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 방문자가 받는 sitemap. */
    String sitemap() {
        return visitHtml("/sitemap.xml");
    }

    /** sitemap에 그 주소가 있는지. */
    static boolean sitemapLists(String xml, String path) {
        return xml.contains(path + "</loc>");
    }

    /** 첫 HTML의 초기 데이터에서 그 API 주소의 응답을 꺼낸다. 없으면 {@code null}. */
    static @Nullable JsonNode initialData(String html, String apiUrl) {
        Matcher matcher = INITIAL_DATA.matcher(html);
        if (!matcher.find()) {
            return null;
        }
        for (JsonNode query : JSON.readTree(matcher.group(1))
                .path("queries")) {
            if (apiUrl.equals(query.path("url")
                    .asString(""))) {
                return query.get("data");
            }
        }
        return null;
    }
}
