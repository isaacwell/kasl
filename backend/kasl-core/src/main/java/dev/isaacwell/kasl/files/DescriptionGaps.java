package dev.isaacwell.kasl.files;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 한 글에 연결된 이미지 가운데 설명이 끝나지 않은 것의 수. 공개 전 검사가 쓴다.
 *
 * @param requested
 *            설명 요청 상태({@link AltState#REQUESTED})인 이미지 연결 수
 * @param undecided
 *            설명 상태를 아직 정하지 않은 이미지 연결 수
 */
@ModuleApi
public record DescriptionGaps(int requested, int undecided) {

    /**
     * 공개를 막아야 하는지: 설명이 끝나지 않은 이미지가 하나라도 있다.
     */
    public boolean blocksPublishing() {
        return requested + undecided > 0;
    }
}
