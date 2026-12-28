package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.PersonalDataExport;
import dev.isaacwell.kasl.audit.PersonalDataView;
import dev.isaacwell.kasl.audit.internal.PersonalDataAuditAction;
import dev.isaacwell.kasl.auth.AdminMenus;
import dev.isaacwell.kasl.auth.PersonalDataApis.Rule;
import dev.isaacwell.kasl.auth.PersonalDataApis;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequestPaths;
import jakarta.servlet.http.HttpServletRequest;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.core.MethodParameter;
import org.springframework.http.ContentDisposition;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * "개인정보 처리" 메뉴의 조회·내려받기 응답을 쓰기 직전에 열람 기록을 남긴다.
 *
 * <p>
 * 누가(행위자)·언제·어디서(접속지)는 {@link AuditLog}가 채우고, 여기서는 무엇을(정보주체 참조)·어떤 업무로(목록 조회, 상세 열람, 내려받기)·어떤 사유로(내려받기)를 채운다. 기록은 별도
 * 트랜잭션으로 바로 커밋하고, 기록에 실패하면 예외가 그대로 나가 응답도 실패한다(기록 없는 열람을 만들지 않는다). 요청(쪽)마다 한 행이다.
 *
 * <p>
 * 대상은 {@link PersonalDataApis#resolve}가 가린다. 성공 응답(2xx)만 기록한다: 거부되거나 없는 대상은 아무것도 보여 주지 않았다.
 */
@ControllerAdvice
public class PersonalDataAccessAdvice implements ResponseBodyAdvice<Object> {

    /** 내려받기 사유를 받는 요청 인자의 이름. */
    public static final String REASON_PARAMETER = "reason";

    private static final Pattern SUBJECT_REF = Pattern.compile("[A-Za-z0-9._:-]{1,100}");

    private final AuditLog auditLog;

    private final AdminMenus menus;

    /**
     * @param auditLog
     *            감사 로그
     * @param menus
     *            등록된 메뉴
     */
    public PersonalDataAccessAdvice(AuditLog auditLog, AdminMenus menus) {
        this.auditLog = auditLog;
        this.menus = menus;
    }

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        Method method = returnType.getMethod();
        return method != null && PersonalDataApis.resolve(method, returnType.getContainingClass())
                .isPresent();
    }

    @Override
    public @Nullable Object beforeBodyWrite(@Nullable Object body, MethodParameter returnType,
            MediaType selectedContentType, Class<? extends HttpMessageConverter<?>> selectedConverterType,
            ServerHttpRequest request, ServerHttpResponse response) {
        Method method = returnType.getMethod();
        if (body == null || method == null || !(request instanceof ServletServerHttpRequest servletRequest)
                || !(response instanceof ServletServerHttpResponse servletResponse)) {
            return body;
        }
        int status = servletResponse.getServletResponse()
                .getStatus();
        if (status < 200 || status >= 300) {
            return body;
        }
        Optional<Rule> rule = PersonalDataApis.resolve(method, returnType.getContainingClass());
        if (rule.isEmpty()) {
            return body;
        }
        HttpServletRequest httpRequest = servletRequest.getServletRequest();
        String menuKey = rule.get()
                .menu(pathVariables(httpRequest));
        if (!rule.get()
                .personal(menuKey, menus)) {
            return body;
        }
        String targetType = rule.get()
                .targetType(menuKey);
        if (rule.get()
                .action() == PermissionAction.EXPORT) {
            recordExport(targetType, body, httpRequest, response);
        } else {
            recordView(targetType, body, httpRequest);
        }
        return body;
    }

    private void recordView(String targetType, Object body, HttpServletRequest request) {
        AuditEntry.Builder entry;
        List<String> refs;
        if (body instanceof PageResponse<?> page) {
            refs = refs(page.items());
            entry = AuditEntry.builder(PersonalDataAuditAction.LIST)
                    .detail("page", page.page())
                    .detail("totalItems", page.totalItems());
        } else if (body instanceof Collection<?> items) {
            refs = refs(items);
            entry = AuditEntry.builder(PersonalDataAuditAction.LIST);
        } else {
            refs = refs(List.of(body));
            entry = AuditEntry.builder(PersonalDataAuditAction.VIEW);
        }
        auditLog.recordInNewTransaction(entry.target(targetType, null)
                .subjectRef(join(refs))
                .detail("path", RequestPaths.of(request))
                .detail("count", refs.size())
                .build());
    }

    private void recordExport(String targetType, Object body, HttpServletRequest request, ServerHttpResponse response) {
        if (!(body instanceof PersonalDataExport export)) {
            throw new IllegalStateException(
                    "개인정보 처리 메뉴의 내려받기 응답이 PersonalDataExport가 아닙니다: " + RequestPaths.of(request));
        }
        List<String> refs = export.subjectRefs()
                .stream()
                .map(PersonalDataAccessAdvice::requireValid)
                .toList();
        String reason = request.getParameter(REASON_PARAMETER);
        if (reason == null || reason.isBlank()) {
            // PersonalDataExportInterceptor가 먼저 거부한다. 여기에 닿았다면 그 검사가 빠진 구성이다.
            throw new IllegalStateException("사유 없는 개인정보 내려받기가 응답 직전까지 왔습니다: " + RequestPaths.of(request));
        }
        auditLog.recordInNewTransaction(AuditEntry.builder(PersonalDataAuditAction.EXPORT)
                .target(targetType, null, export.getFilename())
                .subjectRef(join(refs))
                .detail("path", RequestPaths.of(request))
                .detail("count", refs.size())
                .detail("reason", reason.strip())
                .detail("bytes", export.contentLength())
                .build());
        response.getHeaders()
                .setContentType(export.mediaType());
        response.getHeaders()
                .setContentDisposition(ContentDisposition.attachment()
                        .filename(export.getFilename(), StandardCharsets.UTF_8)
                        .build());
        response.getHeaders()
                .setCacheControl("private, no-store");
    }

    private static List<String> refs(Collection<?> items) {
        List<String> refs = new ArrayList<>();
        for (Object item : items) {
            if (!(item instanceof PersonalDataView view)) {
                throw new IllegalStateException("개인정보 처리 메뉴의 조회 응답이 PersonalDataView를 구현하지 않았습니다: " + (item == null
                        ? "null"
                        : item.getClass()
                                .getName()));
            }
            refs.add(requireValid(view.subjectRef()));
        }
        return refs;
    }

    private static String requireValid(String ref) {
        if (!SUBJECT_REF.matcher(ref)
                .matches()) {
            throw new IllegalStateException("정보주체 참조는 영문자, 숫자, '.', '_', ':', '-'만 쓸 수 있습니다(<종류>:<id>)");
        }
        return ref;
    }

    private static @Nullable String join(List<String> refs) {
        return refs.isEmpty() ? null : String.join(",", refs);
    }

    @SuppressWarnings("unchecked")
    static Map<String, String> pathVariables(HttpServletRequest request) {
        Object variables = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        return variables instanceof Map<?, ?> map ? (Map<String, String>) map : Map.of();
    }
}
