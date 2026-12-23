const { parsePhoneNumber } = require("./countries.js");
const { computeWAMobileToken } = require("./crypto/token.js");
const {
  DEFAULT_WA_BUSINESS_VERSION,
  RUNTIME_CONFIG,
  setConfig,
  getConfig,
  pickDeviceModel,
  buildUserAgent,
  getOrCreateRegistrationSession,
  getStickyIdentity,
  clearPhoneSession,
  clearAllSessions,
  serializeSessionQuery,
  encryptWAQuery,
  formatCooldown,
  parseWhatsAppDiagnostics
} = require("./protocol.js");

async function buildDualPayloads(inputPhone, options) {
  const opts = options && typeof options === "object" ? options : {};
  const parsed = parsePhoneNumber(inputPhone, opts.cc || null, opts.in || null, opts.defaultCountry || null);
  if (!parsed || !parsed.valid) {
    return { success: false, error: (parsed && parsed.error) || "Format nomor tidak valid" };
  }
  const mode = String(opts.mode || "write").toLowerCase() === "read" ? "read" : "write";
  const rawMethod = String(opts.method || "").toLowerCase();
  const allowedMethods = new Set(["wa_old", "email", "email_otp", "sms", "voice"]);
  const requestMethod = allowedMethods.has(rawMethod) ? rawMethod : (mode === "read" ? "wa_old" : "wa_old");
  const sticky = opts.forceNewSession ? null : getStickyIdentity(parsed.cc, parsed.in);
  const platform = opts.platform || (sticky && sticky.platform) || RUNTIME_CONFIG.platform;
  const version = opts.version || (sticky && sticky.version) || RUNTIME_CONFIG.version;
  const deviceModel = opts.deviceModel || (sticky && sticky.deviceModel) || pickDeviceModel(platform);
  const userAgent = buildUserAgent(version, platform, deviceModel);
  const { session, identity, reused } = getOrCreateRegistrationSession(parsed.cc, parsed.in, {
    platform,
    version,
    deviceModel,
    lg: opts.lg || (sticky && sticky.lg) || parsed.lg || "id",
    lc: opts.lc || (sticky && sticky.lc) || parsed.iso || "ID",
    mcc: opts.mcc || (sticky && sticky.mcc) || parsed.mcc || "510",
    mnc: opts.mnc || (sticky && sticky.mnc) || parsed.mnc || "010",
    forceNewSession: Boolean(opts.forceNewSession),
    sessionRestore: opts.sessionRestore || null
  });
  const isBusiness = platform !== "ios" && platform !== "personal_ios";
  const waToken = computeWAMobileToken(version, parsed.in, isBusiness);
  const commonExtraPairs = [
    ["hasinrc", "1"],
    ["sim_mcc", session.mcc],
    ["sim_mnc", session.mnc],
    ["jailbroken", "0"],
    ["cellular_strength", "4"],
    ["network_radio_type", "1"],
    ["mistyped", "7"]
  ];
  const deviceName = opts.deviceName ? String(opts.deviceName).trim().slice(0, 40) : "";
  const codeExtraPairs = [
    ["method", requestMethod],
    ...commonExtraPairs
  ];
  if (deviceName && requestMethod === "wa_old") {
    codeExtraPairs.push(["wa_old_device_name", deviceName]);
    codeExtraPairs.push(["device_name", deviceName]);
  }
  const plaintextExist = serializeSessionQuery(session, waToken, commonExtraPairs);
  const encExist = await encryptWAQuery(plaintextExist);
  const plaintextCode = serializeSessionQuery(session, waToken, codeExtraPairs);
  const encCode = await encryptWAQuery(plaintextCode);
  return {
    success: true,
    userAgent,
    exist: {
      url: "https://v.whatsapp.net/v2/exist",
      body: `ENC=${encExist}`
    },
    code: {
      url: "https://v.whatsapp.net/v2/code",
      body: `ENC=${encCode}`
    },
    phoneInfo: parsed,
    requestMethod,
    deviceName: deviceName || null,
    mode,
    sessionReused: Boolean(reused),
    identity: {
      platform: identity.platform,
      version: identity.version,
      deviceModel: identity.deviceModel,
      mcc: identity.mcc,
      mnc: identity.mnc,
      fdid: identity.fdid,
      expid: identity.expid
    },
    sessionSnapshot: session
  };
}

function parseDualResponse(phoneInfo, existRawText, codeRawText) {
  let existRaw = null;
  let codeRaw = null;
  const existProvided = existRawText != null && String(existRawText).trim() !== "";
  const codeProvided = codeRawText != null && String(codeRawText).trim() !== "";
  try {
    if (existProvided) {
      existRaw = typeof existRawText === "object" ? existRawText : JSON.parse(existRawText);
    }
  } catch (e) {
    existRaw = { status: "error", error_type: "MALFORMED_JSON", reason: "non_json", raw: String(existRawText || "").slice(0, 100) };
  }
  try {
    if (codeProvided) {
      codeRaw = typeof codeRawText === "object" ? codeRawText : JSON.parse(codeRawText);
    }
  } catch (e) {
    codeRaw = { status: "error", error_type: "MALFORMED_JSON", reason: "non_json", raw: String(codeRawText || "").slice(0, 100) };
  }

  const diag = parseWhatsAppDiagnostics(existRaw, codeRaw, phoneInfo, {
    mode: codeProvided ? "both" : "exist_only",
    via: "WEB_CHECKER",
    existProvided,
    codeProvided
  });

  if (!diag.success) {
    return {
      success: false,
      phone: diag.phone?.e164 || phoneInfo?.full || "",
      country: diag.phone?.country_name || phoneInfo?.country_name || "-",
      iso: diag.phone?.iso || phoneInfo?.iso || "-",
      state: "ERROR",
      isReady: false,
      isCooldown: false,
      isBanned: false,
      isCloneBlocked: false,
      isSecurityBlock: false,
      isUnofficialAppBlock: false,
      description: diag.description,
      cooldownFormatted: "0s",
      cooldownLabel: "",
      cooldownSeconds: 0,
      voiceCooldownSeconds: 0,
      voiceCooldownFormatted: "0s",
      waOldCooldownSeconds: 0,
      emailOtpCooldownSeconds: 0,
      readyAtIso: null,
      hasActiveDevice: false,
      activeDeviceName: null,
      maskedEmail: null,
      emailOtpEligible: false,
      eligibility: {},
      rawStatus: diag.status,
      rawReason: diag.reason,
      raw: diag.raw_whatsapp_response
    };
  }

  const isBanned = Boolean(diag.flags?.banned);
  const isSecurityBlock = Boolean(diag.flags?.security_block);
  const isUnofficialAppBlock = Boolean(diag.flags?.unofficial_app_block);
  const isCloneBlocked = Boolean(diag.flags?.clone_custom_block_screen || isSecurityBlock || isUnofficialAppBlock);
  const isCooldown = !isBanned && !isCloneBlocked && Boolean(diag.flags?.in_cooldown);
  const isReady = !isBanned && !isCloneBlocked && !isCooldown && Boolean(diag.flags?.otp_ready);

  const smsWait = diag.cooldowns?.sms?.seconds ?? 0;
  const retryAfter = diag.cooldowns?.retry_after?.seconds ?? 0;
  const smsCooldown = Math.max(smsWait, retryAfter);

  let state = diag.account_state;
  let desc = diag.description;
  let cooldownFmt = diag.cooldowns?.sms?.formatted || "0s";
  let cooldownLabel = diag.cooldowns?.sms?.whatsapp_ui_label || "";
  let readyAtIso = diag.cooldowns?.sms?.ready_at_iso || new Date().toISOString();

  if (state === "TEMP_LOCKED_COOLDOWN" && smsCooldown === 0) {
    cooldownFmt = "Durasi belum dapat dipastikan";
    cooldownLabel = "Durasi belum dapat dipastikan";
    readyAtIso = null;
  } else if (smsCooldown > 0) {
    if (smsWait > 0) {
      cooldownFmt = diag.cooldowns?.sms?.formatted;
      cooldownLabel = diag.cooldowns?.sms?.whatsapp_ui_label;
      readyAtIso = diag.cooldowns?.sms?.ready_at_iso;
    } else if (retryAfter > 0) {
      cooldownFmt = diag.cooldowns?.retry_after?.formatted;
      cooldownLabel = diag.cooldowns?.retry_after?.whatsapp_ui_label;
      readyAtIso = diag.cooldowns?.retry_after?.ready_at_iso;
    }
  }

  return {
    success: true,
    phone: diag.phone?.e164 || phoneInfo?.full || "",
    country: diag.phone?.country_name || phoneInfo?.country_name || "-",
    iso: diag.phone?.iso || phoneInfo?.iso || "-",
    state,
    isReady,
    isCooldown,
    isBanned,
    isCloneBlocked,
    isSecurityBlock,
    isUnofficialAppBlock,
    description: desc,
    cooldownFormatted: cooldownFmt,
    cooldownLabel,
    cooldownSeconds: smsCooldown,
    voiceCooldownSeconds: diag.cooldowns?.voice?.seconds ?? 0,
    voiceCooldownFormatted: diag.cooldowns?.voice?.formatted || "0s",
    waOldCooldownSeconds: diag.cooldowns?.wa_old_device?.seconds ?? 0,
    emailOtpCooldownSeconds: diag.cooldowns?.email_otp?.seconds ?? 0,
    readyAtIso,
    hasActiveDevice: Boolean(diag.flags?.has_active_device),
    activeDeviceName: diag.account_security?.wa_old_device_name || null,
    maskedEmail: diag.account_security?.masked_email || null,
    emailOtpEligible: Boolean(diag.eligibility && diag.eligibility.email_otp) || Boolean(diag.flags && diag.flags.has_recovery_email) || Boolean(diag.account_security && diag.account_security.masked_email),
    eligibility: diag.eligibility || {},
    rawStatus: diag.status,
    rawReason: diag.reason,
    raw: diag.raw_whatsapp_response
  };
}

const WADetector = {
  buildDualPayloads,
  parseDualResponse,
  parsePhoneNumber,
  formatCooldown,
  clearPhoneSession,
  clearAllSessions,
  setConfig,
  getConfig,
  DEFAULT_WA_BUSINESS_VERSION,
  buildExistPayload: buildDualPayloads,
  parseResponse: function(phoneInfo, rawText) {
    return parseDualResponse(phoneInfo, rawText, null);
  }
};

if (typeof window !== "undefined") {
  window.WADetector = WADetector;
}

module.exports = WADetector;
