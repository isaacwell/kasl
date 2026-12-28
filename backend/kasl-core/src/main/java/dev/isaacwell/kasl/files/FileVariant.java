package dev.isaacwell.kasl.files;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 이미지의 크기별 사본 한 개 ({@code kasl.file_variant}).
 *
 * @param name
 *            사본 이름(폭 {@code 480}, {@code 960} … 또는 {@code og})
 * @param storageKey
 *            저장 경로
 * @param width
 *            가로(px)
 * @param height
 *            세로(px)
 * @param sizeBytes
 *            크기
 */
@ModuleApi
public record FileVariant(String name, String storageKey, int width, int height, long sizeBytes) {
}
