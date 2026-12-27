const { getBearer, revokeSession, rateLimit, json, method } = require("./'_lib");

module.exports = async function handler(req, res) {
  if (!method(req, res, "POST")) return;
  try {
    if (!await rateLimit(req, "logout", 30, 600)) {
      return json(res, 429, { error: "Terlalu banyak permintaan logout." }, req);
    }
    await revokeSession(getBearer(req));
    return json(res, 200, { success: true }, req);
  } catch (error) {
    return json(res, 503, { error: "Sesi tidak dapat ditutup dari server." }, req);
  }
};
