package dev.isaacwell.kasl.devtools.release;

import java.io.PrintStream;
import java.nio.file.Path;

import dev.isaacwell.kasl.devtools.core.Context;

/**
 * {@link ReleaseExtension#build}가 받는 릴리스 빌드의 값.
 *
 * @param context
 *            명령의 Context(환경 변수, 정리 목록)
 * @param root
 *            사이트 루트
 * @param site
 *            사이트 코드
 * @param version
 *            릴리스 버전(태그에서 {@code v}를 뗀 것)
 * @param outDir
 *            이미지 파일을 두는 폴더(절대 경로)
 * @param outDirName
 *            알림에 쓰는 폴더 이름(사이트 루트에 대해, 예: {@code release})
 * @param platform
 *            앱 이미지의 CPU 종류(예: {@code linux/amd64})
 * @param tempDir
 *            빌드 문맥을 둘 임시 폴더(끝나면 지운다). 확장은 그 아래 자기 이름의 폴더를 쓴다
 * @param containers
 *            이미지 빌드·저장
 * @param err
 *            경고를 찍는 곳
 */
public record ReleaseBuild(Context context, Path root, String site, String version, Path outDir, String outDirName,
        String platform, Path tempDir, Containers containers, PrintStream err) {
}
