package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.core.NotFoundException;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/** 이 사이트에 없을 수 있는 처리. */
final class Operations {

    private Operations() {
    }

    /** 처리의 구현. 이 사이트에 없으면 404다. */
    static <T> T require(Supplier<@Nullable T> supplier) {
        T found = supplier.get();
        if (found == null) {
            throw new NotFoundException();
        }
        return found;
    }
}
