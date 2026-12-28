package dev.isaacwell.kasl.exposure.internal;

import dev.isaacwell.kasl.exposure.ExposureFeature;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 지금 요청이 노출 경고를 확인했는지(헤더 {@value ExposureFeature#CONFIRM_HEADER}{@code : true}). 웹 요청 밖(예약 작업, 서버 명령)이면 {@code null}이다.
 */
public class ExposureRequestConfirmation implements Supplier<@Nullable Boolean> {

    @Override
    public @Nullable Boolean get() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (!(attributes instanceof ServletRequestAttributes servlet)) {
            return null;
        }
        return "true".equalsIgnoreCase(servlet.getRequest()
                .getHeader(ExposureFeature.CONFIRM_HEADER));
    }
}
