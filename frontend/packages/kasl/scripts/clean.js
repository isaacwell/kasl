// 이전 빌드 결과를 지운다. 지워진 소스의 산출물이 패키지에 남지 않게 한다.
import { rmSync } from 'node:fs';

rmSync(new URL('../dist', import.meta.url), { recursive: true, force: true });
