import { type ComponentType, type ReactNode, useId } from 'react';
import { Link } from 'react-router';
import { createI18n } from '../i18n/dictionary.ts';
import { useT } from '../i18n/react.tsx';
import { useLocalePath } from '../routing/RouterShell.tsx';
import { Notice } from '../ui/Alert.tsx';
import { enDevGuide } from './messages/en.dev-guide.ts';
import { koDevGuide } from './messages/ko.dev-guide.ts';
import { standaloneLinkClass } from './parts.tsx';

const devGuideI18n = createI18n('ko', koDevGuide, { en: enDevGuide });

/** 첫 관리자 설정 링크가 담긴 파일 (`./kasl dev`가 만든다). 링크의 값은 화면에 보이지 않는다 */
const SETUP_LINK_FILE = 'build/run-dev/setup-link';

function Section({ title, children }: { title: string; children: ReactNode }) {
  const id = useId();
  return (
    <section aria-labelledby={id} className="flex flex-col gap-3">
      <h3 id={id} className="text-xl font-bold">
        {title}
      </h3>
      {children}
    </section>
  );
}

/** 명령 한 줄. 좁은 화면에서는 가로로 넘치지 않고 줄을 바꾼다 */
function CommandLine({ children }: { children: string }) {
  return (
    <p className="border-line bg-surface-raised rounded-card border px-3 py-2">
      <code className="wrap-anywhere">{children}</code>
    </p>
  );
}

/** 경로나 유형의 이름과 그 설명 */
function Terms({ items }: { items: readonly (readonly [name: string, text: string])[] }) {
  return (
    <dl className="flex flex-col gap-3">
      {items.map(([name, text]) => (
        <div key={name}>
          <dt className="font-bold">
            <code className="wrap-anywhere">{name}</code>
          </dt>
          <dd>{text}</dd>
        </div>
      ))}
    </dl>
  );
}

/**
 * 기본 첫 화면의 아래에 더하는 개발 안내를 만든다. 사이트를 막 만든 개발자가 다음에 할 일을 알게 한다.
 *
 * 개발 서버에서만 쓴다: Vite 플러그인이 만든 공개 앱(`public-app.ts`)이 `import.meta.env.DEV`일 때만 부르므로 배포하는
 * 빌드에서는 이 파일과 문구가 번들에서 빠진다. 다른 공개 화면 코드에서 가져오지 않는다(`kaslSuites()`가 번들에 없는지 본다).
 *
 * @param adminPath 개발 서버의 관리자 주소
 */
export function createDevHomeGuide({ adminPath }: { adminPath: string }): ComponentType {
  return function DevHomeGuide() {
    const t = useT(devGuideI18n);
    const to = useLocalePath();
    const id = useId();
    return (
      <section
        aria-labelledby={id}
        className="border-line mt-12 flex max-w-prose flex-col gap-8 border-t pt-8"
        data-kasl-dev-guide=""
      >
        <div className="flex flex-col gap-4">
          <h2 id={id} className="text-2xl font-bold">
            {t('kasl.shell.devGuide.title')}
          </h2>
          <Notice>{t('kasl.shell.devGuide.intro')}</Notice>
        </div>

        <Section title={t('kasl.shell.devGuide.admin.title')}>
          <p>{t('kasl.shell.devGuide.admin.first')}</p>
          <Terms
            items={[
              [`cat ${SETUP_LINK_FILE}`, 'macOS, Linux'],
              [`type ${SETUP_LINK_FILE.replaceAll('/', '\\')}`, 'Windows'],
            ]}
          />
          <p>{t('kasl.shell.devGuide.admin.after')}</p>
          <p>
            {/* 관리자 화면은 다른 앱이라 라우터의 링크가 아니다 */}
            <a href={adminPath} className={standaloneLinkClass}>
              {t('kasl.shell.devGuide.admin.link', { path: adminPath })}
            </a>
          </p>
        </Section>

        <Section title={t('kasl.shell.devGuide.feature.title')}>
          <p>{t('kasl.shell.devGuide.feature.body')}</p>
          <CommandLine>{t('kasl.shell.devGuide.feature.command')}</CommandLine>
          <p>{t('kasl.shell.devGuide.feature.windows')}</p>
          <Terms
            items={[
              ['post', t('kasl.shell.devGuide.feature.post')],
              ['ordered', t('kasl.shell.devGuide.feature.ordered')],
              ['page', t('kasl.shell.devGuide.feature.page')],
            ]}
          />
          <p>{t('kasl.shell.devGuide.feature.register')}</p>
          <ul className="flex list-disc flex-col gap-1 ps-6">
            {['frontend/src/site.ts', 'frontend/src/i18n.ts', 'frontend/test/kasl.test.ts'].map(
              (file) => (
                <li key={file}>
                  <code className="wrap-anywhere">{file}</code>
                </li>
              ),
            )}
          </ul>
        </Section>

        <Section title={t('kasl.shell.devGuide.change.title')}>
          <Terms
            items={[
              ['frontend/src/site.ts', t('kasl.shell.devGuide.change.site')],
              ['frontend/src/i18n.ts', t('kasl.shell.devGuide.change.i18n')],
            ]}
          />
        </Section>

        <Section title={t('kasl.shell.devGuide.more.title')}>
          <Terms
            items={[
              ['.claude/kasl/docs/site-guide/develop.md', t('kasl.shell.devGuide.more.develop')],
            ]}
          />
          <p>
            <Link to={to('/styleguide')} className={standaloneLinkClass}>
              {t('kasl.shell.devGuide.more.styleguide')}
            </Link>
          </p>
        </Section>
      </section>
    );
  };
}
