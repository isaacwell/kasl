// `link-demo-site.js`의 링크 계획. `npm run test:scripts`(`npm test`·`npm run check`에 들어 있다)로 돈다.
// Windows의 정션은 리눅스에서 실제로 만들어 볼 수 없으므로 경로 계산만 본다.
import assert from 'node:assert/strict';
import { describe, it } from 'node:test';

import { linkPlan, pointsTo } from './link-demo-site.js';

describe('linkPlan', () => {
  it('리눅스·macOS는 상대 경로의 디렉터리 심볼릭 링크를 만든다', () => {
    for (const platform of ['linux', 'darwin']) {
      const plan = linkPlan('/work/kasl/frontend', platform);

      assert.deepEqual(plan, {
        link: '/work/kasl/examples/demo-site/frontend/node_modules',
        target: '../../../frontend/node_modules',
        type: 'dir',
      });
    }
  });

  it('Windows는 절대 경로를 가리키는 정션을 만든다(관리자 권한·개발자 모드가 필요 없다)', () => {
    const plan = linkPlan('C:\\src\\kasl\\frontend', 'win32');

    assert.deepEqual(plan, {
      link: 'C:\\src\\kasl\\examples\\demo-site\\frontend\\node_modules',
      target: 'C:\\src\\kasl\\frontend\\node_modules',
      type: 'junction',
    });
  });
});

describe('pointsTo', () => {
  it('리눅스는 링크 값이 계획한 상대 경로와 글자 그대로 같아야 한다', () => {
    const plan = linkPlan('/work/kasl/frontend', 'linux');

    assert.equal(pointsTo('../../../frontend/node_modules', plan, 'linux'), true);
    assert.equal(pointsTo('/work/other/frontend/node_modules', plan, 'linux'), false);
  });

  it('Windows는 정션이 돌려주는 끝 구분자·장치 접두어·대소문자 차이를 같은 대상으로 본다', () => {
    const plan = linkPlan('C:\\src\\kasl\\frontend', 'win32');

    assert.equal(pointsTo('C:\\src\\kasl\\frontend\\node_modules\\', plan, 'win32'), true);
    assert.equal(pointsTo('\\\\?\\c:\\SRC\\kasl\\frontend\\node_modules', plan, 'win32'), true);
    assert.equal(pointsTo('..\\..\\..\\frontend\\node_modules', plan, 'win32'), true);
    assert.equal(pointsTo('C:\\src\\other\\frontend\\node_modules', plan, 'win32'), false);
  });
});
