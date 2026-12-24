const { verifySession, safeAccount, json, method } = require("./_lib");

module.exports = async function handler(req, res) {
  if (!method(req, res, "GET")) return;
  try {
    const session = await verifySession(req);
    if (!session) return json(res, 401, { error: "Sesi login tidak berlaku. Masuk kembali." });
    return json(res, 200, { account: safeAccount(session.account) });
  } catch (error) {
    return json(res, 503, { error: "Tidak dapat memeriksa sesi akun." });
  }
};
