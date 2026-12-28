package dev.isaacwell.kasl.moderation;

import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.LaunchStepContractTest;

/**
 * 신고 모듈이 더하는 사이트 공개 준비 단계(저작권 수령인)가 계약을 지키는지.
 */
@KaslIntegrationTest(classes = ModerationTestApplication.class)
class ModerationLaunchStepContractTest extends LaunchStepContractTest {
}
