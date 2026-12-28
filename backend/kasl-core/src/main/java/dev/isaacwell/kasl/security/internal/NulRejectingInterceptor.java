package dev.isaacwell.kasl.security.internal;

import dev.isaacwell.kasl.core.TextInputs;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.security.web.firewall.RequestRejectedException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.util.WebUtils;

/**
 * 본문으로 온 폼 값과 multipart의 필드·파일 이름에 U+0000이 있으면 처리기를 부르기 전에 400으로 끝낸다.
 *
 * <p>
 * 쿼리 문자열은 {@link NulRejectingHttpFirewall}이 필터 체인의 맨 앞에서 본다. 본문의 값은 본문을 읽어야 알 수 있으므로(올린 파일을 임시 폴더에 받는 일 포함) 인증·CSRF·횟수
 * 제한을 지난 뒤인 여기서 본다. 모든 처리기 앞에 걸리고, 매개변수의 이름과 값, multipart의 필드 이름과 올린 파일의 이름을 본다. JSON 본문은 Jackson 모듈
 * {@code kasl-reject-nul}이 본다.
 */
public final class NulRejectingInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        for (Map.Entry<String, String[]> parameter : request.getParameterMap()
                .entrySet()) {
            reject(parameter.getKey());
            for (String value : parameter.getValue()) {
                reject(value);
            }
        }
        MultipartHttpServletRequest multipart = WebUtils.getNativeRequest(request, MultipartHttpServletRequest.class);
        if (multipart != null) {
            for (Map.Entry<String, List<MultipartFile>> field : multipart.getMultiFileMap()
                    .entrySet()) {
                reject(field.getKey());
                for (MultipartFile file : field.getValue()) {
                    reject(file.getOriginalFilename());
                }
            }
        }
        return true;
    }

    private static void reject(@Nullable String text) {
        if (text != null && TextInputs.containsNul(text)) {
            throw new RequestRejectedException("요청 값에 U+0000이 있습니다");
        }
    }
}
