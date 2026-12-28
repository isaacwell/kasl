package dev.isaacwell.kasl.security;

/**
 * 다시 잠그기 한 번의 결과({@link RekeyTarget#rekey}).
 *
 * @param resealed
 *            지금 마스터 키로 다시 잠근 행의 수
 * @param unopenable
 *            예전 키가 설정에 있는데도 풀리지 않아 그대로 둔 행의 수(깨졌거나 다른 자리의 값)
 */
public record RekeyResult(int resealed, int unopenable) {
}
