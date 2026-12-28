package dev.isaacwell.kasl.test.archfixture.alpha;

import dev.isaacwell.kasl.files.BodyRequest;
import dev.isaacwell.kasl.files.SavedBody;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/** 편집기가 보낸 HTML을 정화하지 않고 저장본으로 만드는 잘못된 사이트 코드. */
public class StoresRawBody {

    public SavedBody save(BodyRequest request) {
        return new SavedBody(request.html(), 1);
    }

    /** 부르지 않고 메서드 참조로 꺼내는 우회로. */
    public @Nullable String read(@Nullable BodyRequest request) {
        return Optional.ofNullable(request)
                .map(BodyRequest::html)
                .orElse(null);
    }
}
