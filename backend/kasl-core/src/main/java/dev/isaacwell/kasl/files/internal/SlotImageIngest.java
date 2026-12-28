package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.files.FileStore;
import dev.isaacwell.kasl.files.ImageIngest;
import dev.isaacwell.kasl.files.ImageProcessingException;
import dev.isaacwell.kasl.files.ImageProcessor.Rendered;
import dev.isaacwell.kasl.files.ImageProcessor.Source;
import dev.isaacwell.kasl.files.ImageProcessor;
import dev.isaacwell.kasl.files.ImageSlot;
import dev.isaacwell.kasl.files.ImageSlots;
import dev.isaacwell.kasl.files.ImageTransform;
import dev.isaacwell.kasl.files.UploadRejectedException.Reason;
import dev.isaacwell.kasl.files.UploadRejectedException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 이미지 올리기의 처리 단계: 머리 검사 → 형식별 원본 한도 → 슬롯 규칙 → 보관본 → 사본.
 *
 * <ol>
 * <li>매직 바이트와 머리를 읽는다. JPEG·PNG가 아니면 imaging에 넘기지 않는다({@code unsupported}). 이 검사가 imaging을 지키는 경계다.
 * <li>형식별 화소 한도를 넘거나({@code overLimit}) 인터레이스 PNG면({@code interlaced}) 거부한다.
 * <li>슬롯의 세로 상한을 넘으면 거부한다({@code tooTall}). 기준은 화면의 사전 검사와 같은 "보관 폭으로 줄인 뒤의 세로"이고, EXIF로 돌려 찍은 사진은 바로잡은 뒤의 가로·세로로 본다.
 * <li><b>보관본을 먼저</b> 만든다(보관 상자 안에 줄임, 확대 안 함, 슬롯의 형식).
 * <li>사본은 <b>보관본에서</b> 만든다. 보관본과 같거나 넓은 폭의 사본은 만들지 않는다.
 * </ol>
 *
 * <p>
 * 처리에 실패하면 만든 임시 파일을 지우고 {@code failed}로 끝낸다. 같은 원본을 다시 보내지 않는다.
 */
public final class SlotImageIngest implements ImageIngest {

    private static final Logger log = LoggerFactory.getLogger(SlotImageIngest.class);

    private final ImageProcessor processor;

    private final ImageSlots slots;

    private final ImageLimits limits;

    /**
     * @param processor
     *            이미지 처리기
     * @param slots
     *            이미지 슬롯
     * @param limits
     *            형식별 원본 한도
     */
    public SlotImageIngest(ImageProcessor processor, ImageSlots slots, ImageLimits limits) {
        this.processor = processor;
        this.slots = slots;
        this.limits = limits;
    }

    @Override
    public boolean accepts() {
        return processor.available();
    }

    @Override
    public IngestedImage ingest(Request request) {
        ImageSlot slot = slots.require(request.slot());
        ImageHeader header;
        try {
            header = ImageHeader.read(request.original())
                    .orElseThrow(() -> new UploadRejectedException(Reason.UNSUPPORTED,
                            "kasl.files.upload.error.image-unsupported"));
        } catch (IOException e) {
            throw new UploadRejectedException(Reason.FAILED);
        }
        limits.require(header);
        Integer maxHeight = slot.maxHeight();
        if (maxHeight != null && slot.tooTall(header.displayWidth(), header.displayHeight())) {
            throw new UploadRejectedException(Reason.TOO_TALL, "kasl.files.upload.error.tooTall.height",
                    String.valueOf(maxHeight));
        }

        List<Path> created = new ArrayList<>();
        try {
            Path archiveFile = newTempFile(request.temp(), created);
            Rendered archive = processor.render(new Source(request.original(), header.format(), header.displayWidth(),
                    header.displayHeight()), slot.archiveTransform(), archiveFile);
            if (archive.width() > slot.storeWidth() || archive.height() > slot.storeHeight()) {
                throw new ImageProcessingException(ImageProcessingException.Reason.FAILED, "보관본이 슬롯의 보관 크기보다 큽니다");
            }
            List<Rendition> variants = new ArrayList<>();
            Source archiveSource = new Source(archiveFile, slot.format(), archive.width(), archive.height());
            for (int width : slot.variantWidthsFor(archive.width())) {
                Path variantFile = newTempFile(request.temp(), created);
                Rendered variant = processor.render(archiveSource, ImageTransform.fit(width, 0, slot.format()),
                        variantFile);
                variants.add(new Rendition(String.valueOf(width), variantFile, slot.format()
                        .contentType(), variant.width(), variant.height()));
            }
            Rendition result = new Rendition(null, archiveFile, slot.format()
                    .contentType(), archive.width(), archive.height());
            created.clear();
            return new IngestedImage(result, variants);
        } catch (ImageProcessingException e) {
            throw rejection(e);
        } catch (IOException e) {
            log.error("이미지 처리 결과를 둘 임시 파일을 만들지 못했습니다: {}", e.getClass()
                    .getSimpleName());
            throw new UploadRejectedException(Reason.FAILED);
        } finally {
            for (Path path : created) {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException e) {
                    log.warn("이미지 처리의 임시 파일을 지우지 못했습니다: {}", e.getClass()
                            .getSimpleName());
                }
            }
        }
    }

    /** 처리기의 실패를 올리기 거부로 바꾼다. */
    static UploadRejectedException rejection(ImageProcessingException e) {
        return switch (e.reason()) {
            case REJECTED -> new UploadRejectedException(Reason.UNSUPPORTED,
                    "kasl.files.upload.error.image-unprocessable");
            case BUSY -> new UploadRejectedException(Reason.FAILED, "kasl.files.upload.error.image-busy");
            case UNAVAILABLE, FAILED -> new UploadRejectedException(Reason.FAILED,
                    "kasl.files.upload.error.image-failed");
        };
    }

    private static Path newTempFile(FileStore temp, List<Path> created) throws IOException {
        Path file = temp.createTempFile();
        created.add(file);
        return file;
    }
}
