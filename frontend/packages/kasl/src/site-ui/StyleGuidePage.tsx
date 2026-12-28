import { type ReactNode, useId, useState } from 'react';
import { useSite } from '../site/context.tsx';
import { Accordion } from '../ui/Accordion.tsx';
import { FieldErrorIcon, errorClass } from '../ui/form.tsx';
import { Tabs } from '../ui/Tabs.tsx';
import { ConfirmDialog } from './ConfirmDialog.tsx';
import { useSiteUiT } from './messages/index.ts';
import {
  Loading,
  PageNav,
  PageTitle,
  primaryButtonClass,
  inputClass,
  linkClass,
  subtleButtonClass,
} from './parts.tsx';

/** 글자·배경 조합. `tokens.css`의 `@contrast` 선언과 같은 짝이다 */
const SWATCHES = [
  'bg-surface text-text',
  'bg-surface text-text-muted',
  'bg-surface-raised text-text',
  'bg-surface-raised text-text-muted',
  'bg-surface text-link',
  'bg-surface text-danger',
  'bg-surface text-success',
  'bg-primary text-on-primary',
] as const;

function Section({ title, children }: { title: string; children: ReactNode }) {
  const id = useId();
  return (
    <section aria-labelledby={id} className="border-line flex flex-col gap-4 border-t pt-6">
      <h2 id={id} className="text-2xl font-bold">
        {title}
      </h2>
      {children}
    </section>
  );
}

/** 확인 대화상자의 견본. 실제로 지우는 것은 없다 */
function ConfirmDialogSample() {
  const t = useSiteUiT();
  const [open, setOpen] = useState(false);
  const close = () => {
    setOpen(false);
  };
  return (
    <p>
      <button
        type="button"
        className={subtleButtonClass}
        onClick={() => {
          setOpen(true);
        }}
      >
        {t('kasl.shell.styleguide.components.confirm.open')}
      </button>
      <ConfirmDialog
        open={open}
        danger
        title={t('kasl.shell.styleguide.components.confirm.title')}
        description={t('kasl.shell.styleguide.components.confirm.body')}
        confirmLabel={t('kasl.shell.styleguide.components.confirm.action')}
        busy={false}
        error={null}
        onConfirm={close}
        onCancel={close}
      />
    </p>
  );
}

/**
 * 사이트 스타일 가이드 (`/styleguide`). 개발 서버에서만 열린다(`createSitePublicApp`이 개발 서버에서만 라우트를 더한다).
 * 지금 토큰 값으로 그린 색 조합, 글자, 누르는 요소, 상태 화면, 기본 UI 부품(`@isaacwell/kasl/ui`), 이미지 슬롯을 한 화면에 모았다.
 * 토큰(`src/ui/tokens.css`)이나 부품을 고치면 여기서 먼저 확인한다.
 */
export function StyleGuidePage() {
  const t = useSiteUiT();
  const { config } = useSite();
  const inputId = useId();
  const invalidId = useId();
  const messageId = useId();
  return (
    <div className="flex flex-col gap-8">
      <PageTitle lead={t('kasl.shell.styleguide.lead')}>
        {t('kasl.shell.styleguide.title')}
      </PageTitle>

      <Section title={t('kasl.shell.styleguide.colors')}>
        <ul className="grid gap-2 sm:grid-cols-2 lg:grid-cols-4">
          {SWATCHES.map((swatch) => (
            <li key={swatch} className={`border-line-strong rounded-card border p-4 ${swatch}`}>
              <p className="font-bold">{t('kasl.shell.styleguide.colors.sample')}</p>
              <code>{swatch}</code>
            </li>
          ))}
        </ul>
      </Section>

      <Section title={t('kasl.shell.styleguide.type')}>
        <p className="text-3xl leading-tight font-bold">
          {t('kasl.shell.styleguide.type.heading')}
        </p>
        <p className="max-w-prose">{t('kasl.shell.styleguide.type.body')}</p>
        <p className="text-text-muted">{t('kasl.shell.styleguide.type.muted')}</p>
        <p>
          <a href="#main" className={linkClass}>
            {t('kasl.shell.styleguide.type.link')}
          </a>
        </p>
      </Section>

      <Section title={t('kasl.shell.styleguide.controls')}>
        <div className="flex flex-wrap gap-2">
          <button type="button" className={primaryButtonClass}>
            {t('kasl.shell.styleguide.controls.primary')}
          </button>
          <button type="button" className={subtleButtonClass}>
            {t('kasl.shell.styleguide.controls.subtle')}
          </button>
        </div>
        <div className="flex max-w-prose flex-col gap-1">
          <label htmlFor={inputId} className="font-bold">
            {t('kasl.shell.styleguide.controls.input')}
          </label>
          <input id={inputId} type="text" className={inputClass} />
        </div>
        <div className="flex max-w-prose flex-col gap-1">
          <label htmlFor={invalidId} className="font-bold">
            {t('kasl.shell.styleguide.controls.invalid')}
          </label>
          <input
            id={invalidId}
            type="text"
            className={inputClass}
            aria-invalid="true"
            aria-describedby={messageId}
          />
          <p id={messageId} className={errorClass}>
            <FieldErrorIcon />
            {t('kasl.shell.styleguide.controls.invalidMessage')}
          </p>
        </div>
      </Section>

      <Section title={t('kasl.shell.styleguide.states')}>
        <div className="border-line rounded-card border p-4">
          <Loading />
        </div>
      </Section>

      <Section title={t('kasl.shell.styleguide.pagination')}>
        <PageNav page={3} pageCount={12} hrefOf={(page) => `?page=${String(page)}`} />
      </Section>

      <Section title={t('kasl.shell.styleguide.components')}>
        <p className="text-text-muted">{t('kasl.shell.styleguide.components.lead')}</p>
        <Accordion
          headingLevel={3}
          items={[
            {
              id: 'when',
              title: t('kasl.shell.styleguide.components.q1'),
              content: <p>{t('kasl.shell.styleguide.components.a1')}</p>,
            },
            {
              id: 'who',
              title: t('kasl.shell.styleguide.components.q2'),
              content: <p>{t('kasl.shell.styleguide.components.a2')}</p>,
            },
          ]}
        />
        <Tabs
          label={t('kasl.shell.styleguide.components.tabs')}
          items={[
            {
              id: 'about',
              label: t('kasl.shell.styleguide.components.tab1'),
              panel: <p>{t('kasl.shell.styleguide.components.panel1')}</p>,
            },
            {
              id: 'directions',
              label: t('kasl.shell.styleguide.components.tab2'),
              panel: <p>{t('kasl.shell.styleguide.components.panel2')}</p>,
            },
          ]}
        />
        <ConfirmDialogSample />
      </Section>

      <Section title={t('kasl.shell.styleguide.slots')}>
        <div className="overflow-x-auto">
          <table className="border-line w-full border text-start">
            <caption className="text-text-muted mb-2 text-start">
              {t('kasl.shell.styleguide.slots.caption')}
            </caption>
            <thead>
              <tr className="bg-surface-raised">
                <th scope="col" className="border-line border p-2 text-start">
                  {t('kasl.shell.styleguide.slots.name')}
                </th>
                <th scope="col" className="border-line border p-2 text-start">
                  {t('kasl.shell.styleguide.slots.displayWidth')}
                </th>
                <th scope="col" className="border-line border p-2 text-start">
                  {t('kasl.shell.styleguide.slots.variants')}
                </th>
                <th scope="col" className="border-line border p-2 text-start">
                  {t('kasl.shell.styleguide.slots.aspect')}
                </th>
              </tr>
            </thead>
            <tbody>
              {Object.entries(config.imageSlots).map(([name, slot]) => (
                <tr key={name}>
                  <th scope="row" className="border-line border p-2 text-start">
                    <code>{name}</code>
                  </th>
                  <td className="border-line border p-2">{`${String(slot.displayWidth)}px`}</td>
                  <td className="border-line border p-2">{slot.variants.join(', ')}</td>
                  <td className="border-line border p-2">
                    {slot.aspect ?? t('kasl.shell.styleguide.slots.anyAspect')}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </Section>
    </div>
  );
}
