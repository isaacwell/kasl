import type { PublicKeyCredentialJson, PublicKeyOptionsJson } from '../api/types.ts';
import type { KaslMessageKey } from '../i18n/messages/index.ts';

/**
 * 패스키 호출이 실패한 이유. 화면은 이 값으로 사람이 읽을 문구를 고른다.
 *
 * - `unsupported`: 브라우저가 패스키를 지원하지 않거나 보안 연결(https)이 아니다
 * - `cancelled`: 등록하다가 창을 닫았거나 기기가 거부했거나 시간이 지났다(등록할 때만. 브라우저는 셋을 구분해 알려 주지 않는다)
 * - `cancelled-or-unregistered`: 로그인하다가 창을 닫았거나, 고른 패스키·보안 키에 이 사이트의 계정이 없다(서명할 때만).
 *   브라우저는 둘을 같은 오류로 알린다(어느 사이트의 계정이 기기에 있는지 사이트가 알 수 없게). 서버가 모르는 패스키로
 *   서명까지 마친 경우는 이것이 아니라 서버의 401 `unknownCredential`이다
 * - `timeout`: 제한 시간 안에 끝내지 못했다
 * - `already-registered`: 이 기기에 이미 등록된 패스키가 있다(등록할 때만)
 * - `not-allowed-here`: 이 주소에서는 쓸 수 없는 패스키 설정이다(RP ID와 주소가 맞지 않음)
 * - `unknown`: 그 밖의 오류
 */
export type WebAuthnFailure =
  | 'unsupported'
  | 'cancelled'
  | 'cancelled-or-unregistered'
  | 'timeout'
  | 'already-registered'
  | 'not-allowed-here'
  | 'unknown';

/** 패스키 호출 실패. 원래 오류는 `cause`에 있다(콘솔에 찍지 않는다). */
export class WebAuthnError extends Error {
  override readonly name = 'WebAuthnError';
  readonly reason: WebAuthnFailure;

  constructor(reason: WebAuthnFailure, cause?: unknown) {
    super(reason, { cause });
    this.reason = reason;
  }
}

/** 실패 이유별 안내 문구의 키. 무엇을 하면 되는지까지 적은 문구다 */
export const WEBAUTHN_MESSAGE = {
  unsupported: 'kasl.passkey.error.unsupported',
  cancelled: 'kasl.passkey.error.cancelled',
  'cancelled-or-unregistered': 'kasl.passkey.error.cancelledOrUnregistered',
  timeout: 'kasl.passkey.error.timeout',
  'already-registered': 'kasl.passkey.error.alreadyRegistered',
  'not-allowed-here': 'kasl.passkey.error.notAllowedHere',
  unknown: 'kasl.passkey.error.unknown',
} as const satisfies Record<WebAuthnFailure, KaslMessageKey>;

/** 이 브라우저에서 패스키를 쓸 수 있는지. 보안 연결이 아니면 `PublicKeyCredential`이 없다 */
export function isWebAuthnSupported(): boolean {
  return (
    typeof navigator !== 'undefined' &&
    typeof navigator.credentials !== 'undefined' &&
    typeof globalThis.PublicKeyCredential === 'function'
  );
}

/** base64url 글자를 바이트로 바꾼다. 패딩이 있어도 받는다 */
export function base64UrlToBytes(value: string): Uint8Array<ArrayBuffer> {
  const base64 = value.replace(/-/g, '+').replace(/_/g, '/').replace(/=+$/, '');
  const binary = atob(base64);
  const bytes = new Uint8Array(new ArrayBuffer(binary.length));
  for (let index = 0; index < binary.length; index += 1) bytes[index] = binary.charCodeAt(index);
  return bytes;
}

/** 바이트를 패딩 없는 base64url 글자로 바꾼다 */
export function bytesToBase64Url(value: ArrayBuffer | ArrayBufferView): string {
  const bytes =
    value instanceof ArrayBuffer
      ? new Uint8Array(value)
      : new Uint8Array(value.buffer, value.byteOffset, value.byteLength);
  let binary = '';
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

type Json = Record<string, unknown>;

function isJson(value: unknown): value is Json {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function descriptorsFromJson(value: unknown): PublicKeyCredentialDescriptor[] {
  if (!Array.isArray(value)) return [];
  return value.filter(isJson).map((descriptor) => ({
    ...(descriptor as unknown as PublicKeyCredentialDescriptor),
    id: base64UrlToBytes(String(descriptor['id'])),
  }));
}

/**
 * 서버가 준 등록 옵션(JSON)을 `navigator.credentials.create()`에 넘길 모양으로 바꾼다.
 * 브라우저에 `PublicKeyCredential.parseCreationOptionsFromJSON`이 있으면 그것을 쓰고, 없으면 base64url 값을 직접 푼다.
 */
export function creationOptionsFromJson(
  json: PublicKeyOptionsJson,
): PublicKeyCredentialCreationOptions {
  const native = globalThis.PublicKeyCredential as
    | (typeof PublicKeyCredential & {
        parseCreationOptionsFromJSON?: (json: unknown) => PublicKeyCredentialCreationOptions;
      })
    | undefined;
  if (typeof native?.parseCreationOptionsFromJSON === 'function') {
    return native.parseCreationOptionsFromJSON(json);
  }
  const user = isJson(json['user']) ? json['user'] : {};
  return {
    ...(json as unknown as PublicKeyCredentialCreationOptions),
    challenge: base64UrlToBytes(String(json['challenge'])),
    user: {
      ...(user as unknown as PublicKeyCredentialUserEntity),
      id: base64UrlToBytes(String(user['id'])),
    },
    excludeCredentials: descriptorsFromJson(json['excludeCredentials']),
  };
}

/**
 * 서버가 준 인증 옵션(JSON)을 `navigator.credentials.get()`에 넘길 모양으로 바꾼다.
 * 브라우저에 `PublicKeyCredential.parseRequestOptionsFromJSON`이 있으면 그것을 쓴다.
 */
export function requestOptionsFromJson(
  json: PublicKeyOptionsJson,
): PublicKeyCredentialRequestOptions {
  const native = globalThis.PublicKeyCredential as
    | (typeof PublicKeyCredential & {
        parseRequestOptionsFromJSON?: (json: unknown) => PublicKeyCredentialRequestOptions;
      })
    | undefined;
  if (typeof native?.parseRequestOptionsFromJSON === 'function') {
    return native.parseRequestOptionsFromJSON(json);
  }
  return {
    ...(json as unknown as PublicKeyCredentialRequestOptions),
    challenge: base64UrlToBytes(String(json['challenge'])),
    allowCredentials: descriptorsFromJson(json['allowCredentials']),
  };
}

const optional = (name: string, value: unknown): Json =>
  value instanceof ArrayBuffer ? { [name]: bytesToBase64Url(value) } : {};

/**
 * 브라우저가 돌려준 패스키 응답을 서버에 보낼 JSON으로 바꾼다.
 * `PublicKeyCredential.toJSON()`이 있으면 그것을 쓰고, 없으면(오래된 Safari 등) 같은 모양을 직접 만든다.
 */
export function credentialToJson(credential: PublicKeyCredential): PublicKeyCredentialJson {
  const withJson = credential as PublicKeyCredential & { toJSON?: () => unknown };
  if (typeof withJson.toJSON === 'function') {
    const json = withJson.toJSON();
    if (isJson(json)) return json;
  }
  const response = credential.response as AuthenticatorResponse &
    Partial<AuthenticatorAttestationResponse> &
    Partial<AuthenticatorAssertionResponse>;
  const responseJson: Json = { clientDataJSON: bytesToBase64Url(response.clientDataJSON) };
  if (response.attestationObject !== undefined) {
    // 등록 응답
    responseJson['attestationObject'] = bytesToBase64Url(response.attestationObject);
    if (typeof response.getTransports === 'function') {
      responseJson['transports'] = response.getTransports();
    }
  } else {
    // 인증 응답
    Object.assign(
      responseJson,
      optional('authenticatorData', response.authenticatorData),
      optional('signature', response.signature),
      optional('userHandle', response.userHandle),
    );
  }
  return {
    id: credential.id,
    rawId: bytesToBase64Url(credential.rawId),
    type: credential.type,
    response: responseJson,
    ...((credential.authenticatorAttachment ?? null) === null
      ? {}
      : { authenticatorAttachment: credential.authenticatorAttachment }),
    clientExtensionResults: credential.getClientExtensionResults(),
  };
}

/**
 * 브라우저가 던진 오류를 실패 이유로 바꾼다.
 * 브라우저는 "사용자가 취소함", "시간 초과", 그리고 서명할 때 "고른 패스키·보안 키에 이 사이트의 계정이 없음"을
 * 같은 `NotAllowedError`로 알린다(계정 정보가 새지 않게). 그래서 걸린 시간이 제한 시간을 넘었으면 시간 초과로 보고,
 * 아니면 등록할 때는 취소, 서명할 때는 "취소했거나 등록되지 않은 패스키"로 본다.
 */
export function classifyWebAuthnError(
  error: unknown,
  ceremony: 'create' | 'get',
  elapsed: number,
  timeout: number | undefined,
): WebAuthnFailure {
  // DOMException은 창(realm)마다 다른 클래스라 instanceof로 보지 않고 이름만 읽는다
  const name =
    typeof error === 'object' && error !== null && 'name' in error ? String(error.name) : '';
  const cancelled = ceremony === 'create' ? 'cancelled' : 'cancelled-or-unregistered';
  switch (name) {
    case 'NotAllowedError':
      return timeout !== undefined && elapsed >= timeout ? 'timeout' : cancelled;
    case 'AbortError':
      return cancelled;
    case 'TimeoutError':
      return 'timeout';
    case 'InvalidStateError':
      return ceremony === 'create' ? 'already-registered' : 'unknown';
    case 'SecurityError':
      return 'not-allowed-here';
    case 'NotSupportedError':
      return 'unsupported';
    default:
      return 'unknown';
  }
}

async function run(
  ceremony: 'create' | 'get',
  json: PublicKeyOptionsJson,
): Promise<PublicKeyCredentialJson> {
  if (!isWebAuthnSupported()) throw new WebAuthnError('unsupported');
  const timeout = typeof json['timeout'] === 'number' ? json['timeout'] : undefined;
  const startedAt = Date.now();
  let credential: Credential | null;
  try {
    credential =
      ceremony === 'create'
        ? await navigator.credentials.create({ publicKey: creationOptionsFromJson(json) })
        : await navigator.credentials.get({ publicKey: requestOptionsFromJson(json) });
  } catch (error) {
    throw new WebAuthnError(
      classifyWebAuthnError(error, ceremony, Date.now() - startedAt, timeout),
      error,
    );
  }
  if (credential === null) {
    throw new WebAuthnError(ceremony === 'create' ? 'cancelled' : 'cancelled-or-unregistered');
  }
  return credentialToJson(credential as PublicKeyCredential);
}

/**
 * 패스키를 새로 만든다(등록). 서버의 `publicKey` 옵션을 그대로 넘기고, 서버에 보낼 JSON을 돌려준다.
 *
 * @throws WebAuthnError 지원하지 않는 브라우저, 취소, 시간 초과, 이미 등록된 기기 등
 */
export function createPasskey(publicKey: PublicKeyOptionsJson): Promise<PublicKeyCredentialJson> {
  return run('create', publicKey);
}

/**
 * 패스키로 서명한다(로그인, 재인증). 서버의 `publicKey` 옵션을 그대로 넘기고, 서버에 보낼 JSON을 돌려준다.
 *
 * @throws WebAuthnError 지원하지 않는 브라우저, 취소했거나 이 사이트의 계정이 없는 패스키, 시간 초과 등
 */
export function getPasskey(publicKey: PublicKeyOptionsJson): Promise<PublicKeyCredentialJson> {
  return run('get', publicKey);
}
