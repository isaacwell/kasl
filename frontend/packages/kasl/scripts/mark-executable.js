// 명령줄 도구(bin)에 실행 권한을 준다. tsc가 만든 파일에는 실행 권한이 없다.
import { chmodSync } from 'node:fs';

chmodSync(new URL('../dist/cli/contrast.js', import.meta.url), 0o755);
