package org.example.demo.clubroom;

import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.LaunchStepContractTest;
import org.example.demo.DemoApplication;

/**
 * 모임방을 켠 데모의 공개 준비 단계: 이름과 이유의 문구가 한국어와 영어로 있는지 본다.
 */
@KaslIntegrationTest(classes = DemoApplication.class, properties = ClubRoomFeature.ENABLED + "=true")
class ClubRoomLaunchStepContractTest extends LaunchStepContractTest {
}
