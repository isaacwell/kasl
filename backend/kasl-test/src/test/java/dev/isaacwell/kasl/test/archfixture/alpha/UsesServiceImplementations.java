package dev.isaacwell.kasl.test.archfixture.alpha;

import dev.isaacwell.kasl.exposure.Exposures;
import dev.isaacwell.kasl.exposure.internal.ExposureService;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.StoredFileOperations;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.forms.FormSubmissions;
import dev.isaacwell.kasl.forms.FormViews.PublicFormView;
import dev.isaacwell.kasl.forms.internal.FormSubmissionService;
import dev.isaacwell.kasl.retention.RetentionHoldOperations;
import dev.isaacwell.kasl.retention.RetentionHolds;
import dev.isaacwell.kasl.trash.Trash;
import dev.isaacwell.kasl.trash.TrashOperations;
import dev.isaacwell.kasl.trash.Trashable;
import java.util.Locale;

/**
 * 규칙을 어긴 견본: 사이트용 인터페이스 대신 그 구현(@ModuleApi나 internal)을 주입받는다. 인터페이스({@link Trash} 등)를 쓰는 {@code allowed…} 메서드는 위반이 아니다.
 */
public class UsesServiceImplementations {

    public int purgeExpired(TrashOperations trash) {
        return trash.purgeExpired();
    }

    public void allowedTrash(Trash trash, Trashable entity) {
        trash.moveToTrash(entity);
    }

    public int purgeExpired(FormSubmissionService submissions) {
        return submissions.purgeExpired();
    }

    public PublicFormView allowedForm(FormSubmissions submissions) {
        return submissions.describe("contact", Locale.KOREAN);
    }

    public int recordOverdue(ExposureService exposures) {
        return exposures.recordOverdue();
    }

    public int allowedScan(Exposures exposures) {
        return exposures.scan();
    }

    public long activeHolds(RetentionHoldOperations holds) {
        return holds.count(false);
    }

    public int allowedHolds(RetentionHolds holds) {
        return holds.autoDelete(held -> held.heldIds("member-post")
                .size());
    }

    public int purgeExpiredTemporary(StoredFileOperations files) {
        return files.purgeExpiredTemporary();
    }

    public void allowedFiles(StoredFiles files, Owner owner) {
        files.unlinkAll(owner);
    }
}
