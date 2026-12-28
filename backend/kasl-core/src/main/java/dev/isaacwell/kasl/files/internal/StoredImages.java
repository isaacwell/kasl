package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.files.FileKind;
import dev.isaacwell.kasl.files.ImageFormat;
import dev.isaacwell.kasl.files.ImageProcessor.Source;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.files.internal.FileRepository.FileRow;
import dev.isaacwell.kasl.files.FileVariant;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * 저장된 보관본에서 사본을 만들 때 함께 쓰는 계산.
 */
final class StoredImages {

    private StoredImages() {
    }

    /**
     * 보관본의 형식과 크기. 이미지가 아니거나 크기를 모르는 파일이면 빈 값이다. {@link Source#content()}는 저장 경로일 뿐이고, 부르는 쪽이 임시 파일로 바꿔 넣는다.
     */
    static Optional<Source> sourceOf(FileRow row) {
        StoredFile file = row.file();
        Integer width = file.width();
        Integer height = file.height();
        Optional<ImageFormat> format = ImageFormat.ofContentType(file.contentType());
        if (file.kind() != FileKind.IMAGE || width == null || height == null || format.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new Source(Path.of(file.storageKey()), format.get(), width, height));
    }

    /** 파일의 폴더({@code yyyy/mm/{uuid}}). 사본은 보관본과 같은 폴더에 둔다. */
    static String directoryOf(StoredFile file) {
        String key = file.storageKey();
        return key.substring(0, key.lastIndexOf('/'));
    }

    /**
     * 그 폭으로 보여 줄 때 내줄 이미지의 저장 경로: 폭이 그 이상인 사본 가운데 가장 작은 것. 없으면 보관본이다.
     */
    static String previewKey(StoredFile file, List<FileVariant> variants, int width) {
        Integer archiveWidth = file.width();
        String key = file.storageKey();
        int best = archiveWidth == null ? Integer.MAX_VALUE : archiveWidth;
        for (FileVariant variant : variants) {
            if (widthVariant(variant.name()) && variant.width() >= width && variant.width() < best) {
                best = variant.width();
                key = variant.storageKey();
            }
        }
        return key;
    }

    /** 폭이 이름인 사본인지({@code 480}, {@code 960} …). {@code og} 사본은 아니다. */
    static boolean widthVariant(String name) {
        return !name.isEmpty() && name.chars()
                .allMatch(Character::isDigit);
    }
}
