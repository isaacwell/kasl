package org.example.demo.clubroom;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 모임방 기능의 설정 파일 값.
 *
 * @param enabled
 *            이 기능을 사용하는지
 */
@ConfigurationProperties("demo.club-room")
public record ClubRoomProperties(boolean enabled) {
}
