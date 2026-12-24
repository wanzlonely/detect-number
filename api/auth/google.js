const {
  redis, rateLimit, verifyGoogleIdToken, isOwner, createSetupTicket,
  createSession, safeAccount, json, method
} = require("./_lib");

module.exports = async function handler(req, res) {
  if (!method(req, res, "POST")) return;
  try {
    if (!await rateLimit(req, "google-auth", 12, 600)) {
      return json(res, 429, { error: "Terlalu banyak percobaan. Coba lagi beberapa menit." });
    }

    const body = req.body || {};
    const google = await verifyGoogleIdToken(body.idToken, body.nonce);
    const accountId = await redis(["GET", "account:google:" + google.sub]);

    if (!accountId) {
      const setupToken = await createSetupTicket(google);
      return json(res, 200, {
        setupRequired: true,
        setupToken,
        google: { email: google.email, name: google.name, photo: google.picture }
      });
    }

    const raw = await redis(["GET", "account:" + accountId]);
    if (!raw) return json(res, 409, { error: "Data akun tidak ditemukan. Hubungi owner." });

    const account = JSON.parse(raw);
    if (isOwner(google) && account.role !== "owner") {
      account.role = "owner";
      await redis(["SET", "account:" + accountId, JSON.stringify(account)]);
    }

    const session = await createSession(account);
    return json(res, 200, {
      setupRequired: false,
      account: safeAccount(account),
      session
    });
  } catch (error) {
    return json(res, 401, { error: error.message || "Login Google gagal." });
  }
};
