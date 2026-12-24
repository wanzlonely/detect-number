const { rateLimit, verifySession, safeAccount, redis, json, method } = require("../auth/_lib");

module.exports = async function handler(req, res) {
  if (!method(req, res, "GET")) return;
  try {
    const session = await verifySession(req);
    if (!session) return json(res, 401, { error: "Silakan login kembali." });
    if (session.account.role !== "owner") return json(res, 403, { error: "Akses khusus owner." });
    if (!await rateLimit(req, "owner-account-search", 30, 60)) {
      return json(res, 429, { error: "Terlalu banyak pencarian. Coba lagi sebentar." });
    }

    const query = String((req.query && req.query.q) || "").trim().toLowerCase();
    if (query.length < 3 || query.length > 120) {
      return json(res, 400, { error: "Masukkan Account ID, username, atau email (3–120 karakter)." });
    }

    if (/^md-[a-f0-9]{16}$/i.test(query)) {
      const rawById = await redis(["GET", "account:" + query.toUpperCase()]);
      if (rawById) {
        return json(res, 200, { account: safeAccount(JSON.parse(rawById)) });
      }
    }

    const accountId =
      await redis(["GET", "account:username:" + query]) ||
      await redis(["GET", "account:email:" + query]);

    if (!accountId) return json(res, 404, { error: "Akun tidak ditemukan." });
    const raw = await redis(["GET", "account:" + accountId]);
    if (!raw) return json(res, 404, { error: "Akun tidak ditemukan." });
    return json(res, 200, { account: safeAccount(JSON.parse(raw)) });
  } catch (error) {
    return json(res, 503, { error: "Pencarian akun sedang tidak tersedia." });
  }
};
