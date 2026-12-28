package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.LaunchStepContractTest;
import dev.isaacwell.kasl.testapp.TestApplication;

/**
 * 코어의 사이트 공개 준비 단계가 계약(문구 두 언어, 법정 단계의 근거)을 지키는지.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class CoreLaunchStepContractTest extends LaunchStepContractTest {
}
