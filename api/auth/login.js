const crypto = require("node:crypto");
const { redis, rateLimit, createSession, safeAccount, json, method } = require("./_lib");

function verifyPassword(password, salt, expectedHex) {
  return new Promise((resolve, reject) => {
    crypto.scrypt(password, salt, 64, (error, key) => {
      if (error) return reject(error);
      const expected = Buffer.from(expectedHex || "", "hex");
      const actual = key;
      resolve(expected.length === actual.length && crypto.timingSafeEqual(actual, expected));
    });
  });
}

module.exports = async function handler(req, res) {
  if (!method(req, res, "POST")) return;
  try {
    if (!await rateLimit(req, "password-login", 6, 900)) {
      return json(res, 429, { error: "Terlalu banyak percobaan login. Coba lagi nanti." }, req);
    }

    const body = req.body || {};
    const login = String(body.login || "").trim().toLowerCase();
    const password = String(body.password || "");
    if (!login || !password || password.length > 128) {
      return json(res, 400, { error: "Username/email dan password wajib diisi." }, req);
    }

    const accountId =
      await redis(["GET", "account:username:" + login]) ||
      await redis(["GET", "account:email:" + login]);

    if (!accountId) return json(res, 401, { error: "Akun atau password salah." }, req);
    const raw = await redis(["GET", "account:" + accountId]);
    if (!raw) return json(res, 401, { error: "Akun atau password salah." }, req);

    const account = JSON.parse(raw);
    if (!account.passwordSalt || !account.passwordHash ||
        !await verifyPassword(password, account.passwordSalt, account.passwordHash)) {
      return json(res, 401, { error: "Akun atau password salah." }, req);
    }

    const session = await createSession(account);
    return json(res, 200, { account: safeAccount(account), session }, req);
  } catch (error) {
    return json(res, 500, { error: error.message || "Login gagal." }, req);
  }
};
