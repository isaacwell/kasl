import { type ReactNode, useState } from 'react';
import {
  ActionStatus,
  AdminDialog,
  AdminForm,
  AdminTabs,
  Button,
  CheckboxField,
  ConfirmDialog,
  DashboardOverview,
  DataTable,
  type DataTableSort,
  EmptyState,
  ErrorState,
  IconButton,
  type KnownStatus,
  LinkButton,
  LoadingState,
  Notice,
  PageHeader,
  RadioGroupField,
  ReasonDialog,
  ReauthPrompt,
  ReorderList,
  SelectField,
  SessionTimeoutWarning,
  Status,
  StatusBadge,
  SwitchField,
  TextAreaField,
  TextField,
  TextLink,
  ThemeSelect,
  buttonClass,
  icons,
  useActionStatus,
  useForm,
  useNotify,
  useShowFailure,
} from '../src/admin/index.ts';
import {
  Accordion,
  Carousel,
  Disclosure,
  NavMenu,
  Pagination,
  type PublicImage,
} from '../src/headless/index.ts';
import { UploadSection } from './UploadSection.tsx';
import { Gallery } from '../src/site/Gallery.tsx';
import { PopupZone } from '../src/site/PopupZone.tsx';

/** 한 묶음의 부품을 제목과 함께 보인다 */
function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section className="border-line mb-10 border-b pb-8" data-section={title}>
      <h2 className="mb-4 text-xl font-bold">{title}</h2>
      <div className="flex flex-col gap-4">{children}</div>
    </section>
  );
}

function Row({ children }: { children: ReactNode }) {
  return <div className="flex flex-wrap items-center gap-3">{children}</div>;
}

interface Post {
  id: string;
  title: string;
  author: string;
  status: KnownStatus;
  date: string;
}

const STATUSES: readonly KnownStatus[] = [
  'draft',
  'scheduled',
  'published',
  'hidden',
  'trashed',
  'altRequested',
  'quarantined',
  'locked',
];

const POSTS: readonly Post[] = Array.from({ length: 12 }, (_, index) => ({
  id: String(index + 1),
  title: `${index + 1}월 정기 모임 안내`,
  author: index % 2 === 0 ? '김하늘' : '이바다',
  status: STATUSES[index % 4] ?? 'draft',
  date: `2026-${String(index + 1).padStart(2, '0')}-05`,
}));

const PAGE_SIZE = 5;

function TableDemo({ caption, rows }: { caption: string; rows: readonly Post[] }) {
  const notify = useNotify();
  const [sort, setSort] = useState<DataTableSort>({ column: 'date', direction: 'descending' });
  const [selected, setSelected] = useState<ReadonlySet<string>>(new Set());
  const [page, setPage] = useState(1);

  const sorted = [...rows].sort((a, b) => {
    const key = sort.column as 'title' | 'date';
    const order = a[key].localeCompare(b[key], 'ko', { numeric: true });
    return sort.direction === 'ascending' ? order : -order;
  });
  const pageRows = sorted.slice((page - 1) * PAGE_SIZE, page * PAGE_SIZE);

  return (
    <DataTable
      caption={caption}
      summary="제목, 작성자, 공개 상태, 작성일 순서입니다. 제목과 작성일로 정렬할 수 있습니다."
      columns={[
        { id: 'title', header: '제목', cell: (row) => row.title, sortable: true, rowHeader: true },
        { id: 'author', header: '작성자', cell: (row) => row.author },
        { id: 'status', header: '공개 상태', cell: (row) => <Status status={row.status} /> },
        { id: 'date', header: '작성일', cell: (row) => row.date, sortable: true },
      ]}
      rows={pageRows}
      getRowId={(row) => row.id}
      getRowName={(row) => row.title}
      sort={sort}
      onSortChange={(next) => {
        setSort(next);
        setPage(1);
      }}
      selection={{ selected, onChange: setSelected }}
      rowActions={(row) => [
        {
          id: 'edit',
          label: '수정',
          onSelect: () => {
            notify(`${row.title}: 수정 화면을 여는 자리입니다.`, { tone: 'info' });
          },
        },
        {
          id: 'hide',
          label: '숨김',
          onSelect: () => {
            notify(`${row.title}: 숨김으로 바꿨습니다.`);
          },
        },
        {
          id: 'delete',
          label: '휴지통으로 (권한 없음)',
          onSelect: () => undefined,
          disabled: true,
        },
      ]}
      pagination={{
        page,
        pageCount: Math.ceil(rows.length / PAGE_SIZE),
        onPageChange: setPage,
      }}
      empty={
        <EmptyState
          title="아직 공지가 없습니다"
          description="첫 공지를 써 보세요."
          action={
            <LinkButton to="/notices" variant="primary">
              새 공지
            </LinkButton>
          }
        />
      }
    />
  );
}

interface ProfileValues {
  name: string;
  email: string;
  role: string;
  memo: string;
  channel: string;
  agree: boolean;
}

function FormDemo() {
  const notify = useNotify();
  const [autoSave, setAutoSave] = useState(true);
  const form = useForm<ProfileValues>({
    initialValues: { name: '', email: '', role: 'editor', memo: '', channel: '', agree: false },
    validate: (values) => ({
      ...(values.name.trim() === '' ? { name: '이름을 입력해 주세요.' } : {}),
      ...(/^\S+@\S+\.\S+$/.test(values.email)
        ? {}
        : { email: '메일 주소 형식이 아닙니다. 예: name@example.org 처럼 입력해 주세요.' }),
      ...(values.channel === '' ? { channel: '알림을 받을 방법을 하나 골라 주세요.' } : {}),
      ...(values.agree ? {} : { agree: '안내를 확인했으면 체크해 주세요.' }),
    }),
    onSubmit: () => {
      notify('저장했습니다.');
      return undefined;
    },
  });

  return (
    // eslint-disable-next-line kasl/form-leave-guard -- 부품의 모양을 보이는 예시라 잃을 글이 없다
    <AdminForm className="max-w-xl" aria-label="계정 정보 예시" onSubmit={form.handleSubmit}>
      <TextField label="이름" required autoComplete="name" {...form.field('name')} />
      <TextField
        label="메일 주소"
        type="email"
        required
        autoComplete="email"
        help="초대 메일과 보안 알림을 이 주소로 보냅니다."
        {...form.field('email')}
      />
      <SelectField
        label="역할"
        options={[
          { value: 'editor', label: '편집자' },
          { value: 'manager', label: '운영자' },
          { value: 'viewer', label: '열람자' },
        ]}
        {...form.field('role')}
      />
      <TextAreaField label="메모" help="다른 관리자에게만 보입니다." {...form.field('memo')} />
      <RadioGroupField
        label="알림 받는 방법"
        required
        options={[
          { value: 'mail', label: '이메일' },
          { value: 'dashboard', label: '대시보드에서만', help: '이메일을 보내지 않습니다.' },
        ]}
        {...form.field('channel')}
      />
      <CheckboxField label="개인정보 처리 안내를 확인했습니다" required {...form.field('agree')} />
      <SwitchField
        label="작성 중인 글 자동 저장"
        help="누르면 바로 적용됩니다."
        value={autoSave}
        onChange={setAutoSave}
      />
      <Row>
        <Button type="submit" variant="primary">
          저장
        </Button>
        <Button
          onClick={() => {
            form.reset();
          }}
        >
          처음으로
        </Button>
      </Row>
    </AdminForm>
  );
}

function DialogDemo() {
  const notify = useNotify();
  const [open, setOpen] = useState<'plain' | 'confirm' | 'reason' | 'reauth' | 'session' | null>(
    null,
  );
  const [reauthTried, setReauthTried] = useState(false);
  const close = () => {
    setOpen(null);
  };
  return (
    <>
      <Row>
        <Button
          onClick={() => {
            setOpen('plain');
          }}
        >
          대화상자 열기
        </Button>
        <Button
          onClick={() => {
            setOpen('confirm');
          }}
        >
          영구 삭제 확인 열기
        </Button>
        <Button
          onClick={() => {
            setOpen('reason');
          }}
        >
          사유 입력 열기
        </Button>
        <Button
          onClick={() => {
            setOpen('reauth');
          }}
        >
          재인증 요청 열기
        </Button>
        <Button
          onClick={() => {
            setOpen('session');
          }}
        >
          세션 만료 경고 미리 보기
        </Button>
      </Row>
      {open === 'session' && (
        <p className="text-text-muted">
          예시는 시간을 줄였습니다: 5초 뒤 예고, 10초 뒤 경고, 40초 뒤 만료.
        </p>
      )}

      <AdminDialog
        open={open === 'plain'}
        onClose={close}
        title="공지 미리 보기"
        description="공개 화면에 보이는 모습입니다."
        footer={<Button onClick={close}>닫기</Button>}
      >
        <p>대화상자는 버튼을 눌러 열 때만 씁니다. 페이지를 열 때 저절로 띄우지 않습니다.</p>
      </AdminDialog>
      <ConfirmDialog
        open={open === 'confirm'}
        danger
        title="공지 3건을 영구 삭제할까요?"
        description="휴지통의 공지 3건과 첨부 파일을 영구 삭제합니다. 되돌릴 수 없습니다."
        confirmLabel="영구 삭제"
        onCancel={close}
        onConfirm={() => {
          close();
          notify('공지 3건을 영구 삭제했습니다.');
        }}
      />
      <ReasonDialog
        open={open === 'reason'}
        title="접속 기록 다운로드"
        description="접속 기록 124건을 CSV 파일로 다운로드합니다. 개인정보가 들어 있습니다."
        confirmLabel="다운로드"
        reasonExample="예: 정기 점검 자료로 제출"
        onCancel={close}
        onConfirm={(reason) => {
          close();
          notify(`다운로드를 시작했습니다. 사유: ${reason}`);
        }}
      />
      <ReauthPrompt
        open={open === 'reauth'}
        onCancel={close}
        onReauth={() => {
          // 견본: 처음에는 실패, 다시 누르면 성공
          if (!reauthTried) {
            setReauthTried(true);
            return Promise.reject(new Error('실패 (테스트)'));
          }
          return Promise.resolve();
        }}
        onSuccess={() => {
          close();
          setReauthTried(false);
          notify('본인 확인을 마쳤습니다.');
        }}
      />
      {open === 'session' && (
        <SessionTimeoutWarning
          idleTimeout={40_000}
          noticeBefore={35_000}
          warningBefore={30_000}
          keepAlive={() => Promise.resolve()}
          onLogin={close}
        />
      )}
    </>
  );
}

function NotifyDemo() {
  const notify = useNotify();
  return (
    <Row>
      <Button
        onClick={() => {
          notify('저장했습니다.');
        }}
      >
        저장 알림 보내기
      </Button>
    </Row>
  );
}

const FAILED_REASON = '연결을 확인하고 다시 시도해 주세요.';

/** 실패를 보이는 세 곳: 버튼 아래 상태 줄, 오류 대화상자, 열려 있는 대화상자 안 */
function FailureDemo() {
  const status = useActionStatus();
  const showFailure = useShowFailure();
  const [asking, setAsking] = useState(false);
  return (
    <>
      <div>
        <Button
          onClick={() => {
            status.fail(FAILED_REASON);
          }}
        >
          상태 줄이 있는 저장
        </Button>
        <ActionStatus state={status.state} className="mt-2" />
      </div>
      <Row>
        <Button
          onClick={() => {
            showFailure(FAILED_REASON);
          }}
        >
          상태 줄이 없는 처리
        </Button>
        <Button
          onClick={() => {
            setAsking(true);
          }}
        >
          확인을 받는 삭제
        </Button>
      </Row>
      <ConfirmDialog
        open={asking}
        title="공지를 삭제할까요?"
        description="삭제하면 되돌릴 수 없습니다."
        confirmLabel="삭제"
        danger
        onConfirm={() => {
          showFailure(FAILED_REASON);
        }}
        onCancel={() => {
          setAsking(false);
        }}
      />
    </>
  );
}

interface MenuEntry {
  id: string;
  name: string;
}

function ReorderDemo() {
  const [items, setItems] = useState<readonly MenuEntry[]>([
    { id: 'about', name: '소개' },
    { id: 'notice', name: '공지사항' },
    { id: 'event', name: '행사' },
    { id: 'contact', name: '오시는 길' },
  ]);
  return (
    <ReorderList
      label="메뉴 순서"
      items={items}
      getId={(item) => item.id}
      getName={(item) => item.name}
      onReorder={setItems}
    />
  );
}

const SAMPLE_IMAGE: PublicImage = {
  url: '/sample-1440.svg',
  width: 1440,
  height: 960,
  variants: [{ width: 480, url: '/sample-480.svg' }],
  alt: '봄 정기 모임 단체 사진',
  longDescription: null,
  focalPoint: { x: 0.5, y: 0.4 },
};

const HEADLESS_BUTTON = buttonClass('secondary', 'sm');

function HeadlessDemo() {
  const [page, setPage] = useState(3);
  return (
    <>
      <p className="text-text-muted">
        공개 화면용 부품은 모양이 없습니다. 여기서는 동작을 확인하려고 관리자 버튼 모양만
        입혔습니다.
      </p>
      <NavMenu
        label="예시 사이트 메뉴"
        classNames={{
          list: 'flex flex-wrap gap-2',
          item: 'relative',
          button: HEADLESS_BUTTON,
          link: `${HEADLESS_BUTTON} aria-[current=page]:font-bold aria-[current=page]:underline`,
          submenu: 'mt-1 flex flex-col gap-1 ps-4',
        }}
        items={[
          { id: 'home', label: '처음', href: '#home' },
          {
            id: 'about',
            label: '소개',
            children: [
              { id: 'greeting', label: '인사말', href: '#greeting', current: true },
              {
                id: 'history',
                label: '연혁',
                href: '#history',
                children: [{ id: 'history-2020', label: '2020년대', href: '#history-2020' }],
              },
            ],
          },
          {
            id: 'news',
            label: '소식',
            children: [{ id: 'notice', label: '공지사항', href: '#notice' }],
          },
        ]}
      />
      <Disclosure
        summary="이미지 내용 글로 보기"
        buttonClassName={HEADLESS_BUTTON}
        panelClassName="mt-2"
      >
        <p>포스터의 글자를 모두 옮긴 글이 여기에 나옵니다.</p>
      </Disclosure>
      <Accordion
        headingLevel={3}
        multiple={false}
        classNames={{ button: `${HEADLESS_BUTTON} w-full justify-start`, panel: 'p-3' }}
        items={[
          {
            id: 'q1',
            title: '회원 가입은 어떻게 하나요?',
            content: <p>가입 신청서를 내면 됩니다.</p>,
          },
          { id: 'q2', title: '회비는 얼마인가요?', content: <p>연 3만 원입니다.</p> },
          { id: 'q3', title: '모임 장소는 어디인가요?', content: <p>본관 2층 회의실입니다.</p> },
        ]}
      />
      <Pagination
        page={page}
        pageCount={12}
        label="예시 쪽 이동"
        getHref={(target) => `#page-${target}`}
        onPageChange={setPage}
        classNames={{
          list: 'flex flex-wrap items-center gap-2',
          link: `${HEADLESS_BUTTON} aria-[current=page]:border-2 aria-[current=page]:font-bold aria-[current=page]:underline`,
          gap: 'px-1',
        }}
      />
      <Carousel
        label="주요 소식"
        items={['봄 정기 모임 안내', '회관 공사 일정', '새 임원 소개']}
        getKey={(item) => item}
        renderItem={(item) => <p className="py-4 text-lg font-bold">{item}</p>}
        classNames={{
          root: 'border-line-strong rounded-card border p-3',
          controls: 'flex flex-wrap items-center gap-2',
          button: HEADLESS_BUTTON,
        }}
      />
      <PopupZone
        title="새 소식"
        headingLevel={3}
        placement="content"
        items={[
          {
            id: 1,
            title: '홈페이지 점검 안내',
            text: '12월 3일 새벽 2시부터 4시까지',
            href: '#popup-1',
          },
          {
            id: 2,
            title: '후원 안내',
            text: '후원 방법이 바뀌었습니다.',
            href: 'https://example.org/',
            newWindow: true,
          },
        ]}
        classNames={{
          root: 'border-line-strong rounded-card border p-3',
          heading: 'mb-2 font-bold',
          controls: 'flex flex-wrap items-center gap-2',
          button: HEADLESS_BUTTON,
          link: 'text-link inline-flex min-h-6 flex-wrap items-center gap-1 underline',
          all: 'mt-2',
          allButton: HEADLESS_BUTTON,
          allList: 'mt-2 flex flex-col gap-1',
        }}
      />
      <Gallery
        thumbnailSizes="160px"
        items={[
          { id: 1, image: SAMPLE_IMAGE, caption: '2026년 봄 정기 모임' },
          { id: 2, image: { ...SAMPLE_IMAGE, alt: '회관 앞에서 찍은 사진' } },
        ]}
        classNames={{
          list: 'flex flex-wrap gap-3',
          thumbnail:
            'rounded-card border-line-strong block w-40 cursor-pointer overflow-hidden border',
          thumbnailImage: 'aspect-square w-full',
          backdrop: 'bg-backdrop fixed inset-0 z-50 flex items-center justify-center p-4',
          dialog:
            'bg-surface text-text rounded-card border-line-strong max-h-full w-full max-w-2xl overflow-auto border p-4',
          title: 'mb-2 text-xl font-bold',
          figure: 'my-3',
          image: 'h-auto w-full',
          controls: 'flex gap-2',
          button: HEADLESS_BUTTON,
        }}
      />
    </>
  );
}

/**
 * 스타일 가이드: 관리자 부품을 지금 토큰으로 한 화면에 보여 주는 개발 전용 페이지 (Storybook 대신).
 * E2E(axe, 키보드 시나리오, 24×24px, 구조 스냅샷)가 이 페이지를 검사한다.
 */
export function StyleGuide() {
  return (
    <>
      <PageHeader
        title="스타일 가이드"
        description="관리자 부품을 지금 토큰으로 보여 주는 개발 전용 화면입니다."
        actions={
          <LinkButton to="/notices" variant="primary">
            새 공지
          </LinkButton>
        }
      />

      {/* 대시보드의 안내 영역: 패스키 1개, 이메일 미확인, 역할에 배정되지 않은 메뉴 */}
      <DashboardOverview />

      <Section title="테마">
        <ThemeSelect />
      </Section>

      <Section title="버튼과 링크">
        <Row>
          <Button variant="primary">저장</Button>
          <Button>취소</Button>
          <Button disabled>쓸 수 없음</Button>
          <Button size="sm">작은 버튼</Button>
          <IconButton label="공지 닫기">
            <icons.CloseIcon />
          </IconButton>
          <IconButton label="순서 위로" variant="secondary" size="sm">
            <icons.ChevronUpIcon />
          </IconButton>
        </Row>
        <Row>
          <LinkButton to="/notices">공지 관리로 이동</LinkButton>
          <TextLink to="/events">행사 신청 관리</TextLink>
          <TextLink href="https://example.org/" newWindow>
            운영 안내서
          </TextLink>
        </Row>
        <Row>
          <Button variant="primary">공개</Button>
          {/* 위험한 버튼은 다른 버튼과 떨어뜨린다 */}
          <Button variant="danger" className="ms-12">
            영구 삭제
          </Button>
        </Row>
      </Section>

      <Section title="입력 칸">
        <FormDemo />
      </Section>

      <Section title="상태 표시">
        <Row>
          {STATUSES.map((status) => (
            <Status key={status} status={status} />
          ))}
        </Row>
        <Row>
          <StatusBadge>다른 글에서도 사용 중</StatusBadge>
          <StatusBadge tone="info">검토 중</StatusBadge>
          <StatusBadge tone="success">발송 완료</StatusBadge>
          <StatusBadge tone="warning">기한 임박</StatusBadge>
          <StatusBadge tone="danger">발송 실패</StatusBadge>
        </Row>
      </Section>

      <Section title="알림">
        <Notice tone="info" title="관리자 화면이 바뀌었습니다">
          메뉴 이름이 바뀌었습니다. <TextLink to="/notices">바뀐 점 자세히 보기</TextLink>
        </Notice>
        <Notice tone="success">공지를 공개했습니다.</Notice>
        <Notice tone="warning">설명 요청 이미지가 2개 있어 공개할 수 없습니다.</Notice>
        <Notice tone="danger" title="저장하지 못했습니다">
          다른 사람이 먼저 수정했습니다. 내용을 복사해 두고 다시 불러와 주세요.
        </Notice>
        <NotifyDemo />
      </Section>

      <Section title="처리하지 못했을 때">
        <FailureDemo />
      </Section>

      <Section title="탭">
        <AdminTabs
          label="계정 정보"
          items={[
            { id: 'profile', label: '기본 정보', panel: <p>이름과 메일 주소를 고칩니다.</p> },
            { id: 'passkeys', label: '패스키', panel: <p>등록한 기기 목록입니다.</p> },
            { id: 'history', label: '접속 기록', panel: <p>최근 접속 기록입니다.</p> },
          ]}
        />
      </Section>

      <Section title="표">
        <TableDemo caption="공지 목록" rows={POSTS} />
        <TableDemo caption="행사 목록 (빈 상태)" rows={[]} />
      </Section>

      <Section title="대화상자">
        <DialogDemo />
      </Section>

      <Section title="순서 바꾸기">
        <ReorderDemo />
      </Section>

      <Section title="빈 상태, 오류, 불러오는 중">
        <EmptyState
          title="아직 행사가 없습니다"
          description="행사를 만들면 여기에 보입니다."
          action={<Button variant="primary">새 행사</Button>}
        />
        <ErrorState onRetry={() => undefined} />
        <LoadingState />
      </Section>

      <Section title="headless 부품">
        <HeadlessDemo />
      </Section>

      <UploadSection />
    </>
  );
}
