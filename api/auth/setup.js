const crypto = require("node:crypto");
const {
  redis, sha256, rateLimit, isOwner, createSession, safeAccount, json, method
} = require("./_lib");

const CREATE_ACCOUNT_SCRIPT = [
  "if redis.call('EXISTS', KEYS[5]) ~= 1 then return 'SETUP_EXPIRED' end",
  "if redis.call('EXISTS', KEYS[1]) == 1 then return 'GOOGLE_EXISTS' end",
  "if redis.call('EXISTS', KEYS[2]) == 1 then return 'USERNAME_EXISTS' end",
  "if redis.call('EXISTS', KEYS[3]) == 1 then return 'EMAIL_EXISTS' end",
  "if redis.call('EXISTS', KEYS[4]) == 1 then return 'ACCOUNT_ID_EXISTS' end",
  "redis.call('SET', KEYS[1], ARGV[1])",
  "redis.call('SET', KEYS[2], ARGV[1])",
  "redis.call('SET', KEYS[3], ARGV[1])",
  "redis.call('SET', KEYS[4], ARGV[2])",
  "redis.call('DEL', KEYS[5])",
  "return 'OK'"
].join("\n");

module.exports = async function handler(req, res) {
  if (!method(req, res, "POST")) return;
  try {
    if (!await rateLimit(req, "account-setup", 8, 600)) {
      return json(res, 429, { error: "Terlalu banyak percobaan pendaftaran. Coba lagi nanti." });
    }

    const body = req.body || {};
    const setupToken = String(body.setupToken || "");
    if (setupToken.length < 40 || setupToken.length > 100) {
      return json(res, 400, { error: "Sesi pendaftaran tidak valid. Masuk dengan Google kembali." });
    }

    const setupKey = "auth:setup:" + sha256(setupToken);
    const googleRaw = await redis(["GET", setupKey]);
    if (!googleRaw) return json(res, 401, { error: "Sesi pendaftaran kedaluwarsa. Masuk dengan Google kembali." });
    const google = JSON.parse(googleRaw);

    const username = String(body.username || "").trim().toLowerCase();
    const password = String(body.password || "");
    const displayName = String(body.displayName || google.name || "").trim();

    if (!/^[a-z0-9_]{3,20}$/.test(username)) {
      return json(res, 400, { error: "Username harus 3–20 karakter, huruf kecil, angka, atau underscore." });
    }
    if (password.length < 10 || password.length > 128) {
      return json(res, 400, { error: "Password harus 10–128 karakter." });
    }
    if (!displayName || displayName.length > 40) {
      return json(res, 400, { error: "Nama tampilan harus 1–40 karakter." });
    }

    const accountId = "MD-" + crypto.randomBytes(8).toString("hex").toUpperCase();
    const passwordSalt = crypto.randomBytes(16).toString("hex");
    const passwordHash = await new Promise((resolve, reject) => {
      crypto.scrypt(password, passwordSalt, 64, (error, key) =>
        error ? reject(error) : resolve(key.toString("hex"))
      );
    });

    const account = {
      id: accountId,
      googleSub: google.sub,
      email: google.email,
      username,
      displayName,
      photo: google.picture || "",
      passwordSalt,
      passwordHash,
      createdAt: new Date().toISOString(),
      role: isOwner(google) ? "owner" : "user"
    };

    const result = await redis([
      "EVAL", CREATE_ACCOUNT_SCRIPT, "5",
      "account:google:" + google.sub,
      "account:username:" + username,
      "account:email:" + google.email,
      "account:" + accountId,
      setupKey,
      accountId,
      JSON.stringify(account)
    ]);

    if (result === "USERNAME_EXISTS") return json(res, 409, { error: "Username sudah digunakan." });
    if (result === "EMAIL_EXISTS" || result === "GOOGLE_EXISTS") {
      return json(res, 409, { error: "Akun Google ini sudah terdaftar." });
    }
    if (result === "SETUP_EXPIRED") {
      return json(res, 401, { error: "Sesi pendaftaran kedaluwarsa. Masuk dengan Google kembali." });
    }
    if (result !== "OK") return json(res, 500, { error: "Akun tidak dapat dibuat. Coba kembali." });

    const session = await createSession(account);
    return json(res, 201, { account: safeAccount(account), session });
  } catch (error) {
    return json(res, 500, { error: error.message || "Pembuatan akun gagal." });
  }
};
