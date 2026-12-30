package dev.isaacwell.kasl.forms.internal;

import dev.isaacwell.kasl.forms.PublicFormHandler;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.SmartInitializingSingleton;

/**
 * 사이트가 등록한 접수 처리기({@link PublicFormHandler} 빈) 전부. 처리기가 폼 서비스를 쓰는 빈에 기대도 순환하지 않도록 빈이 모두 만들어진 뒤에 모은다.
 */
public final class PublicFormHandlers implements SmartInitializingSingleton {

    private final PublicForms forms;

    private final Supplier<List<PublicFormHandler>> registered;

    private Map<String, PublicFormHandler> byForm = Map.of();

    /**
     * @param forms
     *            등록된 폼
     * @param registered
     *            등록된 처리기를 찾는 곳
     */
    public PublicFormHandlers(PublicForms forms, Supplier<List<PublicFormHandler>> registered) {
        this.forms = forms;
        this.registered = registered;
    }

    /**
     * 처리기를 모은다.
     *
     * @throws IllegalStateException
     *             등록하지 않은 폼의 처리기이거나 한 폼에 처리기가 둘일 때
     */
    @Override
    public void afterSingletonsInstantiated() {
        Map<String, PublicFormHandler> found = new HashMap<>();
        for (PublicFormHandler handler : registered.get()) {
            String form = handler.form();
            if (forms.find(form)
                    .isEmpty()) {
                throw new IllegalStateException("접수 처리기(PublicFormHandler)가 등록하지 않은 공개 폼을 가리킵니다: " + form);
            }
            if (found.putIfAbsent(form, handler) != null) {
                throw new IllegalStateException(
                        "공개 폼 하나에 접수 처리기(PublicFormHandler)를 둘 이상 등록할 수 없습니다. 할 일을 처리기 하나에 모으세요: " + form);
            }
        }
        byForm = Map.copyOf(found);
    }

    /** 그 폼의 처리기. 없으면 {@code null}. */
    @Nullable
    PublicFormHandler find(String form) {
        return byForm.get(form);
    }
}
