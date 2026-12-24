const crypto = require("node:crypto");

const redisUrl = process.env.UPSTASH_REDIS_REST_URL;
const redisToken = process.env.UPSTASH_REDIS_REST_TOKEN;
const SESSION_TTL_SECONDS = 30 * 24 * 60 * 60;

function requiredEnv() {
  if (!redisUrl || !redisToken) {
    throw new Error("Account storage is not configured");
  }
}

async function redis(command) {
  requiredEnv();
  const response = await fetch(redisUrl, {
    method: "POST",
    headers: {
      Authorization: "Bearer " + redisToken,
      "Content-Type": "application/json"
    },
    body: JSON.stringify(command)
  });
  if (!response.ok) throw new Error("Account storage unavailable");
  const payload = await response.json();
  if (payload.error) throw new Error("Account storage operation failed");
  return payload.result;
}

function sha256(value) {
  return crypto.createHash("sha256").update(String(value)).digest("hex");
}

function clientIp(req) {
  const realIp = req.headers && req.headers["x-real-ip"];
  const forwarded = req.headers && req.headers["x-forwarded-for"];
  return String(realIp || (Array.isArray(forwarded) ? forwarded[0] : forwarded) || "unknown")
    .split(",")[0].trim().slice(0, 100);
}

async function rateLimit(req, bucket, limit, windowSeconds) {
  const key = "rate:" + sha256(bucket + ":" + clientIp(req));
  const count = Number(await redis(["INCR", key]));
  if (count === 1) await redis(["EXPIRE", key, windowSeconds]);
  return count <= limit;
}

async function issueNonce() {
  const nonce = crypto.randomBytes(32).toString("base64url");
  await redis(["SET", "auth:nonce:" + sha256(nonce), "1", "EX", 300, "NX"]);
  return nonce;
}

async function verifyGoogleIdToken(idToken, nonce) {
  if (typeof idToken !== "string" || idToken.length < 100 || idToken.length > 12000) {
    throw new Error("Google ID token is invalid");
  }
  if (typeof nonce !== "string" || nonce.length < 32 || nonce.length > 200) {
    throw new Error("Google sign-in challenge is invalid");
  }

  const parts = idToken.split(".");
  if (parts.length !== 3) throw new Error("Google ID token is malformed");

  let claims;
  try {
    claims = JSON.parse(Buffer.from(parts[1], "base64url").toString("utf8"));
  } catch {
    throw new Error("Google ID token is malformed");
  }
  if (claims.nonce !== nonce) throw new Error("Google sign-in challenge mismatch");

  const response = await fetch(
    "https://oauth2.googleapis.com/tokeninfo?id_token=" + encodeURIComponent(idToken)
  );
  if (!response.ok) throw new Error("Google token verification failed");
  const details = await response.json();

  const expectedAudience = process.env.GOOGLE_WEB_CLIENT_ID;
  if (!expectedAudience || details.aud !== expectedAudience) {
    throw new Error("Google OAuth audience mismatch");
  }
  if (!["accounts.google.com", "https://accounts.google.com"].includes(details.iss)) {
    throw new Error("Google token issuer is invalid");
  }
  if (details.email_verified !== "true" || !details.sub || !details.email) {
    throw new Error("Google email is not verified");
  }
  if (details.sub !== claims.sub || details.email.toLowerCase() !== String(claims.email || "").toLowerCase()) {
    throw new Error("Google token claims do not match");
  }
  if (!Number.isFinite(Number(details.exp)) || Number(details.exp) * 1000 <= Date.now()) {
    throw new Error("Google token has expired");
  }

  const consumed = await redis(["GETDEL", "auth:nonce:" + sha256(nonce)]);
  if (consumed !== "1") throw new Error("Google sign-in challenge expired or already used");

  return {
    sub: details.sub,
    email: details.email.toLowerCase(),
    name: details.name || details.given_name || details.email.split("@")[0],
    picture: details.picture || ""
  };
}

function isOwner(google) {
  const ownerSub = String(process.env.OWNER_GOOGLE_SUB || "");
  const ownerEmail = String(process.env.OWNER_EMAIL || "").trim().toLowerCase();
  return (ownerSub && google.sub === ownerSub) ||
    (ownerEmail && google.email === ownerEmail);
}

async function createSetupTicket(google) {
  const token = crypto.randomBytes(32).toString("base64url");
  const result = await redis([
    "SET",
    "auth:setup:" + sha256(token),
    JSON.stringify(google),
    "EX",
    600,
    "NX"
  ]);
  if (result !== "OK") throw new Error("Could not create account setup ticket");
  return token;
}

async function createSession(account) {
  const token = crypto.randomBytes(32).toString("base64url");
  const result = await redis([
    "SET",
    "session:" + sha256(token),
    account.id,
    "EX",
    SESSION_TTL_SECONDS
  ]);
  if (result !== "OK") throw new Error("Could not create account session");
  return token;
}

function getBearer(req) {
  const header = String((req.headers && req.headers.authorization) || "");
  const match = header.match(/^Bearer\s+([A-Za-z0-9_-]{40,100})$/i);
  return match ? match[1] : "";
}

async function verifySession(req) {
  const token = getBearer(req);
  if (!token) return null;
  const accountId = await redis(["GET", "session:" + sha256(token)]);
  if (!accountId) return null;
  const raw = await redis(["GET", "account:" + accountId]);
  if (!raw) return null;
  return { token, account: JSON.parse(raw) };
}

async function revokeSession(token) {
  if (!token) return;
  await redis(["DEL", "session:" + sha256(token)]);
}

function safeAccount(account) {
  return {
    accountId: account.id,
    username: account.username,
    email: account.email,
    displayName: account.displayName,
    photo: account.photo || "",
    role: account.role === "owner" ? "owner" : "user",
    createdAt: account.createdAt
  };
}

function json(res, status, body) {
  res.setHeader("Cache-Control", "no-store, max-age=0");
  res.setHeader("Pragma", "no-cache");
  return res.status(status).json(body);
}

function method(req, res, expected) {
  if (req.method !== expected) {
    json(res, 405, { error: "Method not allowed" });
    return false;
  }
  return true;
}

module.exports = {
  redis,
  sha256,
  rateLimit,
  issueNonce,
  verifyGoogleIdToken,
  isOwner,
  createSetupTicket,
  createSession,
  getBearer,
  verifySession,
  revokeSession,
  safeAccount,
  json,
  method
};
