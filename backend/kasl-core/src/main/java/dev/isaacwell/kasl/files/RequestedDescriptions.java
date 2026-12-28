package dev.isaacwell.kasl.files;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 설명 요청 상태({@link AltState#REQUESTED})의 이미지가 연결된 글 하나.
 *
 * @param owner
 *            글
 * @param images
 *            설명을 기다리는 이미지의 수
 */
@ModuleApi
public record RequestedDescriptions(Owner owner, int images) {
}
