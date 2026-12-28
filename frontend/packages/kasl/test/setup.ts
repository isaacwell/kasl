import { configure } from '@testing-library/dom';

// findBy*·waitFor의 상한을 늘린다. 조건이 맞는 순간 끝나므로 늘려도 통과하는 테스트는 느려지지 않는다.
// 관리자 화면은 페이지 모듈을 늦게 불러오고(lazy) 첫 변환·실행이 CPU를 쓰므로, 검사를 여럿 함께 돌리면
// 기본값(1초)을 넘길 수 있다. 테스트 하나의 시간(testTimeout)보다는 짧게 둔다
configure({ asyncUtilTimeout: 15_000 });
