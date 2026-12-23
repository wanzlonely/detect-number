const WADetector = require("../src/index.js");

async function postFormUrlEncoded(url, body, headers, timeoutMs = 10000) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    const res = await fetch(url, {
      method: "POST",
      headers,
      body,
      signal: controller.signal
    });
    const text = await res.text();
    return { ok: true, status: res.status, text };
  } catch (err) {
    return {
      ok: false,
      status: 0,
      text: JSON.stringify({
        status: "error",
        error_type: err && err.name === "AbortError" ? "TIMEOUT" : "FETCH_ERROR",
        reason: (err && err.message) || "network_failure"
      })
    };
  } finally {
    clearTimeout(timer);
  }
}

async function postWithRetry(url, body, headers, retries = 1) {
  let attempt = 0;
  let lastRes = null;
  while (attempt <= retries) {
    lastRes = await postFormUrlEncoded(url, body, headers, 10000);
    if (lastRes.ok) return lastRes;
    attempt += 1;
  }
  return lastRes;
}

function shouldSkipCodeProbe(existText) {
  try {
    const data = JSON.parse(existText);
    if (!data || typeof data !== "object") return false;
    if (data.status === "banned" || data.reason === "blocked" || data.appeal_token || data.violation_type) {
      return true;
    }
    if (data.custom_block_screen) {
      return true;
    }
    if (["bad_param", "bad_format", "too_short", "too_long"].includes(data.reason) || data.failure_reason === "bad_format") {
      return true;
    }
    return false;
  } catch (_) {
    return false;
  }
}

module.exports = async function handler(req, res) {
  res.setHeader("Access-Control-Allow-Origin", "*");
  res.setHeader("Access-Control-Allow-Methods", "POST, OPTIONS");
  res.setHeader("Access-Control-Allow-Headers", "Content-Type");

  if (req.method === "OPTIONS") {
    return res.status(204).end();
  }

  if (req.method !== "POST") {
    return res.status(405).json({ success: false, error: "Method not allowed" });
  }

  let body = req.body;
  if (typeof body === "string") {
    try {
      body = JSON.parse(body);
    } catch (_) {
      return res.status(400).json({ success: false, error: "Invalid JSON payload" });
    }
  }

  const phone = body && body.phone ? String(body.phone).trim() : "";
  if (!phone) {
    return res.status(400).json({ success: false, error: "Nomor telepon wajib diisi" });
  }

  const method = body && body.method ? String(body.method).trim() : "wa_old";
  const platform = body && body.platform ? String(body.platform).trim() : "smb_ios";
  const defaultCountry = body && body.defaultCountry ? String(body.defaultCountry).trim() : null;
  const deviceName = body && body.deviceName ? String(body.deviceName).trim() : "";
  const forceNewSession = Boolean(body && body.forceNewSession);
  const sessionRestore = !forceNewSession && body && body.sessionRestore ? body.sessionRestore : null;

  const startedAt = Date.now();

  try {
    const payloads = await WADetector.buildDualPayloads(phone, {
      method,
      platform,
      defaultCountry,
      deviceName,
      forceNewSession,
      sessionRestore
    });

    if (!payloads || !payloads.success) {
      return res.status(400).json({
        success: false,
        error: (payloads && payloads.error) || "Format nomor tidak valid"
      });
    }

    const headers = {
      "User-Agent": payloads.userAgent,
      "Content-Type": "application/x-www-form-urlencoded",
      "Accept": "application/json",
      "Accept-Language": `${payloads.phoneInfo.lg}-${payloads.phoneInfo.iso},${payloads.phoneInfo.lg};q=0.9`,
      "Connection": "keep-alive"
    };

    const existRes = await postWithRetry(payloads.exist.url, payloads.exist.body, headers, 1);
    let codeText = null;

    if (!shouldSkipCodeProbe(existRes.text)) {
      const codeRes = await postWithRetry(payloads.code.url, payloads.code.body, headers, 1);
      codeText = codeRes.text;
    }

    const parsed = WADetector.parseDualResponse(payloads.phoneInfo, existRes.text, codeText);
    const latencyMs = Date.now() - startedAt;

    return res.status(200).json({
      success: Boolean(parsed.success),
      result: parsed,
      sessionSnapshot: payloads.sessionSnapshot,
      meta: {
        latencyMs,
        userAgent: payloads.userAgent,
        requestMethod: payloads.requestMethod,
        sessionReused: payloads.sessionReused,
        identity: payloads.identity,
        phoneInfo: {
          cc: payloads.phoneInfo.cc,
          national: payloads.phoneInfo.in,
          mcc: payloads.phoneInfo.mcc,
          mnc: payloads.phoneInfo.mnc,
          iso: payloads.phoneInfo.iso,
          lg: payloads.phoneInfo.lg
        }
      }
    });
  } catch (err) {
    return res.status(500).json({
      success: false,
      error: (err && err.message) || "Terjadi kesalahan internal pada server"
    });
  }
};
