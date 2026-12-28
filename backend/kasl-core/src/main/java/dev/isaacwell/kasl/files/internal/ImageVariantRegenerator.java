package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.files.FileStore;
import dev.isaacwell.kasl.files.FileVariant;
import dev.isaacwell.kasl.files.FileVisibility;
import dev.isaacwell.kasl.files.ImageProcessor.Rendered;
import dev.isaacwell.kasl.files.ImageProcessor.Source;
import dev.isaacwell.kasl.files.ImageProcessor;
import dev.isaacwell.kasl.files.ImageSlot;
import dev.isaacwell.kasl.files.ImageTransform;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.files.internal.FileRepository.FileRow;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 한 슬롯의 사본을 보관본에서 다시 만든다 (서버 명령 {@code regenerate-images}).
 *
 * <p>
 * 슬롯의 사본 목록이나 보관 크기를 바꾼 뒤에 쓴다. 이미지마다 지금 슬롯 설정이 바라는 사본 폭(보관본보다 좁은 것)과 있는 사본을 비교해, <b>없는 사본은 보관본에서 만들고 남는 사본은 지운다</b>. 이미
 * 있는 사본은 건드리지 않으므로 중간에 멈춰도 다시 실행하면 이어서 한다. 보관본은 바꾸지 않는다(원본이 없으므로 키울 수 없고, 줄이면 주소가 바뀐다). 공유 이미지({@code og}) 사본은 대상이 아니다.
 *
 * <p>
 * 한 장씩 처리하고, 한 장이 실패해도 다음 장으로 넘어간다. 트랜잭션은 이미지마다 따로다.
 */
public class ImageVariantRegenerator {

    private static final int BATCH_SIZE = 100;

    private static final Logger log = LoggerFactory.getLogger(ImageVariantRegenerator.class);

    private final FileRepository repository;

    private final FileStore store;

    private final ImageProcessor processor;

    private final FilePurgeJobs purgeJobs;

    private final TransactionTemplate transaction;

    /**
     * @param repository
     *            파일 테이블
     * @param store
     *            저장소
     * @param processor
     *            이미지 처리기
     * @param purgeJobs
     *            삭제·퍼지 대기열
     * @param transactionManager
     *            앱의 트랜잭션 관리자
     */
    public ImageVariantRegenerator(FileRepository repository, FileStore store, ImageProcessor processor,
            FilePurgeJobs purgeJobs, PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.store = store;
        this.processor = processor;
        this.purgeJobs = purgeJobs;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /**
     * 진행 상황.
     *
     * @param total
     *            그 슬롯의 이미지 수
     * @param processed
     *            지금까지 본 이미지 수
     * @param changed
     *            사본을 만들거나 지운 이미지 수
     * @param failed
     *            처리하지 못한 이미지 수
     */
    public record Progress(int total, int processed, int changed, int failed) {
    }

    /**
     * 그 슬롯으로 올린 이미지의 사본을 지금 설정에 맞춘다.
     *
     * @param slot
     *            지금 설정의 슬롯
     * @param listener
     *            이미지 한 장을 볼 때마다 진행 상황을 받는다
     * @return 마지막 진행 상황
     */
    public Progress regenerate(ImageSlot slot, Consumer<Progress> listener) {
        int total = repository.countImagesOfSlot(slot.name());
        int processed = 0;
        int changed = 0;
        int failed = 0;
        long afterId = 0;
        List<Long> ids;
        do {
            ids = repository.imageIdsOfSlot(slot.name(), afterId, BATCH_SIZE);
            for (long id : ids) {
                afterId = id;
                try {
                    if (regenerateOne(id, slot)) {
                        changed++;
                    }
                } catch (IOException | RuntimeException e) {
                    failed++;
                    log.warn("사본을 다시 만들지 못했습니다: file={} {}", id, e.getClass()
                            .getSimpleName());
                }
                processed++;
                listener.accept(new Progress(total, processed, changed, failed));
            }
        } while (ids.size() == BATCH_SIZE);
        return new Progress(total, processed, changed, failed);
    }

    /** 이미지 한 장의 사본을 맞춘다. 바뀐 것이 있으면 {@code true}. */
    private boolean regenerateOne(long fileDbId, ImageSlot slot) throws IOException {
        Optional<FileRow> found = repository.findById(fileDbId);
        Optional<Source> archive = found.flatMap(StoredImages::sourceOf);
        if (found.isEmpty() || archive.isEmpty()) {
            return false;
        }
        StoredFile file = found.get()
                .file();
        Source base = archive.get();
        List<Integer> wanted = slot.variantWidthsFor(base.width());
        List<FileVariant> existing = repository.variants(fileDbId)
                .stream()
                .filter(variant -> StoredImages.widthVariant(variant.name()))
                .toList();
        List<Integer> missing = wanted.stream()
                .filter(width -> existing.stream()
                        .noneMatch(variant -> variant.name()
                                .equals(String.valueOf(width))))
                .toList();
        List<FileVariant> extra = existing.stream()
                .filter(variant -> !wanted.contains(Integer.valueOf(variant.name())))
                .toList();
        if (missing.isEmpty() && extra.isEmpty()) {
            return false;
        }

        Path original = null;
        Map<Integer, Path> made = new LinkedHashMap<>();
        Map<Integer, Rendered> sizes = new LinkedHashMap<>();
        List<String> storedKeys = new ArrayList<>();
        try {
            if (!missing.isEmpty()) {
                original = store.createTempFile();
                try (InputStream content = store.open(file.storageKey())) {
                    Files.copy(content, original, StandardCopyOption.REPLACE_EXISTING);
                }
                Source source = new Source(original, base.format(), base.width(), base.height());
                for (int width : missing) {
                    Path target = store.createTempFile();
                    made.put(width, target);
                    sizes.put(width, processor.render(source, ImageTransform.fit(width, 0, base.format()), target));
                }
            }
            String extension = base.format()
                    .extension();
            Boolean saved = transaction.execute(status -> {
                Optional<FileRow> locked = repository.lockById(fileDbId);
                if (locked.isEmpty()) {
                    return false;
                }
                FileRow row = locked.get();
                for (Map.Entry<Integer, Path> entry : made.entrySet()) {
                    String name = String.valueOf(entry.getKey());
                    String key = StorageKeys.key(StoredImages.directoryOf(row.file()), name + "." + extension);
                    Rendered size = sizes.get(entry.getKey());
                    try {
                        long bytes = Files.size(entry.getValue());
                        store.delete(key);
                        store.store(key, entry.getValue());
                        storedKeys.add(key);
                        purgeJobs.forgetDeletion(key);
                        repository.insertVariant(fileDbId,
                                new FileVariant(name, key, size == null ? entry.getKey() : size.width(),
                                        size == null ? 0 : size.height(), bytes));
                    } catch (IOException e) {
                        throw new IllegalStateException("사본을 저장소에 넣지 못했습니다", e);
                    }
                }
                for (FileVariant variant : extra) {
                    repository.deleteVariant(fileDbId, variant.name());
                    purgeJobs.enqueue(List.of(variant.storageKey()), true, row.file()
                            .visibility() == FileVisibility.PUBLIC);
                }
                return true;
            });
            if (Boolean.TRUE.equals(saved)) {
                storedKeys.clear();
                return true;
            }
            return false;
        } finally {
            deleteQuietly(original);
            for (Path path : made.values()) {
                deleteQuietly(path);
            }
            for (String key : storedKeys) {
                try {
                    store.delete(key);
                } catch (IOException | RuntimeException e) {
                    log.warn("저장에 실패한 사본의 파일을 지우지 못했습니다: {}", e.getClass()
                            .getSimpleName());
                }
            }
        }
    }

    private static void deleteQuietly(@Nullable Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            log.warn("사본의 임시 파일을 지우지 못했습니다: {}", e.getClass()
                    .getSimpleName());
        }
    }
}
