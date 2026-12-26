module.exports = async function handler(req, res) {
  res.setHeader("Cache-Control", "no-store, max-age=0");
  if (req.method !== "GET") {
    return res.status(405).json({ error: "Method not allowed" });
  }

  const hasRedis = !!(process.env.UPSTASH_REDIS_REST_URL && process.env.UPSTASH_REDIS_REST_TOKEN);
  const hasGoogle = !!process.env.GOOGLE_WEB_CLIENT_ID;
  const hasOwner = !!(process.env.OWNER_EMAIL || process.env.OWNER_GOOGLE_SUB);

  let redisOk = false;
  if (hasRedis) {
    try {
      const response = await fetch(process.env.UPSTASH_REDIS_REST_URL, {
        method: "POST",
        headers: {
          Authorization: "Bearer " + process.env.UPSTASH_REDIS_REST_TOKEN,
          "Content-Type": "application/json"
        },
        body: JSON.stringify(["PING"])
      });
      if (response.ok) {
        const payload = await response.json();
        redisOk = payload.result === "PONG" || payload.result === "OK" || payload.result === true;
      }
    } catch (_) {
      redisOk = false;
    }
  }

  const ready = hasRedis && hasGoogle && redisOk;
  return res.status(ready ? 200 : 503).json({
    service: "metadetect-auth",
    ok: ready,
    checks: {
      redisConfigured: hasRedis,
      redisReachable: redisOk,
      googleClientConfigured: hasGoogle,
      ownerConfigured: hasOwner
    },
    time: new Date().toISOString()
  });
};
