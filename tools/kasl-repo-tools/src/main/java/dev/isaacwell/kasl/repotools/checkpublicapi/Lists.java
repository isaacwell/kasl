package dev.isaacwell.kasl.repotools.checkpublicapi;

import java.util.List;

/**
 * 사이트용 API의 세 목록.
 *
 * @param java
 *            Java 타입과 멤버({@link PublicApiJava})
 * @param frontend
 *            프론트 패키지의 진입점과 export({@code frontend/packages/kasl/scripts/list-exports.js})
 * @param settings
 *            {@code kasl.*} 설정({@link PublicApiSettings})
 */
record Lists(List<String> java, List<String> frontend, List<String> settings) {

    Lists {
        java = List.copyOf(java);
        frontend = List.copyOf(frontend);
        settings = List.copyOf(settings);
    }

    /** 줄 수({@code Java 10줄, 프론트 3줄, 설정 2줄}). */
    String counts() {
        return "Java " + java.size() + "줄, 프론트 " + frontend.size() + "줄, 설정 " + settings.size() + "줄";
    }
}
