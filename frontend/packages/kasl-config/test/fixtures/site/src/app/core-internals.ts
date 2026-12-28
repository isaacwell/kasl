// 위반 견본: 코어의 공개 진입점 밖의 경로를 가져온다 (줄마다 하나씩, 모두 다섯)
// eslint-disable-next-line kasl/no-core-internals -- 위반 견본: 패키지 이름만
import '@isaacwell/kasl';
// eslint-disable-next-line kasl/no-core-internals -- 위반 견본: 소스 경로
import '@isaacwell/kasl/src/api/index.ts';
// eslint-disable-next-line kasl/no-core-internals -- 위반 견본: 빌드 결과 경로
import '@isaacwell/kasl/dist/headless/index.js';
// eslint-disable-next-line kasl/no-core-internals -- 위반 견본: 설치된 패키지를 상대 경로로
import '../../node_modules/@isaacwell/kasl/dist/api/index.js';
// eslint-disable-next-line kasl/no-core-internals -- 위반 견본: 저장소의 코어 소스를 상대 경로로
import '../../../../../../kasl/src/api/index.ts';
