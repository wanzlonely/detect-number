const { rateLimit, issueNonce, json, method } = require("./_lib");

module.exports = async function handler(req, res) {
  if (!method(req, res, "POST")) return;
  try {
    if (!await rateLimit(req, "auth-nonce", 20, 600)) {
      return json(res, 429, { error: "Terlalu banyak permintaan login. Coba lagi nanti." });
    }
    return json(res, 200, { nonce: await issueNonce(), expiresIn: 300 });
  } catch (error) {
    return json(res, 503, { error: "Layanan login sedang tidak tersedia." });
  }
};
