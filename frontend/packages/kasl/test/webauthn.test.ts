// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest';
import {
  WebAuthnError,
  base64UrlToBytes,
  bytesToBase64Url,
  classifyWebAuthnError,
  createPasskey,
  creationOptionsFromJson,
  credentialToJson,
  getPasskey,
  isWebAuthnSupported,
  requestOptionsFromJson,
} from '../src/admin/auth/webauthn.ts';

const bytes = (...values: number[]) => new Uint8Array(values);
const text = (value: BufferSource | undefined) =>
  value === undefined ? undefined : bytesToBase64Url(value);

/** 서버(`PasskeyCeremonies`)가 주는 등록 옵션과 같은 모양 */
const creationJson = {
  rp: { id: 'example.org', name: 'example.org' },
  user: { id: 'dXNlci0x', name: 'manager', displayName: 'Manager' },
  challenge: '-_8A',
  pubKeyCredParams: [{ type: 'public-key', alg: -7 }],
  timeout: 300000,
  excludeCredentials: [{ type: 'public-key', id: 'AQID' }],
  authenticatorSelection: { residentKey: 'required', userVerification: 'required' },
  attestation: 'none',
};

const requestJson = {
  challenge: '-_8A',
  timeout: 300000,
  rpId: 'example.org',
  allowCredentials: [{ type: 'public-key', id: 'AQID' }],
  userVerification: 'required',
};

function stubCredentials(methods: Partial<CredentialsContainer>): void {
  Object.defineProperty(navigator, 'credentials', { configurable: true, value: methods });
}

async function catchError(promise: Promise<unknown>): Promise<unknown> {
  try {
    await promise;
  } catch (error) {
    return error;
  }
  throw new Error('오류가 나지 않았습니다');
}

/** 패스키를 지원하는 브라우저 표시. 변환 함수(parse…FromJSON)는 없는 오래된 브라우저다 */
const LegacyPublicKeyCredential = vi.fn();

afterEach(() => {
  vi.unstubAllGlobals();
  Reflect.deleteProperty(navigator, 'credentials');
});

describe('base64url 변환', () => {
  it('바이트를 패딩 없는 base64url로 바꾸고 되돌린다', () => {
    const value = bytes(251, 255, 0, 1, 2);

    const encoded = bytesToBase64Url(value);

    expect(encoded).toBe('-_8AAQI');
    expect([...base64UrlToBytes(encoded)]).toEqual([251, 255, 0, 1, 2]);
  });

  it('ArrayBuffer와 패딩이 붙은 값도 받는다', () => {
    expect(bytesToBase64Url(bytes(1, 2, 3).buffer)).toBe('AQID');
    expect([...base64UrlToBytes('AQI=')]).toEqual([1, 2]);
  });
});

describe('옵션 JSON 변환', () => {
  it('브라우저에 parse 함수가 없으면 base64url 값을 직접 푼다 (등록)', () => {
    vi.stubGlobal('PublicKeyCredential', LegacyPublicKeyCredential);

    const options = creationOptionsFromJson(creationJson);

    expect(text(options.challenge)).toBe('-_8A');
    expect(text(options.user.id)).toBe('dXNlci0x');
    expect(options.user.name).toBe('manager');
    expect(text(options.excludeCredentials?.[0]?.id)).toBe('AQID');
    expect(options.rp).toEqual({ id: 'example.org', name: 'example.org' });
    expect(options.authenticatorSelection?.userVerification).toBe('required');
  });

  it('브라우저에 parse 함수가 없으면 base64url 값을 직접 푼다 (인증)', () => {
    vi.stubGlobal('PublicKeyCredential', LegacyPublicKeyCredential);

    const options = requestOptionsFromJson(requestJson);

    expect(text(options.challenge)).toBe('-_8A');
    expect(text(options.allowCredentials?.[0]?.id)).toBe('AQID');
    expect(options.rpId).toBe('example.org');
    expect(options.userVerification).toBe('required');
  });

  it('브라우저에 parse 함수가 있으면 그것을 쓴다', () => {
    const parsed = { challenge: bytes(9) };
    const parseRequestOptionsFromJSON = vi.fn(() => parsed);
    vi.stubGlobal('PublicKeyCredential', { parseRequestOptionsFromJSON });

    expect(requestOptionsFromJson(requestJson)).toBe(parsed);
    expect(parseRequestOptionsFromJSON).toHaveBeenCalledWith(requestJson);
  });
});

describe('credentialToJson', () => {
  const base = {
    id: 'AQID',
    rawId: bytes(1, 2, 3).buffer,
    type: 'public-key',
    authenticatorAttachment: 'platform',
    getClientExtensionResults: () => ({}),
  };

  it('toJSON이 있으면 그 결과를 쓴다', () => {
    const json = { id: 'AQID', response: {} };

    expect(credentialToJson({ toJSON: () => json } as unknown as PublicKeyCredential)).toBe(json);
  });

  it('toJSON이 없으면 등록 응답을 같은 모양으로 직접 만든다', () => {
    const credential = {
      ...base,
      response: {
        clientDataJSON: bytes(4, 5).buffer,
        attestationObject: bytes(6).buffer,
        getTransports: () => ['internal'],
      },
    } as unknown as PublicKeyCredential;

    expect(credentialToJson(credential)).toEqual({
      id: 'AQID',
      rawId: 'AQID',
      type: 'public-key',
      authenticatorAttachment: 'platform',
      clientExtensionResults: {},
      response: { clientDataJSON: 'BAU', attestationObject: 'Bg', transports: ['internal'] },
    });
  });

  it('toJSON이 없으면 인증 응답을 같은 모양으로 직접 만든다 (userHandle이 없으면 뺀다)', () => {
    const credential = {
      ...base,
      response: {
        clientDataJSON: bytes(4).buffer,
        authenticatorData: bytes(7).buffer,
        signature: bytes(8).buffer,
        userHandle: null,
      },
    } as unknown as PublicKeyCredential;

    expect(credentialToJson(credential)['response']).toEqual({
      clientDataJSON: 'BA',
      authenticatorData: 'Bw',
      signature: 'CA',
    });
  });
});

describe('패스키 호출', () => {
  it('서버 옵션을 넘기고 결과를 JSON으로 돌려준다 (로그인)', async () => {
    // Given
    const json = { id: 'AQID', type: 'public-key', response: {} };
    const get = vi.fn(() => Promise.resolve({ toJSON: () => json } as unknown as Credential));
    vi.stubGlobal('PublicKeyCredential', LegacyPublicKeyCredential);
    stubCredentials({ get });

    // When
    const result = await getPasskey(requestJson);

    // Then
    expect(result).toBe(json);
    const [[request]] = get.mock.calls as unknown as [[CredentialRequestOptions]];
    expect(text(request.publicKey?.challenge)).toBe('-_8A');
  });

  it('등록은 navigator.credentials.create를 부른다', async () => {
    const json = { id: 'AQID', type: 'public-key', response: {} };
    const create = vi.fn(() => Promise.resolve({ toJSON: () => json } as unknown as Credential));
    vi.stubGlobal('PublicKeyCredential', LegacyPublicKeyCredential);
    stubCredentials({ create });

    await expect(createPasskey(creationJson)).resolves.toBe(json);
    expect(create).toHaveBeenCalledOnce();
  });

  it('지원하지 않는 브라우저에서는 호출하지 않고 unsupported로 던진다', async () => {
    vi.stubGlobal('PublicKeyCredential', undefined);

    const error = await catchError(getPasskey(requestJson));

    expect(isWebAuthnSupported()).toBe(false);
    expect(error).toBeInstanceOf(WebAuthnError);
    expect((error as WebAuthnError).reason).toBe('unsupported');
  });

  it('로그인 창이 NotAllowedError로 끝나면 cancelled-or-unregistered로 던진다', async () => {
    vi.stubGlobal('PublicKeyCredential', LegacyPublicKeyCredential);
    stubCredentials({
      get: () => Promise.reject(new DOMException('denied', 'NotAllowedError')),
    });

    const error = await catchError(getPasskey(requestJson));

    expect((error as WebAuthnError).reason).toBe('cancelled-or-unregistered');
  });

  it('등록 창이 NotAllowedError로 끝나면 cancelled로 던진다', async () => {
    vi.stubGlobal('PublicKeyCredential', LegacyPublicKeyCredential);
    stubCredentials({
      create: () => Promise.reject(new DOMException('denied', 'NotAllowedError')),
    });

    const error = await catchError(createPasskey(creationJson));

    expect((error as WebAuthnError).reason).toBe('cancelled');
  });

  it('이미 등록된 기기에 다시 등록하면 already-registered로 던진다', async () => {
    vi.stubGlobal('PublicKeyCredential', LegacyPublicKeyCredential);
    stubCredentials({
      create: () => Promise.reject(new DOMException('exists', 'InvalidStateError')),
    });

    const error = await catchError(createPasskey(creationJson));

    expect((error as WebAuthnError).reason).toBe('already-registered');
  });
});

describe('classifyWebAuthnError', () => {
  const error = (name: string) => new DOMException('message', name);

  it('NotAllowedError는 걸린 시간이 제한 시간을 넘었으면 시간 초과, 아니면 등록은 취소, 서명은 취소 또는 등록되지 않은 패스키다', () => {
    expect(classifyWebAuthnError(error('NotAllowedError'), 'get', 300_000, 300_000)).toBe(
      'timeout',
    );
    expect(classifyWebAuthnError(error('NotAllowedError'), 'get', 5_000, 300_000)).toBe(
      'cancelled-or-unregistered',
    );
    expect(classifyWebAuthnError(error('NotAllowedError'), 'get', 900_000, undefined)).toBe(
      'cancelled-or-unregistered',
    );
    expect(classifyWebAuthnError(error('NotAllowedError'), 'create', 300_000, 300_000)).toBe(
      'timeout',
    );
    expect(classifyWebAuthnError(error('NotAllowedError'), 'create', 5_000, 300_000)).toBe(
      'cancelled',
    );
  });

  it.each([
    ['AbortError', 'get', 'cancelled-or-unregistered'],
    ['AbortError', 'create', 'cancelled'],
    ['InvalidStateError', 'create', 'already-registered'],
    ['InvalidStateError', 'get', 'unknown'],
    ['SecurityError', 'get', 'not-allowed-here'],
    ['NotSupportedError', 'create', 'unsupported'],
    ['UnknownError', 'get', 'unknown'],
  ] as const)('%s(%s)는 %s다', (name, ceremony, reason) => {
    expect(classifyWebAuthnError(error(name), ceremony, 0, 300_000)).toBe(reason);
  });
});
