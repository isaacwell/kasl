/**
 * {@code check deploy}: 서버 파일의 정적 검사. 검사하는 서버 스크립트({@code infra/server/host}, {@code container}, {@code server},
 * {@code tools}, {@code lib/common.sh}, {@code restore})는 bash이고, 이 패키지는 그것을 부르고 결과를 본다.
 *
 * <p>
 * 작업 폴더는 리눅스 검사 컨테이너의 볼륨(리눅스 파일 시스템)에 두고 이 PC의 폴더를 컨테이너에 마운트하지 않는다: Windows에서 마운트한 폴더는 리눅스의 경로와 권한을 잃는다. 컨테이너 안의 경로는
 * {@code BoxPath}, 읽고 쓰기는 {@code Checker}의 인스턴스 메소드로 한다(자세히는 {@code Checker}).
 */
@NullMarked
package dev.isaacwell.kasl.repotools.checkdeploy;

import org.jspecify.annotations.NullMarked;
