const { resolveCountryProfile, parsePhoneNumber } = require("./countries.js");
const { sharedKey, sign, generateKeyPair } = require("./crypto/curve25519.js");

const WA_REGISTRATION_PUBKEY = new Uint8Array([
  142,
  140,
  15,
  116,
  195,
  235,
  197,
  215,
  166,
  134,
  92,
  108,
  60,
  132,
  56,
  86,
  176,
  97,
  33,
  204,
  232,
  234,
  119,
  77,
  34,
  251,
  111,
  18,
  37,
  18,
  48,
  45
]);

const DEFAULT_WA_BUSINESS_VERSION = "2.26.52.76";
const VERSION_CACHE_TTL_MS = 30 * 60 * 1e3;

const DEVICE_POOLS = {
  smb_ios: ["iPhone_16_Pro", "iPhone_16_Pro_Max", "iPhone_17", "iPhone_17_Pro", "iPhone_17_Pro_Max"],
  ios: ["iPhone_16_Pro", "iPhone_16_Pro_Max", "iPhone_17", "iPhone_17_Pro", "iPhone_17_Pro_Max"],
  smba: ["Samsung-SM-S938B", "Samsung-SM-S928B", "Google-Pixel_9_Pro", "Xiaomi-24129PN74G"],
  business_android: ["Samsung-SM-S938B", "Samsung-SM-S928B", "Google-Pixel_9_Pro", "Xiaomi-24129PN74G"]
};

const RUNTIME_CONFIG = {
  version: DEFAULT_WA_BUSINESS_VERSION,
  platform: "smb_ios",
  iosOsVersion: "18.7.3",
  androidOsVersion: "15",
  deviceModel: null
};

function setConfig(partial = {}) {
  if (!partial || typeof partial !== "object") return getConfig();
  if (partial.version) RUNTIME_CONFIG.version = String(partial.version).trim();
  if (partial.platform) RUNTIME_CONFIG.platform = String(partial.platform).trim();
  if (partial.iosOsVersion) RUNTIME_CONFIG.iosOsVersion = String(partial.iosOsVersion).trim();
  if (partial.androidOsVersion) RUNTIME_CONFIG.androidOsVersion = String(partial.androidOsVersion).trim();
  if (partial.deviceModel !== undefined) RUNTIME_CONFIG.deviceModel = partial.deviceModel ? String(partial.deviceModel).trim() : null;
  return getConfig();
}

function getConfig() {
  return { ...RUNTIME_CONFIG };
}

function pickDeviceModel(platform = "smb_ios", explicitDevice = null) {
  if (explicitDevice) return String(explicitDevice).trim();
  if (RUNTIME_CONFIG.deviceModel) return RUNTIME_CONFIG.deviceModel;
  const pool = DEVICE_POOLS[platform] || DEVICE_POOLS.smb_ios;
  const idx = randomBytes(1)[0] % pool.length;
  return pool[idx];
}

function buildUserAgent(version = RUNTIME_CONFIG.version, platform = RUNTIME_CONFIG.platform, device = null) {
  const dev = pickDeviceModel(platform, device);
  if (platform === "ios" || platform === "personal_ios") {
    return `WhatsApp/${version} iOS/${RUNTIME_CONFIG.iosOsVersion} Device/${dev}`;
  }
  if (platform === "smba" || platform === "business_android") {
    return `WhatsApp/${version} SMBA/${RUNTIME_CONFIG.androidOsVersion} Device/${dev}`;
  }
  return `WhatsApp/${version} SMB iOS/${RUNTIME_CONFIG.iosOsVersion} Device/${dev}`;
}

function randomBytes(length) {
  const buf = new Uint8Array(length);
  if (typeof globalThis !== "undefined" && globalThis.crypto && typeof globalThis.crypto.getRandomValues === "function") {
    globalThis.crypto.getRandomValues(buf);
    return buf;
  }
  const nodeCrypto = require("crypto");
  const rb = nodeCrypto.randomBytes(length);
  buf.set(rb);
  return buf;
}

function randomUuidV4() {
  if (typeof globalThis !== "undefined" && globalThis.crypto && typeof globalThis.crypto.randomUUID === "function") {
    return globalThis.crypto.randomUUID();
  }
  const b = randomBytes(16);
  b[6] = b[6] & 15 | 64;
  b[8] = b[8] & 63 | 128;
  const hex = Array.from(b, (x) => x.toString(16).padStart(2, "0")).join("");
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}

function toBase64(bytes) {
  if (typeof Buffer !== "undefined") {
    return Buffer.from(bytes).toString("base64");
  }
  let binary = "";
  for (let i = 0; i < bytes.length; i++) {
    binary += String.fromCharCode(bytes[i]);
  }
  return btoa(binary);
}

function toBase64Url(bytes) {
  return toBase64(bytes).replace(/\+/g, "-").replace(/\//g, "_");
}

function toBase64UrlNoPad(bytes) {
  return toBase64Url(bytes).replace(/=+$/, "");
}

function toUrlHexUpper(bytes) {
  let out = "";
  for (let i = 0; i < bytes.length; i++) {
    out += "%" + bytes[i].toString(16).padStart(2, "0").toUpperCase();
  }
  return out;
}

function uint32BE(val) {
  return new Uint8Array([
    val >>> 24 & 255,
    val >>> 16 & 255,
    val >>> 8 & 255,
    val & 255
  ]);
}

function uint24BE(val) {
  return new Uint8Array([
    val >>> 16 & 255,
    val >>> 8 & 255,
    val & 255
  ]);
}

function pbVarint(num) {
  const out = [];
  let n = BigInt(num);
  while (n >= 0x80n) {
    out.push(Number(n & 0x7fn | 0x80n));
    n >>= 7n;
  }
  out.push(Number(n));
  return new Uint8Array(out);
}

function pbVarintField(fieldNum, num) {
  const tag = fieldNum << 3 | 0;
  const val = pbVarint(num);
  const res = new Uint8Array(1 + val.length);
  res[0] = tag;
  res.set(val, 1);
  return res;
}

function pbLenField(fieldNum, bytes) {
  const tag = fieldNum << 3 | 2;
  const len = pbVarint(bytes.length);
  const res = new Uint8Array(1 + len.length + bytes.length);
  res[0] = tag;
  res.set(len, 1);
  res.set(bytes, 1 + len.length);
  return res;
}

function buildBusinessVnameCert(identityPrivateKey, verifiedName = "") {
  const serialBytes = randomBytes(7);
  let serial = 0n;
  for (let i = 0; i < serialBytes.length; i++) {
    serial = serial << 8n | BigInt(serialBytes[i]);
  }
  const f1 = pbVarintField(1, serial);
  const f2 = pbLenField(2, new TextEncoder().encode("smb:wa"));
  const f4 = pbLenField(4, new TextEncoder().encode(verifiedName));
  const details = new Uint8Array(f1.length + f2.length + f4.length);
  details.set(f1, 0);
  details.set(f2, f1.length);
  details.set(f4, f1.length + f2.length);
  const signature = sign(identityPrivateKey, details);
  const c1 = pbLenField(1, details);
  const c2 = pbLenField(2, signature);
  const cert = new Uint8Array(c1.length + c2.length);
  cert.set(c1, 0);
  cert.set(c2, c1.length);
  return toBase64Url(cert);
}

function createRegistrationSession(cc, nationalNumber, options = {}) {
  const identityKey = generateKeyPair(randomBytes(32));
  const noiseKey = generateKeyPair(randomBytes(32));
  const preKey = generateKeyPair(randomBytes(32));
  const signalPubKey = new Uint8Array(33);
  signalPubKey[0] = 5;
  signalPubKey.set(preKey.public, 1);
  const signature = sign(identityKey.private, signalPubKey);
  const regRandom = randomBytes(2);
  const regIdInt = ((regRandom[0] << 8 | regRandom[1]) & 16382) + 1;
  const isAndroid = options.platform === "smba" || options.platform === "business_android";
  const rawUuid = randomUuidV4();
  const profile = resolveCountryProfile(cc, nationalNumber);
  return {
    cc: String(cc),
    in: String(nationalNumber),
    lg: options.lg || profile.lg || "en",
    lc: options.lc || profile.iso || "US",
    mcc: String(options.mcc || profile.mcc || "310").padStart(3, "0"),
    mnc: String(options.mnc || profile.mnc || "001").padStart(3, "0"),
    authkey: toBase64UrlNoPad(noiseKey.public),
    vname: buildBusinessVnameCert(identityKey.private),
    e_regid: toBase64UrlNoPad(uint32BE(regIdInt)),
    e_keytype: toBase64UrlNoPad(new Uint8Array([5])),
    e_ident: toBase64UrlNoPad(identityKey.public),
    e_skey_id: toBase64UrlNoPad(uint24BE(1)),
    e_skey_val: toBase64UrlNoPad(preKey.public),
    e_skey_sig: toBase64UrlNoPad(signature),
    fdid: isAndroid ? rawUuid.toLowerCase() : rawUuid.toUpperCase(),
    expid: toBase64UrlNoPad(randomBytes(16)),
    id: toUrlHexUpper(randomBytes(20)),
    backup_token: toUrlHexUpper(randomBytes(20)),
    access_session_id: toBase64UrlNoPad(randomBytes(16)),
    offline_ab: "%7B%22exposure%22%3A%5B%5D%2C%22metrics%22%3A%7B%7D%7D"
  };
}

const SESSION_CACHE = new Map();
const SESSION_TTL_MS = 12 * 60 * 1000;
const IDENTITY_CACHE = new Map();
const IDENTITY_TTL_MS = 12 * 60 * 1000;

function phoneSessionKey(cc, nationalNumber) {
  return String(cc || "") + ":" + String(nationalNumber || "");
}

function getOrCreateRegistrationSession(cc, nationalNumber, options = {}) {
  const key = phoneSessionKey(cc, nationalNumber);
  const now = Date.now();
  const forceNew = Boolean(options.forceNewSession);
  if (!forceNew && options.sessionRestore && options.sessionRestore.authkey) {
    const session = options.sessionRestore;
    const platform = options.platform || RUNTIME_CONFIG.platform;
    const version = options.version || RUNTIME_CONFIG.version;
    const deviceModel = pickDeviceModel(platform, options.deviceModel);
    const identity = {
      platform,
      version,
      deviceModel,
      mcc: session.mcc,
      mnc: session.mnc,
      lg: session.lg,
      lc: session.lc,
      authkey: session.authkey,
      fdid: session.fdid,
      expid: session.expid,
      e_regid: session.e_regid,
      id: session.id
    };
    SESSION_CACHE.set(key, { session, identity, ts: now });
    IDENTITY_CACHE.set(key, { identity, ts: now });
    return { session, identity, reused: true };
  }
  const cached = SESSION_CACHE.get(key);
  if (!forceNew && cached && (now - cached.ts) < SESSION_TTL_MS) {
    cached.ts = now;
    return { session: cached.session, identity: cached.identity, reused: true };
  }
  const platform = options.platform || RUNTIME_CONFIG.platform;
  const version = options.version || RUNTIME_CONFIG.version;
  const deviceModel = pickDeviceModel(platform, options.deviceModel);
  const session = createRegistrationSession(cc, nationalNumber, {
    platform,
    lg: options.lg,
    lc: options.lc,
    mcc: options.mcc,
    mnc: options.mnc
  });
  const identity = {
    platform,
    version,
    deviceModel,
    mcc: session.mcc,
    mnc: session.mnc,
    lg: session.lg,
    lc: session.lc,
    authkey: session.authkey,
    fdid: session.fdid,
    expid: session.expid,
    e_regid: session.e_regid,
    id: session.id
  };
  SESSION_CACHE.set(key, { session, identity, ts: now });
  IDENTITY_CACHE.set(key, { identity, ts: now });
  if (SESSION_CACHE.size > 500) {
    const first = SESSION_CACHE.keys().next().value;
    SESSION_CACHE.delete(first);
    IDENTITY_CACHE.delete(first);
  }
  return { session, identity, reused: false };
}

function getStickyIdentity(cc, nationalNumber) {
  const key = phoneSessionKey(cc, nationalNumber);
  const row = IDENTITY_CACHE.get(key);
  if (!row) return null;
  if (Date.now() - row.ts > IDENTITY_TTL_MS) {
    IDENTITY_CACHE.delete(key);
    return null;
  }
  return row.identity;
}

function clearPhoneSession(cc, nationalNumber) {
  const parsed = nationalNumber ? { cc, in: nationalNumber } : parsePhoneNumber(cc);
  if (!parsed || !parsed.cc || !parsed.in) return false;
  const key = phoneSessionKey(parsed.cc, parsed.in);
  const removedA = SESSION_CACHE.delete(key);
  const removedB = IDENTITY_CACHE.delete(key);
  return removedA || removedB;
}

function clearAllSessions() {
  SESSION_CACHE.clear();
  IDENTITY_CACHE.clear();
}

function serializeSessionQuery(session, token = null, extraPairs = []) {
  const pairs = [
    ["cc", session.cc],
    ["in", session.in],
    ["rc", "0"],
    ["lg", session.lg],
    ["lc", session.lc],
    ["mcc", session.mcc],
    ["mnc", session.mnc],
    ["authkey", session.authkey],
    ["vname", session.vname],
    ["e_regid", session.e_regid],
    ["e_keytype", session.e_keytype],
    ["e_ident", session.e_ident],
    ["e_skey_id", session.e_skey_id],
    ["e_skey_val", session.e_skey_val],
    ["e_skey_sig", session.e_skey_sig],
    ["fdid", session.fdid],
    ["expid", session.expid],
    ["id", session.id],
    ["backup_token", session.backup_token],
    ["access_session_id", session.access_session_id],
    ["offline_ab", session.offline_ab]
  ];
  if (token) {
    pairs.push(["token", token]);
  }
  for (const [k, v] of extraPairs) {
    if (v !== null && v !== void 0) {
      pairs.push([k, v]);
    }
  }
  return pairs.map(([k, v]) => `${k}=${v}`).join("&");
}

async function encryptWAQuery(queryString) {
  const eph = generateKeyPair(randomBytes(32));
  const shared = sharedKey(eph.private, WA_REGISTRATION_PUBKEY);
  const iv = new Uint8Array(12);
  const plaintext = new TextEncoder().encode(queryString);
  let ciphertext;
  const subtle = typeof globalThis !== "undefined" && globalThis.crypto ? globalThis.crypto.subtle : null;
  if (subtle && typeof subtle.importKey === "function" && typeof subtle.encrypt === "function") {
    const aesKey = await subtle.importKey(
      "raw",
      shared,
      { name: "AES-GCM" },
      false,
      ["encrypt"]
    );
    const ciphertextBuf = await subtle.encrypt(
      { name: "AES-GCM", iv, tagLength: 128 },
      aesKey,
      plaintext
    );
    ciphertext = new Uint8Array(ciphertextBuf);
  } else {
    const nodeCrypto = require("crypto");
    const cipher = nodeCrypto.createCipheriv("aes-256-gcm", shared, iv);
    const enc = Buffer.concat([cipher.update(plaintext), cipher.final()]);
    const tag = cipher.getAuthTag();
    ciphertext = new Uint8Array(enc.length + tag.length);
    ciphertext.set(enc, 0);
    ciphertext.set(tag, enc.length);
  }
  const combined = new Uint8Array(eph.public.length + ciphertext.length);
  combined.set(eph.public, 0);
  combined.set(ciphertext, eph.public.length);
  return toBase64Url(combined);
}

function formatCooldown(seconds) {
  const sec = Math.max(0, Number(seconds || 0));
  if (sec === 0) {
    return {
      active: false,
      seconds: 0,
      minutes: 0,
      hours: 0,
      formatted: "0s",
      whatsapp_ui_label: "0s",
      ready_at_iso: new Date().toISOString()
    };
  }
  const hours = Math.floor(sec / 3600);
  const minutes = Math.floor((sec % 3600) / 60);
  const remSeconds = Math.floor(sec % 60);
  const parts = [];
  if (hours > 0) parts.push(`${hours}h`);
  if (minutes > 0) parts.push(`${minutes}m`);
  if (remSeconds > 0 || parts.length === 0) parts.push(`${remSeconds}s`);
  let uiLabel = "";
  if (sec >= 3600) {
    const roundedHours = Math.ceil(sec / 3600);
    uiLabel = `Coba lagi dalam ${roundedHours} jam`;
  } else {
    const m = Math.floor(sec / 60);
    const s = String(Math.floor(sec % 60)).padStart(2, "0");
    uiLabel = `Coba lagi dalam ${m}.${s}`;
  }
  return {
    active: true,
    seconds: sec,
    minutes: Number((sec / 60).toFixed(2)),
    hours: Number((sec / 3600).toFixed(2)),
    formatted: parts.join(" "),
    whatsapp_ui_label: uiLabel,
    ready_at_iso: new Date(Date.now() + sec * 1e3).toISOString()
  };
}

function parseWhatsAppDiagnostics(existRaw, codeRaw, parsedPhone, metaInfo) {
  const rawExist = existRaw || {};
  const rawCode = codeRaw || {};

  const existProvided = metaInfo && metaInfo.existProvided !== undefined ? Boolean(metaInfo.existProvided) : true;
  const codeProvided = metaInfo && metaInfo.codeProvided !== undefined ? Boolean(metaInfo.codeProvided) : true;
  const existEmpty = !rawExist || Object.keys(rawExist).length === 0;
  const codeEmpty = !rawCode || Object.keys(rawCode).length === 0;
  const hasExistError = Boolean(
    existProvided && (
      rawExist.status === "error" ||
      Boolean(rawExist.error_type) ||
      rawExist.reason === "non_json" ||
      existEmpty
    )
  );
  const hasCodeError = Boolean(
    codeProvided && (
      rawCode.status === "error" ||
      Boolean(rawCode.error_type) ||
      rawCode.reason === "non_json" ||
      codeEmpty
    )
  );
  const onlyTransportPair = (hasExistError || hasCodeError) && !(
    rawExist.sms_wait || rawExist.send_sms_wait || rawExist.reason === "blocked" ||
    rawExist.reason === "banned" || rawExist.wa_old_eligible || rawExist.email_otp_eligible ||
    rawCode.sms_wait || rawCode.status === "sent" || rawCode.method
  );

  if (onlyTransportPair && ((hasExistError && existProvided) || (hasCodeError && codeProvided))) {
    const errType = rawExist.error_type || rawCode.error_type || "NETWORK_OR_TRANSPORT_ERROR";
    const errReason = rawExist.reason || rawCode.reason || "unknown_error";
    return {
      success: false,
      phone: {
        input: parsedPhone.full,
        e164: `+${parsedPhone.full}`,
        cc: parsedPhone.cc,
        number: parsedPhone.in,
        iso: parsedPhone.iso,
        lg: parsedPhone.lg,
        country_name: parsedPhone.country_name || "-",
        mcc: parsedPhone.mcc,
        mnc: parsedPhone.mnc,
        login_jid: `${parsedPhone.full}@s.whatsapp.net`
      },
      account_state: "ERROR",
      description: `Pemeriksaan gagal akibat gangguan transport/koneksi (${errType}: ${errReason}).`,
      flags: {
        in_cooldown: false,
        sms_in_cooldown: false,
        voice_in_cooldown: false,
        flash_in_cooldown: false,
        wa_old_in_cooldown: false,
        otp_ready: false,
        banned: false,
        clone_custom_block_screen: false,
        security_block: false,
        unofficial_app_block: false
      },
      account_security: {},
      status: "error",
      reason: errReason,
      cooldowns: {
        sms: formatCooldown(0),
        voice: formatCooldown(0),
        flash: formatCooldown(0),
        wa_old_device: formatCooldown(0),
        email_otp: formatCooldown(0),
        silent_auth: formatCooldown(0),
        retry_after: formatCooldown(0)
      },
      eligibility: {},
      otp_lengths: {},
      worker_meta: metaInfo,
      raw_whatsapp_response: { exist: existRaw, code: codeRaw }
    };
  }

  const exist = rawExist;
  const code = rawCode;
  const isCodeSent = code.status === "sent";

  const customBlock = exist.custom_block_screen || code.custom_block_screen || null;
  const hasCustomBlock = Boolean(customBlock);

  let isSecurityBlock = false;
  let isUnofficialAppBlock = false;
  let customBlockTitle = "";

  if (hasCustomBlock) {
    if (typeof customBlock === "object") {
      customBlockTitle = String(customBlock.title || customBlock.header || "");
    } else {
      customBlockTitle = String(customBlock);
    }
    const cbCombined = `${customBlockTitle} ${JSON.stringify(customBlock)}`.toLowerCase();
    const hasOfficialAppKeywords = (
      cbCombined.includes("official") ||
      cbCombined.includes("resmi") ||
      cbCombined.includes("unduh") ||
      cbCombined.includes("download") ||
      cbCombined.includes("unofficial") ||
      cbCombined.includes("whatsapp.com/download")
    );
    const hasSecurityKeywords = (
      cbCombined.includes("security") ||
      cbCombined.includes("keamanan") ||
      cbCombined.includes("login not available") ||
      cbCombined.includes("login is not available") ||
      cbCombined.includes("login is currently unavailable") ||
      cbCombined.includes("unable to log in") ||
      cbCombined.includes("can't log you in") ||
      cbCombined.includes("cannot log you in") ||
      cbCombined.includes("couldn't log you in") ||
      cbCombined.includes("tidak dapat masuk") ||
      cbCombined.includes("tidak bisa masuk") ||
      cbCombined.includes("login tidak tersedia") ||
      cbCombined.includes("no puedes iniciar") ||
      cbCombined.includes("unusual account activity") ||
      cbCombined.includes("aktivitas akun yang tidak biasa")
    );

    if (hasSecurityKeywords && !hasOfficialAppKeywords) {
      isSecurityBlock = true;
    } else {
      isUnofficialAppBlock = true;
    }
  } else {
    const fullRawStr = JSON.stringify({ exist, code }).toLowerCase();
    if (
      exist.reason === "security_block" ||
      code.reason === "security_block" ||
      fullRawStr.includes("for security reasons") ||
      fullRawStr.includes("demi keamanan") ||
      fullRawStr.includes("login not available right now") ||
      fullRawStr.includes("tidak dapat masuk saat ini")
    ) {
      isSecurityBlock = true;
    }
  }

  const isCloneBlocked = Boolean(isSecurityBlock || isUnofficialAppBlock);
  const hasAppeal = Boolean(
    exist.appeal_token || exist.violation_type || exist.in_app_ban_appeal || code.appeal_token || code.violation_type || code.in_app_ban_appeal
  );
  const isBanned = Boolean(
    !isCloneBlocked && (exist.status === "banned" || code.status === "banned" || exist.reason === "blocked" || code.reason === "blocked" || hasAppeal)
  );

  const existNoRoutes = exist.reason === "no_routes";
  const codeNoRoutes = code.reason === "no_routes";

  const existSmsWait = existNoRoutes ? 0 : Math.max(
    Number(exist.sms_wait ?? 0),
    Number(exist.send_sms_wait ?? 0)
  );
  const codeSmsWait = codeNoRoutes ? 0 : Math.max(
    Number(code.sms_wait ?? 0),
    Number(code.send_sms_wait ?? 0)
  );
  const rawSmsWait = Math.max(existSmsWait, codeSmsWait);

  const voiceWait = Math.max(Number(exist.voice_wait ?? 0), Number(code.voice_wait ?? 0));
  const flashWait = Math.max(Number(exist.flash_wait ?? 0), Number(code.flash_wait ?? 0));
  const emailOtpWait = Math.max(Number(exist.email_otp_wait ?? 0), Number(code.email_otp_wait ?? 0));
  const waOldWait = Math.max(Number(exist.wa_old_wait ?? 0), Number(code.wa_old_wait ?? 0));
  const silentAuthWait = Math.max(Number(exist.silent_auth_wait ?? 0), Number(code.silent_auth_wait ?? 0));
  const wipeWait = Math.max(Number(exist.wipe_wait ?? 0), Number(code.wipe_wait ?? 0));

  const hasWaOld = Number(exist.wa_old_eligible ?? code.wa_old_eligible ?? 0) === 1;
  const hasEmailOtp = Number(exist.email_otp_eligible ?? code.email_otp_eligible ?? 0) === 1;
  const hasPassword = Number(exist.password_eligible ?? code.password_eligible ?? 0) === 1;

  const codeVoiceWait = codeNoRoutes ? 0 : Number(code.voice_wait ?? 0);
  const isWaOldTimerEcho = (
    existSmsWait === 0 &&
    codeSmsWait > 0 &&
    codeSmsWait <= 180 &&
    (
      isCodeSent ||
      (waOldWait > 0 && Math.abs(codeSmsWait - waOldWait) <= 5) ||
      (codeVoiceWait > 0 && Math.abs(codeSmsWait - codeVoiceWait) <= 5 && Number(code.send_sms_wait ?? 0) === 0)
    )
  );

  const isEffectiveCodeSent = isCodeSent && (rawSmsWait === 0 || isWaOldTimerEcho);

  const smsWait = (isEffectiveCodeSent || isWaOldTimerEcho) ? 0 : rawSmsWait;

  const rawRetryAfter = Math.max(
    existNoRoutes ? 0 : Number(exist.retry_after ?? 0),
    codeNoRoutes ? 0 : Number(code.retry_after ?? 0)
  );
  const retryAfter = (isEffectiveCodeSent || isWaOldTimerEcho) ? 0 : rawRetryAfter;

  const smsCooldown = (isEffectiveCodeSent || isWaOldTimerEcho) ? 0 : Math.max(smsWait, retryAfter);
  const primaryStatus = exist.status || code.status || "unknown";
  const primaryReason = exist.reason || code.reason || null;
  const maskedEmail = exist.email || code.email || null;
  const oldDeviceName = exist.wa_old_device_name || code.wa_old_device_name || null;
  const recommendedMethods = exist.recommended_method || code.recommended_method || [];

  let accountState = "UNKNOWN";
  let stateDescription = "";

  if (isBanned) {
    accountState = "BANNED";
    stateDescription = `Nomor diblokir / banned oleh WhatsApp (reason: blocked${exist.violation_type ? `, violation: ${exist.violation_type}` : ""}).`;
  } else if (isSecurityBlock) {
    accountState = "SECURITY_BLOCK";
    stateDescription = `Demi Keamanan: Tidak dapat masuk saat ini (${customBlockTitle || "Security Hold"}).`;
  } else if (isUnofficialAppBlock) {
    accountState = "CLONE_OR_UNOFFICIAL_APP_BLOCK";
    stateDescription = `Apk Tidak Resmi: Anda memerlukan aplikasi WhatsApp resmi (${customBlockTitle || "Unduh WhatsApp resmi"}).`;
  } else if (isEffectiveCodeSent) {
    if (hasWaOld || hasEmailOtp || hasPassword) {
      accountState = "REGISTERED_ON_DEVICE";
      stateDescription = "Nomor terdaftar aktif di perangkat lain & siap menerima OTP SMS.";
    } else {
      accountState = "AVAILABLE_READY";
      stateDescription = "Nomor siap menerima OTP SMS (status: sent).";
    }
  } else if (exist.reason === "no_routes" || code.reason === "no_routes") {
    accountState = "NO_ROUTES";
    stateDescription = "Jalur SMS tidak tersedia untuk nomor ini (no_routes).";
  } else if (code.reason === "method_not_allowed") {
    accountState = "UNKNOWN";
    stateDescription = "Metode tidak diizinkan oleh server (method_not_allowed).";
  } else if (exist.reason === "bad_param" || exist.reason === "bad_format" || exist.failure_reason === "bad_format" || exist.reason === "too_short" || exist.reason === "too_long" ||
             code.reason === "bad_param" || code.reason === "bad_format" || code.reason === "too_short" || code.reason === "too_long") {
    accountState = "INVALID_NUMBER";
    stateDescription = `Format nomor tidak valid di jaringan WhatsApp (${exist.reason || code.reason || "bad_format"}).`;
  } else if (exist.reason === "temporarily_unavailable" || code.reason === "temporarily_unavailable") {
    accountState = "TEMP_LOCKED_COOLDOWN";
    const cdSec = retryAfter || smsWait;
    stateDescription = `CD Tempo (Sementara Tidak Tersedia): ${cdSec > 0 ? formatCooldown(cdSec).formatted : "Durasi belum dapat dipastikan"}.`;
  } else if (primaryReason === "too_many_all_methods" || code.reason === "too_many_all_methods" ||
             (["too_many", "too_many_guesses", "too_recent"].includes(primaryReason) && smsCooldown > 0) ||
             (["too_many", "too_many_guesses", "too_recent"].includes(code.reason) && smsCooldown > 0)) {
    accountState = "RATE_LIMITED_COOLDOWN";
    stateDescription = `Terlalu banyak percobaan OTP (${code.reason || primaryReason}). Cooldown SMS: ${formatCooldown(smsWait || retryAfter).formatted}.`;
  } else if (smsCooldown > 0) {
    accountState = "IN_COOLDOWN";
    stateDescription = `Nomor sedang dalam cooldown SMS: ${formatCooldown(smsCooldown).formatted}.`;
  } else {
    const hasSmsWait = (exist.sms_wait !== undefined && exist.sms_wait !== null) || (code.sms_wait !== undefined && code.sms_wait !== null);
    if (!hasSmsWait) {
      accountState = "UNKNOWN";
      stateDescription = "Respons server tidak memiliki informasi sms_wait yang valid.";
    } else if (hasWaOld || hasEmailOtp || hasPassword) {
      accountState = "REGISTERED_ON_DEVICE";
      stateDescription = "Nomor terdaftar aktif di perangkat lain (wa_old / email OTP aktif) & siap menerima request OTP SMS.";
    } else {
      accountState = "AVAILABLE_READY";
      stateDescription = "Nomor tidak sedang cooldown dan siap menerima request OTP SMS baru.";
    }
  }

  const effectiveInCooldown = smsCooldown > 0 || accountState === "TEMP_LOCKED_COOLDOWN" || accountState === "RATE_LIMITED_COOLDOWN" || accountState === "IN_COOLDOWN";
  const isOtpReady = !isBanned && !isCloneBlocked && !effectiveInCooldown && (accountState === "AVAILABLE_READY" || accountState === "REGISTERED_ON_DEVICE");

  return {
    success: true,
    phone: {
      input: parsedPhone.full,
      e164: `+${parsedPhone.full}`,
      cc: parsedPhone.cc,
      number: parsedPhone.in,
      iso: parsedPhone.iso,
      lg: parsedPhone.lg,
      country_name: parsedPhone.country_name,
      mcc: parsedPhone.mcc,
      mnc: parsedPhone.mnc,
      login_jid: `${exist.login || code.login || parsedPhone.full}@s.whatsapp.net`
    },
    account_state: accountState,
    description: stateDescription,
    flags: {
      in_cooldown: effectiveInCooldown,
      sms_in_cooldown: smsWait > 0,
      voice_in_cooldown: voiceWait > 0,
      flash_in_cooldown: flashWait > 0,
      wa_old_in_cooldown: waOldWait > 0,
      otp_ready: isOtpReady,
      banned: isBanned,
      clone_custom_block_screen: isCloneBlocked,
      security_block: isSecurityBlock,
      unofficial_app_block: isUnofficialAppBlock,
      high_sms_rereg_user: Boolean(exist.high_sms_rereg_user),
      has_recovery_email: Boolean(maskedEmail || hasEmailOtp),
      has_active_device: hasWaOld
    },
    account_security: {
      masked_email: maskedEmail,
      wa_old_device_name: oldDeviceName,
      recommended_methods: recommendedMethods,
      fallback_methods: exist.fallback_methods || [],
      second_factor_methods: exist.second_factor_methods || [],
      num_visible_dbs_methods: exist.num_visible_dbs_methods ?? null,
      is_device_trusted: Boolean(exist.is_device_trusted),
      passkey_eligible: Boolean(exist.passkey_auth_challenge || exist.passkey_credential),
      password_eligible: hasPassword,
      wipe_type: exist.wipe_type || null,
      wipe_wait: formatCooldown(wipeWait)
    },
    status: primaryStatus,
    reason: primaryReason,
    cooldowns: {
      sms: formatCooldown(smsWait),
      voice: formatCooldown(voiceWait),
      flash: formatCooldown(flashWait),
      wa_old_device: formatCooldown(waOldWait),
      email_otp: formatCooldown(emailOtpWait),
      silent_auth: formatCooldown(silentAuthWait),
      retry_after: formatCooldown(retryAfter)
    },
    eligibility: {
      wa_old_device_otp: hasWaOld,
      email_otp: hasEmailOtp,
      two_factor_password: hasPassword,
      send_sms_to_wa: Boolean(exist.send_sms_eligible),
      silent_auth: Boolean(exist.silent_auth_eligible),
      account_transfer: Boolean(exist.acc_tr_eligible),
      flash_call_type: exist.flash_type ?? 0,
      high_sms_rereg_user: Boolean(exist.high_sms_rereg_user),
      recommended_method: recommendedMethods,
      fallback_methods: exist.fallback_methods || []
    },
    otp_lengths: {
      sms: exist.sms_length ?? 6,
      voice: exist.voice_length ?? 6,
      email_otp: exist.email_otp_length ?? 6,
      wa_old: exist.wa_old_length ?? 6
    },
    worker_meta: metaInfo,
    raw_whatsapp_response: {
      exist: existRaw,
      code: codeRaw
    }
  };
}

module.exports = {
  WA_REGISTRATION_PUBKEY,
  DEFAULT_WA_BUSINESS_VERSION,
  VERSION_CACHE_TTL_MS,
  DEVICE_POOLS,
  RUNTIME_CONFIG,
  setConfig,
  getConfig,
  pickDeviceModel,
  buildUserAgent,
  randomBytes,
  randomUuidV4,
  toBase64,
  toBase64Url,
  toBase64UrlNoPad,
  toUrlHexUpper,
  uint32BE,
  uint24BE,
  pbVarint,
  pbVarintField,
  pbLenField,
  buildBusinessVnameCert,
  createRegistrationSession,
  getOrCreateRegistrationSession,
  getStickyIdentity,
  clearPhoneSession,
  clearAllSessions,
  serializeSessionQuery,
  encryptWAQuery,
  formatCooldown,
  parseWhatsAppDiagnostics
};
