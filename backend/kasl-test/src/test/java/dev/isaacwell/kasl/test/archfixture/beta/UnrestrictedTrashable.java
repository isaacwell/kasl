package dev.isaacwell.kasl.test.archfixture.beta;

import dev.isaacwell.kasl.publishing.Publishable;
import dev.isaacwell.kasl.trash.Trashable;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 규칙을 어긴 견본: 휴지통을 쓰는데 {@code @SQLRestriction}이 없고, 공개 상태가 있는데 계약 테스트가 없다.
 */
@Entity
@Table(name = "unrestricted_trashable")
public class UnrestrictedTrashable extends Publishable implements Trashable {

    private @Nullable Instant deletedAt;

    @Override
    public @Nullable Instant getDeletedAt() {
        return deletedAt;
    }

    @Override
    public void markDeleted(Instant at, @Nullable Long by) {
        this.deletedAt = at;
    }
}
