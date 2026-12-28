package dev.isaacwell.kasl.infra.deploy;

import java.util.Map;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.release.ReleaseRecord;
import dev.isaacwell.kasl.devtools.release.ReleaseStore;

/**
 * 서버에 보낼 이미지 id: 이 PC의 보관소에 있는 그 버전의 릴리스 기록({@code release load}가 둔 것)의 값이다.
 *
 * <p>
 * 이 PC의 Podman에서 그 태그가 지금 가리키는 id가 기록과 다르면 이미지를 보내기 전에 멈춘다. 같은 PC에서 같은 버전을 검사용으로 다시 빌드했거나 다른 이미지에 같은 태그를 붙인 경우다. 그대로
 * 보내면 서버는 "PC가 말한 id"와만 비교하므로 통과하고, 서버의 배포 기록과 SBOM은 릴리스의 것인데 실제로 도는 이미지는 다른 것이 된다.
 *
 * @param imageId
 *            앱 이미지의 id(기록의 {@code IMAGE_ID})
 * @param dbImageId
 *            DB 이미지의 id(기록의 {@code DB_IMAGE_ID}). DB 이미지를 보내지 않으면 {@code null}
 */
record ReleaseIds(String imageId, @Nullable String dbImageId) {

    /**
     * 기록을 읽어 이 PC의 id와 비교한다.
     *
     * @param pcImageId
     *            이 PC의 Podman에서 읽은 앱 이미지 id
     * @param pcDbImageId
     *            이 PC의 Podman에서 읽은 DB 이미지 id. DB 이미지를 보내지 않으면 {@code null}
     */
    static ReleaseIds expected(ReleaseStore store, DeployArgs deploy, String version, String pcImageId,
            @Nullable String pcDbImageId) {
        Map<String, String> record = store.record(deploy.site(), version);
        if (record.isEmpty()) {
            throw DeployArgs.die(deploy.site() + " " + version + "의 릴리스 기록이 이 PC의 보관소에 없습니다: "
                    + store.releaseDir(deploy.site(), version)
                    + " (그 버전의 릴리스 파일로 ./kasl release load를 먼저 실행하세요)");
        }
        // release load가 이미 거부하지만 보관소의 기록을 한 번 더 본다
        if (ReleaseRecord.testBuild(record)) {
            throw DeployArgs.die("검사용으로 만든 릴리스의 기록입니다(DIRTY·SKIP_BUILD 등). 태그한 커밋에서 다시 빌드해 release load 하세요: "
                    + store.releaseDir(deploy.site(), version));
        }
        String image = record.getOrDefault("IMAGE", "");
        if (!image.equals(deploy.image())) {
            throw DeployArgs.die("릴리스 기록의 이미지(" + orNone(image) + ")가 서버로 보낼 이미지와 다릅니다: " + deploy.image());
        }
        String imageId = record.getOrDefault("IMAGE_ID", "");
        if (!ReleaseRecord.SHA256.matcher(imageId)
                .matches() || !imageId.equals(pcImageId)) {
            throw DeployArgs.die("이 PC의 이미지 id가 릴리스 기록과 다릅니다: " + deploy.image() + " (" + pcImageId + ", 기록 "
                    + orNone(imageId) + "). 그 버전의 릴리스 파일로 ./kasl release load를 다시 실행하세요");
        }
        String dbImage = deploy.dbImage();
        if (dbImage == null) {
            return new ReleaseIds(imageId, null);
        }
        String recordedDbImage = record.getOrDefault("DB_IMAGE", "");
        if (!recordedDbImage.equals(dbImage)) {
            throw DeployArgs.die("릴리스 기록의 DB 이미지(" + orNone(recordedDbImage) + ")가 서버로 보낼 DB 이미지와 다릅니다: " + dbImage);
        }
        String dbImageId = record.getOrDefault("DB_IMAGE_ID", "");
        if (!ReleaseRecord.SHA256.matcher(dbImageId)
                .matches() || !dbImageId.equals(pcDbImageId)) {
            throw DeployArgs.die("이 PC의 DB 이미지 id가 릴리스 기록과 다릅니다: " + dbImage + " (" + pcDbImageId + ", 기록 "
                    + orNone(dbImageId) + "). 그 버전의 릴리스 파일로 ./kasl release load를 다시 실행하세요");
        }
        return new ReleaseIds(imageId, dbImageId);
    }

    private static String orNone(String value) {
        return value.isEmpty() ? "없음" : value;
    }
}
