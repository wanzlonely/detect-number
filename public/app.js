const STORAGE_HISTORY_KEY = "metadetect_web_history_v2";
const STORAGE_SESSION_KEY = "metadetect_web_sessions_v2";
const SESSION_TTL_MS = 12 * 60 * 1000;

const modeSingleTab = document.getElementById("modeSingleTab");
const modeBulkTab = document.getElementById("modeBulkTab");
const singleForm = document.getElementById("singleForm");
const bulkForm = document.getElementById("bulkForm");

const phoneInput = document.getElementById("phoneInput");
const pasteSingleBtn = document.getElementById("pasteSingleBtn");
const checkBtn = document.getElementById("checkBtn");
const btnText = document.getElementById("btnText");

const bulkInput = document.getElementById("bulkInput");
const importTxtInput = document.getElementById("importTxtInput");
const bulkLineCount = document.getElementById("bulkLineCount");
const concurrencySelect = document.getElementById("concurrencySelect");
const bulkStartBtn = document.getElementById("bulkStartBtn");
const bulkBtnText = document.getElementById("bulkBtnText");
const bulkStopBtn = document.getElementById("bulkStopBtn");

const methodSelect = document.getElementById("methodSelect");
const platformSelect = document.getElementById("platformSelect");
const countrySelect = document.getElementById("countrySelect");
const forceNewCheckbox = document.getElementById("forceNewCheckbox");
const autoRecheckCheckbox = document.getElementById("autoRecheckCheckbox");
const resetAllSessionsBtn = document.getElementById("resetAllSessionsBtn");
const errorBanner = document.getElementById("errorBanner");

const bulkProgressCard = document.getElementById("bulkProgressCard");
const bulkProgressLabel = document.getElementById("bulkProgressLabel");
const bulkProgressPct = document.getElementById("bulkProgressPct");
const bulkProgressFill = document.getElementById("bulkProgressFill");
const bulkStatReady = document.getElementById("bulkStatReady");
const bulkStatCd = document.getElementById("bulkStatCd");
const bulkStatBanned = document.getElementById("bulkStatBanned");
const bulkStatError = document.getElementById("bulkStatError");

const resultSection = document.getElementById("resultSection");
const statusBadge = document.getElementById("statusBadge");
const resultPhone = document.getElementById("resultPhone");
const resultCountry = document.getElementById("resultCountry");
const resultDesc = document.getElementById("resultDesc");
const liveTimerValue = document.getElementById("liveTimerValue");
const liveTimerSub = document.getElementById("liveTimerSub");
const smsCdVal = document.getElementById("smsCdVal");
const voiceCdVal = document.getElementById("voiceCdVal");
const waOldCdVal = document.getElementById("waOldCdVal");
const emailCdVal = document.getElementById("emailCdVal");

const eligWaOld = document.getElementById("eligWaOld");
const eligEmail = document.getElementById("eligEmail");
const eligPassword = document.getElementById("eligPassword");
const eligSendSms = document.getElementById("eligSendSms");
const eligPasskey = document.getElementById("eligPasskey");
const eligTrusted = document.getElementById("eligTrusted");

const metaLatency = document.getElementById("metaLatency");
const metaSession = document.getElementById("metaSession");
const metaDevice = document.getElementById("metaDevice");
const metaRecommended = document.getElementById("metaRecommended");
const metaOtpLen = document.getElementById("metaOtpLen");
const metaMccMnc = document.getElementById("metaMccMnc");
const metaUa = document.getElementById("metaUa");

const recheckCurrentBtn = document.getElementById("recheckCurrentBtn");
const copyCurrentBtn = document.getElementById("copyCurrentBtn");
const toggleRawBtn = document.getElementById("toggleRawBtn");
const rawOutput = document.getElementById("rawOutput");

const historyCount = document.getElementById("historyCount");
const historySearch = document.getElementById("historySearch");
const filterTabs = document.getElementById("filterTabs");
const copyReadyBtn = document.getElementById("copyReadyBtn");
const exportTxtBtn = document.getElementById("exportTxtBtn");
const clearHistoryBtn = document.getElementById("clearHistoryBtn");
const historyList = document.getElementById("historyList");
const toastBox = document.getElementById("toastBox");

let isCheckingSingle = false;
let isBulkRunning = false;
let bulkAbortFlag = false;
let currentEntry = null;
let activeFilter = "all";
let historyItems = loadHistory();
const autoRecheckedSet = new Set();
let toastTimer = null;

function showToast(msg) {
  toastBox.textContent = msg;
  toastBox.classList.remove("hidden");
  if (toastTimer) clearTimeout(toastTimer);
  toastTimer = setTimeout(() => {
    toastBox.classList.add("hidden");
  }, 2400);
}

function escapeHtml(str) {
  return String(str || "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
}

function loadHistory() {
  try {
    const raw = localStorage.getItem(STORAGE_HISTORY_KEY);
    return raw ? JSON.parse(raw) : [];
  } catch (_) {
    return [];
  }
}

function saveHistory() {
  try {
    localStorage.setItem(STORAGE_HISTORY_KEY, JSON.stringify(historyItems.slice(0, 250)));
  } catch (_) {}
}

function normalizeLookupKeys(rawText) {
  const digits = String(rawText || "").replace(/\D/g, "");
  const keys = new Set();
  if (digits) keys.add(digits);
  if (digits.startsWith("08") && digits.length >= 9 && digits.length <= 14) {
    keys.add("62" + digits.slice(1));
  }
  return Array.from(keys);
}

function getSavedSession(rawText) {
  try {
    const raw = sessionStorage.getItem(STORAGE_SESSION_KEY);
    if (!raw) return null;
    const map = JSON.parse(raw);
    const keys = normalizeLookupKeys(rawText);
    for (const k of keys) {
      const item = map[k];
      if (!item) continue;
      if (Date.now() - item.ts > SESSION_TTL_MS) {
        delete map[k];
        sessionStorage.setItem(STORAGE_SESSION_KEY, JSON.stringify(map));
        continue;
      }
      return item.snapshot;
    }
    return null;
  } catch (_) {
    return null;
  }
}

function saveSession(e164Digits, rawText, snapshot) {
  if (!snapshot) return;
  try {
    const raw = sessionStorage.getItem(STORAGE_SESSION_KEY);
    const map = raw ? JSON.parse(raw) : {};
    const keys = new Set(normalizeLookupKeys(rawText));
    if (e164Digits) keys.add(e164Digits);
    for (const k of keys) {
      map[k] = { snapshot, ts: Date.now() };
    }
    sessionStorage.setItem(STORAGE_SESSION_KEY, JSON.stringify(map));
  } catch (_) {}
}

function pad2(n) {
  return String(Math.max(0, Math.floor(n))).padStart(2, "0");
}

function formatHms(totalSeconds) {
  const sec = Math.max(0, Math.floor(totalSeconds));
  const h = Math.floor(sec / 3600);
  const m = Math.floor((sec % 3600) / 60);
  const s = sec % 60;
  return `${pad2(h)}:${pad2(m)}:${pad2(s)}`;
}

function getRemainingSeconds(readyAtIso) {
  if (!readyAtIso) return 0;
  const target = new Date(readyAtIso).getTime();
  if (Number.isNaN(target)) return 0;
  return Math.max(0, Math.ceil((target - Date.now()) / 1000));
}

function classifyCategory(result) {
  if (!result) return "blocked";
  if (result.isBanned || result.isSecurityBlock || result.isUnofficialAppBlock || result.isCloneBlocked) {
    return "blocked";
  }
  if (result.isCooldown) {
    return "cooldown";
  }
  if (result.isReady) {
    return "ready";
  }
  return "blocked";
}

function classifyBadge(result) {
  if (result.isBanned) {
    return { text: "⊘ BANNED", cls: "badge-banned" };
  }
  if (result.isSecurityBlock) {
    return { text: "▣ BLOKIR KEAMANAN", cls: "badge-blocked" };
  }
  if (result.isUnofficialAppBlock || result.isCloneBlocked) {
    return { text: "▣ APK TIDAK RESMI", cls: "badge-blocked" };
  }
  if (result.isCooldown) {
    return { text: "◐ COOLDOWN AKTIF", cls: "badge-cooldown" };
  }
  if (result.isReady) {
    const label = result.state === "REGISTERED_ON_DEVICE" ? "✧ SIAP OTP (TERDAFTAR)" : "◈ SIAP OTP";
    return { text: label, cls: "badge-ready" };
  }
  return { text: `◈ ${result.state || "UNKNOWN"}`, cls: "badge-neutral" };
}

function setEligChip(el, label, active, extra = "") {
  el.textContent = `${label}: ${active ? "AKTIF" : "TIDAK"}${extra ? ` (${extra})` : ""}`;
  el.classList.toggle("on", Boolean(active));
}

function renderActiveResult(entry) {
  currentEntry = entry;
  const { result, meta } = entry;
  const badge = classifyBadge(result);
  const pInfo = meta.phoneInfo || {};
  const existRaw = (result.raw && result.raw.exist) || {};

  statusBadge.textContent = badge.text;
  statusBadge.className = `status-badge ${badge.cls}`;
  resultPhone.textContent = result.phone;
  resultCountry.textContent = `${result.country} (${result.iso}) • MCC ${pInfo.mcc || "-"} / MNC ${pInfo.mnc || "-"}`;
  resultDesc.textContent = result.description;

  smsCdVal.textContent = result.cooldownFormatted || "0s";
  voiceCdVal.textContent = result.voiceCooldownFormatted || "0s";
  waOldCdVal.textContent = result.waOldCooldownSeconds > 0 ? `${result.waOldCooldownSeconds}s` : "0s";
  emailCdVal.textContent = result.emailOtpCooldownSeconds > 0 ? `${result.emailOtpCooldownSeconds}s` : "0s";

  const elig = result.eligibility || {};
  setEligChip(eligWaOld, "ᴡᴀ ᴏʟᴅ", elig.wa_old_device_otp || result.hasActiveDevice, result.activeDeviceName || "");
  setEligChip(eligEmail, "ᴇᴍᴀɪʟ ᴏᴛᴘ", result.emailOtpEligible, result.maskedEmail || "");
  setEligChip(eligPassword, "2ғᴀ ᴘɪɴ", elig.two_factor_password);
  setEligChip(eligSendSms, "sᴇɴᴅ sᴍs", elig.send_sms_to_wa);
  setEligChip(eligPasskey, "ᴘᴀssᴋᴇʏ", Boolean(existRaw.passkey_auth_challenge || existRaw.passkey_credential));
  setEligChip(eligTrusted, "ᴛʀᴜsᴛᴇᴅ", Boolean(existRaw.is_device_trusted));

  const recList = Array.isArray(elig.recommended_method) && elig.recommended_method.length
    ? elig.recommended_method.join(", ")
    : (meta.requestMethod || "-");

  metaLatency.textContent = `${meta.latencyMs || 0} ms`;
  metaSession.textContent = meta.sessionReused ? "STICKY REUSED" : "BARU";
  metaDevice.textContent = (meta.identity && meta.identity.deviceModel) || "-";
  metaRecommended.textContent = recList;
  metaOtpLen.textContent = `${existRaw.sms_length || 6} digit`;
  metaMccMnc.textContent = `${pInfo.mcc || "-"}/${pInfo.mnc || "-"}`;
  metaUa.textContent = meta.userAgent || "-";

  rawOutput.textContent = JSON.stringify(result.raw || result, null, 2);
  resultSection.classList.remove("hidden");
  updateLiveTimers();
}

function updateLiveTimers() {
  if (currentEntry && currentEntry.result) {
    const res = currentEntry.result;
    const rem = getRemainingSeconds(res.readyAtIso);
    if (res.state === "TEMP_LOCKED_COOLDOWN" && res.cooldownSeconds === 0) {
      liveTimerValue.textContent = "--:--:--";
      liveTimerSub.textContent = "CD Tempo (Durasi dinamis)";
    } else if (rem > 0) {
      liveTimerValue.textContent = formatHms(rem);
      liveTimerSub.textContent = res.cooldownLabel || "Menunggu cooldown";
    } else {
      liveTimerValue.textContent = "00:00:00";
      liveTimerSub.textContent = res.isReady ? "Siap kirim OTP" : (res.isBanned ? "Nomor diblokir" : "Selesai");
      if (autoRecheckCheckbox.checked && res.isCooldown && res.readyAtIso && !isCheckingSingle && !isBulkRunning) {
        const key = `${res.phone}:${res.readyAtIso}`;
        if (!autoRecheckedSet.has(key)) {
          autoRecheckedSet.add(key);
          showToast(`◐ Cooldown ${res.phone} selesai, mengecek ulang...`);
          runSingleCheck(res.phone, false);
        }
      }
    }
  }

  document.querySelectorAll("[data-ready-iso]").forEach((el) => {
    const iso = el.getAttribute("data-ready-iso");
    const rem = getRemainingSeconds(iso);
    el.textContent = rem > 0 ? `◐ ${formatHms(rem)}` : "◈ 0s";
  });
}

function renderHistory() {
  historyCount.textContent = String(historyItems.length);
  const query = historySearch.value.trim().toLowerCase();

  const filtered = historyItems.filter((item) => {
    const cat = classifyCategory(item.result);
    if (activeFilter !== "all" && cat !== activeFilter) return false;
    if (query) {
      const hay = `${item.result.phone} ${item.result.country} ${item.result.state}`.toLowerCase();
      if (!hay.includes(query)) return false;
    }
    return true;
  });

  if (!filtered.length) {
    historyList.innerHTML = `<div class="empty-state">Tidak ada riwayat yang cocok dengan filter saat ini.</div>`;
    return;
  }

  historyList.innerHTML = filtered
    .map((item) => {
      const badge = classifyBadge(item.result);
      const rem = getRemainingSeconds(item.result.readyAtIso);
      const cdText = item.result.isCooldown
        ? (rem > 0 ? `◐ ${formatHms(rem)}` : "◈ Selesai")
        : "";
      const safePhone = escapeHtml(item.result.phone);
      const safeCountry = escapeHtml(item.result.country);
      const safeTime = escapeHtml(item.checkedAtLabel);
      return `
        <div class="history-item" data-inspect-phone="${safePhone}">
          <div class="history-left">
            <span class="history-phone">${safePhone}</span>
            <span class="history-sub">${safeCountry} • ${safeTime}</span>
          </div>
          <div class="history-right">
            ${item.result.isCooldown ? `<span class="history-cd" data-ready-iso="${escapeHtml(item.result.readyAtIso || "")}">${cdText}</span>` : ""}
            <span class="status-badge ${badge.cls}" style="margin:0">${badge.text}</span>
            <button type="button" class="btn-secondary" data-recheck-phone="${safePhone}">✧ Cek</button>
          </div>
        </div>
      `;
    })
    .join("");
}

function showError(msg) {
  errorBanner.textContent = `⊘ ${msg}`;
  errorBanner.classList.remove("hidden");
}

function clearError() {
  errorBanner.textContent = "";
  errorBanner.classList.add("hidden");
}

async function probeSingleApi(rawTarget, forceNew = false) {
  const sessionRestore = forceNew ? null : getSavedSession(rawTarget);
  const response = await fetch("/api/check", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      phone: rawTarget,
      method: methodSelect.value,
      platform: platformSelect.value,
      defaultCountry: countrySelect.value,
      forceNewSession: forceNew,
      sessionRestore
    })
  });

  const data = await response.json();
  if (!response.ok || !data.success || !data.result) {
    throw new Error(data.error || (data.result && data.result.description) || "Gagal memeriksa nomor.");
  }

  const e164Digits = String(data.result.phone || "").replace(/\D/g, "");
  if (data.sessionSnapshot) {
    saveSession(e164Digits, rawTarget, data.sessionSnapshot);
  }

  return {
    result: data.result,
    meta: data.meta || {},
    checkedAtLabel: new Date().toLocaleTimeString("id-ID", { hour: "2-digit", minute: "2-digit", second: "2-digit" })
  };
}

function upsertHistory(entry) {
  historyItems = historyItems.filter((x) => x.result.phone !== entry.result.phone);
  historyItems.unshift(entry);
  saveHistory();
  renderHistory();
}

async function runSingleCheck(targetPhone, forceNew = false) {
  if (isCheckingSingle || isBulkRunning) return;
  const cleanInput = String(targetPhone || "").trim();
  if (!cleanInput) {
    showError("Masukkan nomor telepon terlebih dahulu.");
    return;
  }

  clearError();
  isCheckingSingle = true;
  checkBtn.disabled = true;
  btnText.textContent = "◐ ᴍᴇᴍᴇʀɪᴋsᴀ...";

  try {
    const entry = await probeSingleApi(cleanInput, forceNew);
    renderActiveResult(entry);
    upsertHistory(entry);
  } catch (err) {
    showError(err.message || "Terjadi kesalahan jaringan.");
  } finally {
    isCheckingSingle = false;
    checkBtn.disabled = false;
    btnText.textContent = "◈ ᴄᴇᴋ sᴛᴀᴛᴜs";
  }
}

function parseBulkLines() {
  const lines = bulkInput.value
    .split(/\r?\n/)
    .map((l) => l.trim())
    .filter(Boolean);
  return Array.from(new Set(lines));
}

function updateBulkCounter() {
  const lines = parseBulkLines();
  bulkLineCount.textContent = `${lines.length} ɴᴏᴍᴏʀ`;
}

async function runBulkCheck() {
  if (isBulkRunning || isCheckingSingle) return;
  const queue = parseBulkLines();
  if (!queue.length) {
    showError("Masukkan minimal satu nomor pada daftar pengecekan massal.");
    return;
  }

  clearError();
  isBulkRunning = true;
  bulkAbortFlag = false;
  bulkStartBtn.disabled = true;
  bulkBtnText.textContent = "◐ ʙᴇʀᴊᴀʟᴀɴ...";
  bulkStopBtn.classList.remove("hidden");
  bulkProgressCard.classList.remove("hidden");

  const total = queue.length;
  let processed = 0;
  let countReady = 0;
  let countCd = 0;
  let countBanned = 0;
  let countErr = 0;
  let cursor = 0;

  function refreshBulkProgress() {
    const pct = total > 0 ? Math.round((processed / total) * 100) : 0;
    bulkProgressLabel.textContent = `◐ ᴍᴇᴍᴘʀᴏsᴇs ${processed} / ${total}`;
    bulkProgressPct.textContent = `${pct}%`;
    bulkProgressFill.style.width = `${pct}%`;
    bulkStatReady.textContent = String(countReady);
    bulkStatCd.textContent = String(countCd);
    bulkStatBanned.textContent = String(countBanned);
    bulkStatError.textContent = String(countErr);
  }

  refreshBulkProgress();

  const workerCount = Math.min(Number(concurrencySelect.value) || 3, total);
  const forceNew = forceNewCheckbox.checked;

  async function worker() {
    while (!bulkAbortFlag) {
      const idx = cursor;
      cursor += 1;
      if (idx >= total) break;
      const target = queue[idx];
      try {
        const entry = await probeSingleApi(target, forceNew);
        renderActiveResult(entry);
        upsertHistory(entry);
        const cat = classifyCategory(entry.result);
        if (cat === "ready") countReady += 1;
        else if (cat === "cooldown") countCd += 1;
        else countBanned += 1;
      } catch (_) {
        countErr += 1;
      } finally {
        processed += 1;
        refreshBulkProgress();
      }
    }
  }

  await Promise.all(Array.from({ length: workerCount }, () => worker()));

  isBulkRunning = false;
  bulkStartBtn.disabled = false;
  bulkBtnText.textContent = "◈ ᴍᴜʟᴀɪ ᴄᴇᴋ ᴍᴀssᴀʟ";
  bulkStopBtn.classList.add("hidden");
  bulkProgressLabel.textContent = bulkAbortFlag
    ? `⊘ ᴅɪʜᴇɴᴛɪᴋᴀɴ (${processed} / ${total})`
    : `◈ sᴇʟᴇsᴀɪ (${processed} / ${total})`;
  showToast(bulkAbortFlag ? "Pengecekan massal dihentikan." : `Selesai memeriksa ${processed} nomor.`);
}

modeSingleTab.addEventListener("click", () => {
  modeSingleTab.classList.add("active");
  modeBulkTab.classList.remove("active");
  singleForm.classList.remove("hidden");
  bulkForm.classList.add("hidden");
  clearError();
});

modeBulkTab.addEventListener("click", () => {
  modeBulkTab.classList.add("active");
  modeSingleTab.classList.remove("active");
  bulkForm.classList.remove("hidden");
  singleForm.classList.add("hidden");
  updateBulkCounter();
  clearError();
});

pasteSingleBtn.addEventListener("click", async () => {
  try {
    const text = await navigator.clipboard.readText();
    if (text) {
      phoneInput.value = text.trim();
      phoneInput.focus();
    }
  } catch (_) {
    showToast("Izin clipboard ditolak browser.");
  }
});

bulkInput.addEventListener("input", updateBulkCounter);

importTxtInput.addEventListener("change", (e) => {
  const file = e.target.files && e.target.files[0];
  if (!file) return;
  const reader = new FileReader();
  reader.onload = () => {
    const content = String(reader.result || "").trim();
    if (content) {
      bulkInput.value = bulkInput.value ? `${bulkInput.value.trim()}\n${content}` : content;
      updateBulkCounter();
      showToast(`File ${file.name} berhasil dimuat.`);
    }
  };
  reader.readAsText(file);
  importTxtInput.value = "";
});

singleForm.addEventListener("submit", (e) => {
  e.preventDefault();
  runSingleCheck(phoneInput.value, forceNewCheckbox.checked);
});

bulkForm.addEventListener("submit", (e) => {
  e.preventDefault();
  runBulkCheck();
});

bulkStopBtn.addEventListener("click", () => {
  bulkAbortFlag = true;
});

resetAllSessionsBtn.addEventListener("click", () => {
  try {
    sessionStorage.removeItem(STORAGE_SESSION_KEY);
  } catch (_) {}
  showToast("Cache sesi & identitas perangkat direset.");
});

recheckCurrentBtn.addEventListener("click", () => {
  if (!currentEntry) return;
  phoneInput.value = currentEntry.result.phone;
  runSingleCheck(currentEntry.result.phone, forceNewCheckbox.checked);
});

copyCurrentBtn.addEventListener("click", async () => {
  if (!currentEntry) return;
  const r = currentEntry.result;
  const text = [
    `◈ ᴍᴇᴛᴀᴅᴇᴛᴇᴄᴛ ʀᴇᴘᴏʀᴛ`,
    `✧ Nomor   : ${r.phone} (${r.country})`,
    `✧ Status  : ${r.state}`,
    `✧ Cooldown: ${r.cooldownFormatted}`,
    `✧ Ket     : ${r.description}`
  ].join("\n");
  try {
    await navigator.clipboard.writeText(text);
    showToast("Laporan nomor disalin ke clipboard.");
  } catch (_) {}
});

toggleRawBtn.addEventListener("click", () => {
  rawOutput.classList.toggle("hidden");
});

filterTabs.addEventListener("click", (e) => {
  const pill = e.target.closest("[data-filter]");
  if (!pill) return;
  activeFilter = pill.getAttribute("data-filter");
  filterTabs.querySelectorAll(".filter-pill").forEach((el) => el.classList.remove("active"));
  pill.classList.add("active");
  renderHistory();
});

historySearch.addEventListener("input", renderHistory);

historyList.addEventListener("click", (e) => {
  const recheckBtn = e.target.closest("[data-recheck-phone]");
  if (recheckBtn) {
    e.stopPropagation();
    const ph = recheckBtn.getAttribute("data-recheck-phone");
    if (!ph) return;
    phoneInput.value = ph;
    runSingleCheck(ph, forceNewCheckbox.checked);
    return;
  }
  const row = e.target.closest("[data-inspect-phone]");
  if (row) {
    const ph = row.getAttribute("data-inspect-phone");
    const found = historyItems.find((x) => x.result.phone === ph);
    if (found) {
      renderActiveResult(found);
      resultSection.scrollIntoView({ behavior: "smooth", block: "nearest" });
    }
  }
});

copyReadyBtn.addEventListener("click", async () => {
  const readyNums = historyItems
    .filter((x) => classifyCategory(x.result) === "ready")
    .map((x) => x.result.phone);
  if (!readyNums.length) {
    showToast("Belum ada nomor dengan status Siap OTP.");
    return;
  }
  try {
    await navigator.clipboard.writeText(readyNums.join("\n"));
    showToast(`${readyNums.length} nomor Siap OTP disalin.`);
  } catch (_) {}
});

exportTxtBtn.addEventListener("click", () => {
  if (!historyItems.length) {
    showToast("Riwayat masih kosong.");
    return;
  }
  const ready = historyItems.filter((x) => classifyCategory(x.result) === "ready");
  const cd = historyItems.filter((x) => classifyCategory(x.result) === "cooldown");
  const blocked = historyItems.filter((x) => classifyCategory(x.result) === "blocked");

  const lines = [
    "◈ ᴍᴇᴛᴀᴅᴇᴛᴇᴄᴛ ᴘʀᴏ — ʟᴀᴘᴏʀᴀɴ ᴘᴇɴɢᴇᴄᴇᴋᴀɴ ᴄᴏᴏʟᴅᴏᴡɴ",
    `✧ Total Nomor : ${historyItems.length}`,
    `✧ Siap OTP    : ${ready.length}`,
    `✧ Cooldown    : ${cd.length}`,
    `✧ Ban/Blokir  : ${blocked.length}`,
    `✧ Waktu Ekspor: ${new Date().toLocaleString("id-ID")}`,
    "=================================================="
  ];

  if (ready.length) {
    lines.push("", "◈ ᴋᴀᴛᴇɢᴏʀɪ: sɪᴀᴘ ᴏᴛᴘ");
    ready.forEach((x) => lines.push(`${x.result.phone} | ${x.result.state} | ${x.result.country}`));
  }
  if (cd.length) {
    lines.push("", "◐ ᴋᴀᴛᴇɢᴏʀɪ: ᴄᴏᴏʟᴅᴏᴡɴ ᴀᴋᴛɪғ");
    cd.forEach((x) => lines.push(`${x.result.phone} | CD: ${x.result.cooldownFormatted} | ${x.result.country}`));
  }
  if (blocked.length) {
    lines.push("", "⊘ ᴋᴀᴛᴇɢᴏʀɪ: ʙᴀɴɴᴇᴅ / ʙʟᴏᴋɪʀ");
    blocked.forEach((x) => lines.push(`${x.result.phone} | ${x.result.state} | ${x.result.country}`));
  }

  const blob = new Blob([lines.join("\n")], { type: "text/plain;charset=utf-8" });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = `metadetect_pro_${Date.now()}.txt`;
  a.click();
  URL.revokeObjectURL(url);
  showToast("File .TXT berhasil diekspor.");
});

clearHistoryBtn.addEventListener("click", () => {
  historyItems = [];
  saveHistory();
  renderHistory();
  showToast("Seluruh riwayat dihapus.");
});

renderHistory();
setInterval(updateLiveTimers, 1000);
