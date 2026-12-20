// Admin Dashboard client using safe DOM textContent updates only (zero innerHTML).
// Bearer session token stays strictly in memory — never stored in localStorage/cookies.

let sessionToken = null;
let editingId = null;

const el = (id) => document.getElementById(id);

function setVisible(node, show) {
  node.classList.toggle("hidden", !show);
}

function showMessage(node, text) {
  node.textContent = text || "";
  setVisible(node, Boolean(text));
}

async function api(path, options = {}) {
  const headers = { Accept: "application/json", ...(options.headers || {}) };
  if (sessionToken) headers.Authorization = `Bearer ${sessionToken}`;
  if (options.body) headers["Content-Type"] = "application/json";
  const res = await fetch(path, {
    method: options.method || "GET",
    headers,
    body: options.body ? JSON.stringify(options.body) : undefined,
  });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    if (res.status === 401 && sessionToken) {
      clearSession();
    }
    throw new Error(data.error || `Request failed (${res.status})`);
  }
  return data;
}

function clearSession() {
  sessionToken = null;
  setVisible(el("loginCard"), true);
  setVisible(el("dashboard"), false);
  setVisible(el("topbarActions"), false);
}

function resetComposer() {
  editingId = null;
  el("composerTitle").textContent = "Compose Announcement";
  setVisible(el("cancelEditBtn"), false);
  el("composerForm").reset();
  showMessage(el("composerError"), "");
}

function buildPayload(publishNow) {
  const scheduleRaw = el("scheduleInput").value;
  const scheduledAt = scheduleRaw ? new Date(scheduleRaw).getTime() : null;
  return {
    title: el("titleInput").value.trim(),
    body: el("bodyInput").value.trim(),
    category: el("categorySelect").value,
    priority: el("prioritySelect").value,
    audience: el("audienceSelect").value,
    attachmentUrl: el("attachmentInput").value.trim(),
    actionUrl: el("actionUrlInput").value.trim(),
    actionLabel: el("actionLabelInput").value.trim(),
    scheduledAt: Number.isFinite(scheduledAt) ? scheduledAt : null,
    isPinned: el("pinnedCheckbox").checked,
    publishNow,
  };
}

function populateComposer(record) {
  editingId = record.id;
  el("composerTitle").textContent = "Edit Announcement";
  setVisible(el("cancelEditBtn"), true);
  el("titleInput").value = record.title || "";
  el("bodyInput").value = record.body || "";
  el("categorySelect").value = record.category || "ANNOUNCEMENT";
  el("prioritySelect").value = record.priority || "NORMAL";
  el("audienceSelect").value = record.audience || "ALL";
  el("attachmentInput").value = record.attachmentUrl || "";
  el("actionUrlInput").value = record.actionUrl || "";
  el("actionLabelInput").value = record.actionLabel || "";
  el("pinnedCheckbox").checked = Boolean(record.isPinned);
  if (record.scheduledAt) {
    const dt = new Date(record.scheduledAt);
    const localIso = new Date(dt.getTime() - dt.getTimezoneOffset() * 60000).toISOString().slice(0, 16);
    el("scheduleInput").value = localIso;
  } else {
    el("scheduleInput").value = "";
  }
  showMessage(el("composerNotice"), "");
  showMessage(el("composerError"), "");
  window.scrollTo({ top: 0, behavior: "smooth" });
}

function renderHistory(records) {
  const container = el("historyList");
  while (container.firstChild) container.removeChild(container.firstChild);
  if (!records.length) {
    const empty = document.createElement("p");
    empty.className = "muted";
    empty.textContent = "No announcements found.";
    container.appendChild(empty);
    return;
  }
  for (const rec of records) {
    const card = document.createElement("article");
    card.className = "history-item";

    const head = document.createElement("div");
    head.className = "history-head";
    const title = document.createElement("h3");
    title.className = "history-title";
    title.textContent = rec.title;
    const badge = document.createElement("span");
    badge.className = `badge ${rec.status}`;
    badge.textContent = rec.status;
    head.appendChild(title);
    head.appendChild(badge);

    const meta = document.createElement("p");
    meta.className = "history-meta";
    const ts = rec.publishedAt || rec.scheduledAt || rec.updatedAt || rec.createdAt;
    const when = ts ? new Date(ts).toLocaleString() : "";
    const edits = (rec.editHistory || []).length;
    meta.textContent = `${rec.category} • ${rec.priority} • Delivered: ${rec.deliveredCount} • Reads: ${rec.readCount}${edits ? ` • Edits: ${edits}` : ""}${when ? ` • ${when}` : ""}`;

    const actions = document.createElement("div");
    actions.className = "history-actions";

    const editBtn = document.createElement("button");
    editBtn.type = "button";
    editBtn.className = "btn btn-outline btn-sm";
    editBtn.textContent = "Edit";
    editBtn.addEventListener("click", () => populateComposer(rec));
    actions.appendChild(editBtn);

    if (rec.status !== "PUBLISHED") {
      const pubBtn = document.createElement("button");
      pubBtn.type = "button";
      pubBtn.className = "btn btn-success btn-sm";
      pubBtn.textContent = "Publish";
      pubBtn.addEventListener("click", () => runStatusAction(rec.id, "publish"));
      actions.appendChild(pubBtn);
    }

    if (rec.status !== "ARCHIVED") {
      const archBtn = document.createElement("button");
      archBtn.type = "button";
      archBtn.className = "btn btn-outline btn-sm";
      archBtn.textContent = "Archive";
      archBtn.addEventListener("click", () => runStatusAction(rec.id, "archive"));
      actions.appendChild(archBtn);
    }

    card.appendChild(head);
    card.appendChild(meta);
    card.appendChild(actions);
    container.appendChild(card);
  }
}

function applyChannelProfile(profile) {
  const name = profile?.displayName || "PD MESSAGES OFFICIAL";
  const avatarUrl = profile?.avatarUrl || "";
  el("profileNameInput").value = name;
  el("profileUrlInput").value = avatarUrl.startsWith("https://") ? avatarUrl : "";
  const img = el("profileAvatarPreview");
  const fallback = el("profileAvatarFallback");
  if (avatarUrl) {
    img.src = avatarUrl;
    setVisible(img, true);
    setVisible(fallback, false);
  } else {
    img.removeAttribute("src");
    setVisible(img, false);
    setVisible(fallback, true);
  }
}

async function refreshDashboard() {
  const status = el("historyFilter").value;
  const query = status ? `?status=${encodeURIComponent(status)}` : "";
  const [stats, list, prof] = await Promise.all([
    api("/api/v1/admin/stats"),
    api(`/api/v1/admin/announcements${query}`),
    api("/api/v1/admin/profile"),
  ]);
  el("statPublished").textContent = String(stats.published ?? 0);
  el("statScheduled").textContent = String(stats.scheduled ?? 0);
  el("statDraft").textContent = String(stats.draft ?? 0);
  el("statReads").textContent = String(stats.totalReads ?? 0);
  el("statDeliveries").textContent = String(stats.totalDeliveries ?? 0);
  renderHistory(list.announcements || []);
  applyChannelProfile(prof.channelProfile);
}

async function saveAnnouncement(publishNow) {
  showMessage(el("composerError"), "");
  showMessage(el("composerNotice"), "");
  const payload = buildPayload(publishNow);
  try {
    const path = editingId
      ? `/api/v1/admin/announcements/${encodeURIComponent(editingId)}`
      : "/api/v1/admin/announcements";
    const method = editingId ? "PUT" : "POST";
    await api(path, { method, body: payload });
    resetComposer();
    showMessage(
      el("composerNotice"),
      publishNow ? "Announcement published." : payload.scheduledAt ? "Announcement scheduled." : "Draft saved."
    );
    await refreshDashboard();
  } catch (err) {
    showMessage(el("composerError"), err.message);
  }
}

async function runStatusAction(id, action) {
  try {
    await api(`/api/v1/admin/announcements/${encodeURIComponent(id)}/${action}`, { method: "POST" });
    await refreshDashboard();
  } catch (err) {
    showMessage(el("composerError"), err.message);
  }
}

el("loginForm").addEventListener("submit", async (e) => {
  e.preventDefault();
  showMessage(el("loginError"), "");
  const password = el("loginPassword").value;
  el("loginPassword").value = "";
  try {
    const data = await api("/api/v1/admin/login", { method: "POST", body: { password } });
    sessionToken = data.token;
    setVisible(el("loginCard"), false);
    setVisible(el("dashboard"), true);
    setVisible(el("topbarActions"), true);
    await refreshDashboard();
  } catch (err) {
    showMessage(el("loginError"), err.message);
  }
});

el("logoutBtn").addEventListener("click", async () => {
  try {
    await api("/api/v1/admin/logout", { method: "POST" });
  } catch {}
  clearSession();
});

el("refreshBtn").addEventListener("click", () => refreshDashboard().catch(() => {}));
el("historyFilter").addEventListener("change", () => refreshDashboard().catch(() => {}));
el("cancelEditBtn").addEventListener("click", resetComposer);

el("composerForm").addEventListener("submit", (e) => {
  e.preventDefault();
  saveAnnouncement(true);
});

el("saveDraftBtn").addEventListener("click", () => saveAnnouncement(false));

el("previewBtn").addEventListener("click", () => {
  el("previewTitle").textContent = el("titleInput").value.trim() || "Untitled";
  el("previewMeta").textContent = `${el("categorySelect").value} • ${el("prioritySelect").value} • ${el("audienceSelect").value}`;
  el("previewBody").textContent = el("bodyInput").value.trim();
  el("previewDialog").showModal();
});
el("closePreviewBtn").addEventListener("click", () => el("previewDialog").close());

el("openPasswordModalBtn").addEventListener("click", () => {
  el("changePasswordForm").reset();
  showMessage(el("passwordError"), "");
  el("passwordDialog").showModal();
});
el("closePasswordBtn").addEventListener("click", () => el("passwordDialog").close());

el("saveProfileBtn").addEventListener("click", async () => {
  showMessage(el("profileError"), "");
  showMessage(el("profileNotice"), "");
  try {
    const displayName = el("profileNameInput").value.trim();
    const avatarUrl = el("profileUrlInput").value.trim();
    const res = await api("/api/v1/admin/profile", {
      method: "PUT",
      body: { displayName, avatarUrl },
    });
    applyChannelProfile(res.channelProfile);
    showMessage(el("profileNotice"), "Channel profile saved.");
  } catch (err) {
    showMessage(el("profileError"), err.message);
  }
});

el("profileFileInput").addEventListener("change", async (e) => {
  const file = e.target.files?.[0];
  e.target.value = "";
  if (!file) return;
  showMessage(el("profileError"), "");
  showMessage(el("profileNotice"), "");
  if (file.size > 512 * 1024) {
    showMessage(el("profileError"), "Please choose a PNG, JPEG, or WebP image under 512 KB.");
    return;
  }
  const reader = new FileReader();
  reader.onload = async () => {
    try {
      const res = await api("/api/v1/admin/profile/avatar", {
        method: "POST",
        body: { imageBase64: String(reader.result || "") },
      });
      applyChannelProfile(res.channelProfile);
      showMessage(el("profileNotice"), "Profile picture uploaded.");
    } catch (err) {
      showMessage(el("profileError"), err.message);
    }
  };
  reader.onerror = () => showMessage(el("profileError"), "Could not read selected image.");
  reader.readAsDataURL(file);
});

el("resetAvatarBtn").addEventListener("click", async () => {
  showMessage(el("profileError"), "");
  showMessage(el("profileNotice"), "");
  try {
    const res = await api("/api/v1/admin/profile/avatar", { method: "DELETE" });
    applyChannelProfile(res.channelProfile);
    showMessage(el("profileNotice"), "Profile picture reset to default PD logo.");
  } catch (err) {
    showMessage(el("profileError"), err.message);
  }
});

el("changePasswordForm").addEventListener("submit", async (e) => {
  e.preventDefault();
  showMessage(el("passwordError"), "");
  const currentPassword = el("currentPwd").value;
  const newPassword = el("newPwd").value;
  const confirmPwd = el("confirmPwd").value;
  if (newPassword !== confirmPwd) {
    showMessage(el("passwordError"), "New passwords do not match.");
    return;
  }
  try {
    const res = await api("/api/v1/admin/change-password", {
      method: "POST",
      body: { currentPassword, newPassword },
    });
    if (res.token) sessionToken = res.token;
    el("passwordDialog").close();
    showMessage(el("composerNotice"), "Admin password updated.");
  } catch (err) {
    showMessage(el("passwordError"), err.message);
  }
});
