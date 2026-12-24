const { getBearer, revokeSession, json, method } = require("./_lib");

module.exports = async function handler(req, res) {
  if (!method(req, res, "POST")) return;
  try {
    await revokeSession(getBearer(req));
    return json(res, 200, { success: true });
  } catch (error) {
    return json(res, 503, { error: "Sesi tidak dapat ditutup dari server." });
  }
};
