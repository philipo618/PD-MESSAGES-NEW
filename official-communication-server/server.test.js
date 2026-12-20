import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { createOfficialServer, hashPassword, sanitizeHttpsUrl, sanitizeText, verifyPassword } from "./server.js";

async function startTestServer(envOverrides = {}) {
  const dataDir = fs.mkdtempSync(path.join(os.tmpdir(), "pd-official-test-"));
  const server = createOfficialServer({
    dataDir,
    maxLoginAttempts: 3,
    rateWindowMs: 60_000,
    env: envOverrides,
  });
  await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
  const { port } = server.address();
  const baseUrl = `http://127.0.0.1:${port}`;
  return {
    baseUrl,
    close: () =>
      new Promise((resolve) => {
        server.close(() => {
          fs.rmSync(dataDir, { recursive: true, force: true });
          resolve();
        });
      }),
  };
}

test("sanitizes HTML and rejects unsafe URL schemes", () => {
  assert.equal(sanitizeText("<b>Hello</b><script>alert(1)</script> World"), "Hello World");
  assert.equal(sanitizeHttpsUrl("https://example.com/news"), "https://example.com/news");
  assert.equal(sanitizeHttpsUrl("http://example.com/news"), "");
  assert.equal(sanitizeHttpsUrl("javascript:alert(1)"), "");
  assert.equal(sanitizeHttpsUrl("data:text/html,<script>alert(1)</script>"), "");
});

test("hashes and verifies passwords with scrypt", () => {
  const h = hashPassword("test-pass-1234");
  assert.ok(h.startsWith("scrypt:"));
  assert.equal(verifyPassword("test-pass-1234", h), true);
  assert.equal(verifyPassword("wrong-password", h), false);
});

test("enforces password-only auth, rate limiting, unauthorized blocking, logout revocation, and password rotation", async () => {
  const initialHash = hashPassword("secret-owner-99");
  const srv = await startTestServer({ ADMIN_PASSWORD_HASH: initialHash });
  try {
    // Unauthorized mutation blocked
    const unauth = await fetch(`${srv.baseUrl}/api/v1/admin/announcements`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ title: "Hi", body: "Blocked", publishNow: true }),
    });
    assert.equal(unauth.status, 401);

    // Wrong password rejected (3 times triggers rate limit)
    for (let i = 0; i < 3; i++) {
      const bad = await fetch(`${srv.baseUrl}/api/v1/admin/login`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ password: "nope" }),
      });
      assert.equal(bad.status, 401);
    }
    const limited = await fetch(`${srv.baseUrl}/api/v1/admin/login`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ password: "secret-owner-99" }),
    });
    assert.equal(limited.status, 429);
  } finally {
    await srv.close();
  }

  // Fresh server for valid login -> create -> edit -> publish -> sync -> read -> logout -> change password
  const srv2 = await startTestServer({ ADMIN_PASSWORD_HASH: hashPassword("owner-alpha-123") });
  try {
    const loginRes = await fetch(`${srv2.baseUrl}/api/v1/admin/login`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ password: "owner-alpha-123" }),
    });
    assert.equal(loginRes.status, 200);
    const { token } = await loginRes.json();
    assert.ok(token);

    // Reject javascript: action URL
    const badUrl = await fetch(`${srv2.baseUrl}/api/v1/admin/announcements`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` },
      body: JSON.stringify({
        title: "Unsafe",
        body: "Body",
        actionUrl: "javascript:alert(1)",
        publishNow: true,
      }),
    });
    assert.equal(badUrl.status, 400);

    // Create draft with HTML that must be stripped
    const createRes = await fetch(`${srv2.baseUrl}/api/v1/admin/announcements`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` },
      body: JSON.stringify({
        title: "<b>Welcome</b>",
        body: "Hello <script>evil()</script>users!",
        category: "ANNOUNCEMENT",
        priority: "HIGH",
        actionUrl: "https://example.com/details",
        publishNow: false,
      }),
    });
    assert.equal(createRes.status, 201);
    const created = (await createRes.json()).announcement;
    assert.equal(created.status, "DRAFT");
    assert.equal(created.title, "Welcome");
    assert.equal(created.body, "Hello users!");

    // Not visible in public feed yet
    const feedDraft = await (await fetch(`${srv2.baseUrl}/api/v1/announcements`)).json();
    assert.equal(feedDraft.announcements.length, 0);

    // Publish
    const pubRes = await fetch(`${srv2.baseUrl}/api/v1/admin/announcements/${created.id}/publish`, {
      method: "POST",
      headers: { Authorization: `Bearer ${token}` },
    });
    assert.equal(pubRes.status, 200);

    // Sync from device records delivery
    const feedPub = await (await fetch(`${srv2.baseUrl}/api/v1/announcements?deviceId=dev-1`)).json();
    assert.equal(feedPub.announcements.length, 1);
    assert.equal(feedPub.announcements[0].id, created.id);

    // Read receipt increments read count
    const readRes = await fetch(`${srv2.baseUrl}/api/v1/announcements/${created.id}/read`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ deviceId: "dev-1" }),
    });
    assert.equal(readRes.status, 200);

    const stats = await (
      await fetch(`${srv2.baseUrl}/api/v1/admin/stats`, {
        headers: { Authorization: `Bearer ${token}` },
      })
    ).json();
    assert.equal(stats.published, 1);
    assert.equal(stats.totalDeliveries, 1);
    assert.equal(stats.totalReads, 1);

    // Edit creates editHistory entry
    const editRes = await fetch(`${srv2.baseUrl}/api/v1/admin/announcements/${created.id}`, {
      method: "PUT",
      headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` },
      body: JSON.stringify({
        title: "Welcome Updated",
        body: "Edited message",
        category: "FEATURE",
        priority: "NORMAL",
        publishNow: true,
      }),
    });
    assert.equal(editRes.status, 200);
    const edited = (await editRes.json()).announcement;
    assert.ok(edited.editHistory.length >= 2);

    // Change password invalidates old token and requires new password
    const pwdRes = await fetch(`${srv2.baseUrl}/api/v1/admin/change-password`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` },
      body: JSON.stringify({ currentPassword: "owner-alpha-123", newPassword: "owner-beta-456" }),
    });
    assert.equal(pwdRes.status, 200);
    const rotated = await pwdRes.json();
    assert.ok(rotated.token);

    const oldTokenCheck = await fetch(`${srv2.baseUrl}/api/v1/admin/stats`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    assert.equal(oldTokenCheck.status, 401);

    // Logout revokes new token
    await fetch(`${srv2.baseUrl}/api/v1/admin/logout`, {
      method: "POST",
      headers: { Authorization: `Bearer ${rotated.token}` },
    });
    const afterLogout = await fetch(`${srv2.baseUrl}/api/v1/admin/stats`, {
      headers: { Authorization: `Bearer ${rotated.token}` },
    });
    assert.equal(afterLogout.status, 401);
  } finally {
    await srv2.close();
  }
});

test("supports admin custom channel name and validated PNG/HTTPS avatar with reset", async () => {
  const srv = await startTestServer({ ADMIN_PASSWORD_HASH: hashPassword("profile-pass-123") });
  try {
    const loginRes = await fetch(`${srv.baseUrl}/api/v1/admin/login`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ password: "profile-pass-123" }),
    });
    const { token } = await loginRes.json();

    // Update display name + valid HTTPS avatar URL
    const putRes = await fetch(`${srv.baseUrl}/api/v1/admin/profile`, {
      method: "PUT",
      headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` },
      body: JSON.stringify({
        displayName: "<b>PD Official Team</b>",
        avatarUrl: "https://example.com/pd-avatar.png",
      }),
    });
    assert.equal(putRes.status, 200);
    const putData = await putRes.json();
    assert.equal(putData.channelProfile.displayName, "PD Official Team");
    assert.equal(putData.channelProfile.avatarUrl, "https://example.com/pd-avatar.png");

    // Reject javascript: or non-HTTPS URL
    const badUrl = await fetch(`${srv.baseUrl}/api/v1/admin/profile`, {
      method: "PUT",
      headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` },
      body: JSON.stringify({ avatarUrl: "javascript:alert(1)" }),
    });
    assert.equal(badUrl.status, 400);

    // Reject SVG/non-image upload
    const svgRes = await fetch(`${srv.baseUrl}/api/v1/admin/profile/avatar`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` },
      body: JSON.stringify({
        imageBase64: "data:image/svg+xml;base64," + Buffer.from("<svg><script>alert(1)</script></svg>").toString("base64"),
      }),
    });
    assert.equal(svgRes.status, 400);

    // Accept valid 1x1 PNG image upload
    const pngBase64 =
      "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==";
    const upRes = await fetch(`${srv.baseUrl}/api/v1/admin/profile/avatar`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` },
      body: JSON.stringify({ imageBase64: `data:image/png;base64,${pngBase64}` }),
    });
    assert.equal(upRes.status, 200);
    const upData = await upRes.json();
    assert.ok(upData.channelProfile.avatarUrl.startsWith("/api/v1/channel/avatar?v="));

    // Public announcements payload includes channelProfile
    const feed = await (await fetch(`${srv.baseUrl}/api/v1/announcements`)).json();
    assert.equal(feed.channelProfile.displayName, "PD Official Team");
    assert.equal(feed.channelProfile.avatarUrl, upData.channelProfile.avatarUrl);

    // Avatar endpoint serves image bytes with PNG Content-Type
    const imgRes = await fetch(`${srv.baseUrl}${upData.channelProfile.avatarUrl}`);
    assert.equal(imgRes.status, 200);
    assert.equal(imgRes.headers.get("content-type"), "image/png");

    // Reset avatar clears stored file
    const delRes = await fetch(`${srv.baseUrl}/api/v1/admin/profile/avatar`, {
      method: "DELETE",
      headers: { Authorization: `Bearer ${token}` },
    });
    assert.equal(delRes.status, 200);
    const delData = await delRes.json();
    assert.equal(delData.channelProfile.avatarUrl, "");
    const afterDel = await fetch(`${srv.baseUrl}/api/v1/channel/avatar`);
    assert.equal(afterDel.status, 404);
  } finally {
    await srv.close();
  }
});
