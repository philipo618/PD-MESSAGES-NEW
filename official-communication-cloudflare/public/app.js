// PD MESSAGES OFFICIAL — Hub, Feedback/Reactions & Admin Dashboard Client
// Strict CSP compliance: zero innerHTML, zero inline styles, zero inline scripts.
// Admin Bearer session token stays strictly in memory — never stored in localStorage/cookies.
// Only a random anonymous clientId is persisted in localStorage so users can change/remove their own reactions.

const REACTION_META = [
  { key: "love", emoji: "❤️", label: "Love" },
  { key: "like", emoji: "👍", label: "Like" },
  { key: "funny", emoji: "😂", label: "Funny" },
  { key: "wow", emoji: "😮", label: "Wow" },
  { key: "sad", emoji: "😢", label: "Sad" },
  { key: "dislike", emoji: "👎", label: "Dislike" },
];
const REACTION_BY_KEY = Object.fromEntries(REACTION_META.map((r) => [r.key, r]));
const MAX_COMMENT_LENGTH = 1000;
const CLIENT_ID_STORAGE_KEY = "pd_official_feedback_client_id";

let sessionToken = null;
let editingId = null;
let selectedComposerReaction = "";
let activePopoverKey = ""; // `${targetType}:${targetId}`
let pendingDeleteFeedbackId = null;
let currentView = "hub";
let currentAdminTab = "announcements";

const el = (id) => document.getElementById(id);

function getOrCreateClientId() {
  try {
    const existing = localStorage.getItem(CLIENT_ID_STORAGE_KEY);
    if (existing && /^[a-zA-Z0-9_-]{8,80}$/.test(existing)) return existing;
    const generated =
      typeof crypto !== "undefined" && typeof crypto.randomUUID === "function"
        ? `pd_${crypto.randomUUID().replace(/-/g, "")}`
        : `pd_${Date.now()}_${Math.random().toString(36).slice(2, 12)}`;
    localStorage.setItem(CLIENT_ID_STORAGE_KEY, generated);
    return generated;
  } catch {
    return `pd_${Date.now()}_${Math.random().toString(36).slice(2, 12)}`;
  }
}

const viewerClientId = getOrCreateClientId();

function setVisible(node, show) {
  if (node) node.classList.toggle("hidden", !show);
}

function showMessage(node, text) {
  if (!node) return;
  node.textContent = text || "";
  setVisible(node, Boolean(text));
}

function safeHttpsHref(raw) {
  if (typeof raw !== "string") return "";
  const trimmed = raw.trim();
  if (!trimmed) return "";
  try {
    const u = new URL(trimmed);
    return u.protocol === "https:" ? trimmed : "";
  } catch {
    return "";
  }
}

function formatDate(ts) {
  if (!ts) return "";
  try {
    return new Date(ts).toLocaleString();
  } catch {
    return "";
  }
}

async function api(path, options = {}) {
  const headers = { Accept: "application/json", ...(options.headers || {}) };
  if (options.auth && sessionToken) {
    headers.Authorization = `Bearer ${sessionToken}`;
  } else if (options.auth === undefined && path.startsWith("/api/v1/admin") && sessionToken) {
    headers.Authorization = `Bearer ${sessionToken}`;
  }
  if (options.body) headers["Content-Type"] = "application/json";
  const res = await fetch(path, {
    method: options.method || "GET",
    headers,
    body: options.body ? JSON.stringify(options.body) : undefined,
  });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    if (res.status === 401 && path.startsWith("/api/v1/admin") && sessionToken) {
      clearSession();
    }
    throw new Error(data.error || `Request failed (${res.status})`);
  }
  return data;
}

function clearElement(node) {
  while (node && node.firstChild) node.removeChild(node.firstChild);
}

function applyTopbarProfile(profile) {
  const name = profile?.displayName || "PD MESSAGES OFFICIAL";
  const avatarUrl = profile?.avatarUrl || "";
  el("topbarChannelName").textContent = name;
  const img = el("topbarAvatar");
  const fb = el("topbarAvatarFallback");
  if (avatarUrl && (avatarUrl.startsWith("/api/v1/channel/avatar") || safeHttpsHref(avatarUrl))) {
    img.src = avatarUrl;
    setVisible(img, true);
    setVisible(fb, false);
  } else {
    img.removeAttribute("src");
    setVisible(img, false);
    setVisible(fb, true);
  }
}

/* ==================== Navigation ==================== */
function switchView(view) {
  currentView = view;
  activePopoverKey = "";
  setVisible(el("hubView"), view === "hub");
  setVisible(el("feedbackView"), view === "feedback");
  setVisible(el("adminView"), view === "admin");

  el("navHubBtn").classList.toggle("active", view === "hub");
  el("navFeedbackBtn").classList.toggle("active", view === "feedback");
  el("navAdminBtn").classList.toggle("active", view === "admin");

  setVisible(el("topbarActions"), view === "admin" && Boolean(sessionToken));

  if (view === "hub") {
    loadPublicHub();
  } else if (view === "feedback") {
    loadPublicFeedback();
  } else if (view === "admin" && sessionToken) {
    refreshDashboard().catch(() => {});
  }
}

function switchAdminTab(tab) {
  currentAdminTab = tab;
  const isAnn = tab === "announcements";
  setVisible(el("adminAnnouncementsPanel"), isAnn);
  setVisible(el("adminFeedbackPanel"), !isAnn);
  el("adminTabAnnouncements").classList.toggle("active", isAnn);
  el("adminTabFeedback").classList.toggle("active", !isAnn);
  el("adminTabAnnouncements").setAttribute("aria-selected", String(isAnn));
  el("adminTabFeedback").setAttribute("aria-selected", String(!isAnn));
  if (!isAnn && sessionToken) {
    loadAdminFeedback().catch(() => {});
  }
}

/* ==================== Interactive Reaction Engine ==================== */
function attachLongPressAndContext(card, popoverKey, toggleFn) {
  let timer = null;
  const clearTimer = () => {
    if (timer) {
      clearTimeout(timer);
      timer = null;
    }
    card.classList.remove("pressing");
  };

  card.addEventListener("pointerdown", (e) => {
    if (e.pointerType !== "touch" && e.pointerType !== "pen") return;
    if (e.target.closest("button, a, input, textarea, select")) return;
    clearTimer();
    card.classList.add("pressing");
    timer = setTimeout(() => {
      timer = null;
      card.classList.remove("pressing");
      toggleFn(popoverKey, true);
    }, 420);
  });
  card.addEventListener("pointerup", clearTimer);
  card.addEventListener("pointercancel", clearTimer);
  card.addEventListener("pointermove", clearTimer);

  card.addEventListener("contextmenu", (e) => {
    if (e.target.closest("input, textarea")) return;
    e.preventDefault();
    toggleFn(popoverKey, true);
  });
}

function closeAllPopovers() {
  activePopoverKey = "";
  document.querySelectorAll(".reaction-popover").forEach((node) => {
    node.classList.add("hidden");
  });
  document.querySelectorAll(".reaction-trigger").forEach((btn) => {
    btn.setAttribute("aria-expanded", "false");
  });
}

function togglePopover(popoverKey, forceOpen = false) {
  const next = forceOpen ? popoverKey : activePopoverKey === popoverKey ? "" : popoverKey;
  closeAllPopovers();
  if (!next) return;
  activePopoverKey = next;
  const pop = document.querySelector(`[data-popover-key="${next}"]`);
  const trigger = document.querySelector(`[data-trigger-key="${next}"]`);
  if (pop) pop.classList.remove("hidden");
  if (trigger) trigger.setAttribute("aria-expanded", "true");
}

function buildReactionBar(targetType, targetId, reactionSummary, onUpdated) {
  const summary = reactionSummary || { counts: {}, total: 0, myReaction: null };
  const popoverKey = `${targetType}:${targetId}`;

  const wrap = document.createElement("div");
  wrap.className = "reaction-bar-wrap";

  const bar = document.createElement("div");
  bar.className = "reaction-bar";

  const sendReaction = async (reactionKey) => {
    const nextReaction = summary.myReaction === reactionKey ? "" : reactionKey;
    try {
      const res = nextReaction
        ? await api("/api/v1/reactions", {
            method: "POST",
            body: { targetType, targetId, clientId: viewerClientId, reaction: nextReaction },
          })
        : await api(
            `/api/v1/reactions?targetType=${encodeURIComponent(targetType)}&targetId=${encodeURIComponent(targetId)}&clientId=${encodeURIComponent(viewerClientId)}`,
            { method: "DELETE" }
          );
      closeAllPopovers();
      if (typeof onUpdated === "function") onUpdated(res.reactions);
    } catch (err) {
      showMessage(
        targetType === "announcement" ? el("hubErrorMsg") : el("fbHistoryError"),
        err.message
      );
    }
  };

  for (const meta of REACTION_META) {
    const count = Number(summary.counts?.[meta.key] || 0);
    if (count <= 0 && summary.myReaction !== meta.key) continue;
    const chip = document.createElement("button");
    chip.type = "button";
    chip.className = `reaction-chip${summary.myReaction === meta.key ? " selected" : ""}`;
    chip.setAttribute(
      "aria-label",
      `${meta.label} reaction, ${count}${summary.myReaction === meta.key ? ", selected" : ""}`
    );
    chip.setAttribute("aria-pressed", String(summary.myReaction === meta.key));
    chip.textContent = `${meta.emoji} ${count}`;
    chip.addEventListener("click", () => sendReaction(meta.key));
    bar.appendChild(chip);
  }

  const trigger = document.createElement("button");
  trigger.type = "button";
  trigger.className = "reaction-trigger";
  trigger.setAttribute("data-trigger-key", popoverKey);
  trigger.setAttribute("aria-expanded", "false");
  trigger.setAttribute("aria-haspopup", "menu");
  trigger.setAttribute("aria-label", "Add or change reaction");
  trigger.textContent = summary.myReaction ? "Change Reaction" : "React +";
  trigger.addEventListener("click", (e) => {
    e.stopPropagation();
    togglePopover(popoverKey);
  });
  bar.appendChild(trigger);

  const popover = document.createElement("div");
  popover.className = "reaction-popover hidden";
  popover.setAttribute("role", "menu");
  popover.setAttribute("data-popover-key", popoverKey);
  popover.addEventListener("click", (e) => e.stopPropagation());

  for (const meta of REACTION_META) {
    const btn = document.createElement("button");
    btn.type = "button";
    btn.className = `popover-emoji-btn${summary.myReaction === meta.key ? " selected" : ""}`;
    btn.setAttribute("role", "menuitem");
    btn.setAttribute("title", meta.label);
    btn.setAttribute("aria-label", `React with ${meta.label}`);
    btn.textContent = meta.emoji;
    btn.addEventListener("click", () => sendReaction(meta.key));
    popover.appendChild(btn);
  }

  wrap.appendChild(bar);
  wrap.appendChild(popover);
  return { wrap, popoverKey };
}

document.addEventListener("click", () => closeAllPopovers());
document.addEventListener("keydown", (e) => {
  if (e.key === "Escape") closeAllPopovers();
});

/* ==================== Public Official Hub ==================== */
async function loadPublicHub() {
  showMessage(el("hubErrorMsg"), "");
  showMessage(el("hubStatusMsg"), "Loading official announcements...");
  try {
    const [annData, fbData] = await Promise.all([
      api(`/api/v1/announcements?clientId=${encodeURIComponent(viewerClientId)}`),
      api(`/api/v1/feedback?clientId=${encodeURIComponent(viewerClientId)}&limit=1`),
    ]);
    applyTopbarProfile(annData.channelProfile);

    const announcements = annData.announcements || [];
    el("hubStatAnnouncements").textContent = String(announcements.length);
    el("hubStatReactions").textContent = String(fbData.summary?.totalReactions ?? 0);
    el("hubStatComments").textContent = String(fbData.summary?.totalComments ?? 0);

    // Preserve the latest announcement's update/download action button untouched.
    const latestWithAction = announcements.find((a) => safeHttpsHref(a.actionUrl));
    const updateLink = el("latestUpdateLink");
    if (latestWithAction) {
      updateLink.href = safeHttpsHref(latestWithAction.actionUrl);
      updateLink.textContent = latestWithAction.actionLabel || "Open Official Link";
      setVisible(updateLink, true);
    } else {
      updateLink.removeAttribute("href");
      setVisible(updateLink, false);
    }

    renderPublicAnnouncements(announcements);
    showMessage(
      el("hubStatusMsg"),
      announcements.length ? "" : "No published announcements yet. You can still share feedback using TOA MAONI YAKO."
    );
  } catch (err) {
    showMessage(el("hubStatusMsg"), "");
    showMessage(el("hubErrorMsg"), `Could not load announcements: ${err.message}`);
  }
}

function renderPublicAnnouncements(records) {
  const container = el("publicAnnouncementsList");
  clearElement(container);

  for (const rec of records) {
    const card = document.createElement("article");
    card.className = `announcement-card${rec.isPinned ? " pinned" : ""}`;

    const head = document.createElement("div");
    head.className = "announcement-head";

    const title = document.createElement("h3");
    title.className = "announcement-title";
    title.textContent = rec.title;

    const badges = document.createElement("div");
    badges.className = "badge-row";
    if (rec.isPinned) {
      const pinBadge = document.createElement("span");
      pinBadge.className = "badge PINNED";
      pinBadge.textContent = "PINNED";
      badges.appendChild(pinBadge);
    }
    const catBadge = document.createElement("span");
    catBadge.className = `badge ${rec.priority === "URGENT" ? "URGENT" : "PUBLISHED"}`;
    catBadge.textContent = rec.category;
    badges.appendChild(catBadge);

    head.appendChild(title);
    head.appendChild(badges);
    card.appendChild(head);

    const safeImg = safeHttpsHref(rec.attachmentUrl);
    if (safeImg) {
      const img = document.createElement("img");
      img.className = "announcement-banner";
      img.src = safeImg;
      img.alt = rec.title;
      card.appendChild(img);
    }

    const body = document.createElement("p");
    body.className = "announcement-body";
    body.textContent = rec.body;
    card.appendChild(body);

    const footer = document.createElement("div");
    footer.className = "announcement-footer";

    const meta = document.createElement("span");
    meta.className = "history-meta";
    meta.textContent = `${rec.senderLabel || "PD MESSAGES OFFICIAL"} • ${formatDate(rec.publishedAt)}`;
    footer.appendChild(meta);

    const safeAction = safeHttpsHref(rec.actionUrl);
    if (safeAction) {
      const link = document.createElement("a");
      link.className = "btn btn-primary btn-sm";
      link.href = safeAction;
      link.target = "_blank";
      link.rel = "noopener noreferrer";
      link.textContent = rec.actionLabel || "Open Link";
      footer.appendChild(link);
    }

    card.appendChild(footer);

    const rxHolder = document.createElement("div");
    const renderBar = (summary) => {
      clearElement(rxHolder);
      const { wrap } = buildReactionBar("announcement", rec.id, summary, (updated) => {
        rec.reactions = updated;
        renderBar(updated);
        refreshHubReactionStat();
      });
      rxHolder.appendChild(wrap);
    };
    renderBar(rec.reactions);
    card.appendChild(rxHolder);

    attachLongPressAndContext(card, `announcement:${rec.id}`, togglePopover);
    container.appendChild(card);
  }
}

async function refreshHubReactionStat() {
  try {
    const fbData = await api(`/api/v1/feedback?clientId=${encodeURIComponent(viewerClientId)}&limit=1`);
    el("hubStatReactions").textContent = String(fbData.summary?.totalReactions ?? 0);
  } catch {}
}

/* ==================== Public Feedback & Reactions ==================== */
function renderComposerReactionGrid() {
  const grid = el("composerReactionGrid");
  clearElement(grid);
  for (const meta of REACTION_META) {
    const btn = document.createElement("button");
    btn.type = "button";
    btn.className = `composer-emoji-btn${selectedComposerReaction === meta.key ? " selected" : ""}`;
    btn.setAttribute("aria-pressed", String(selectedComposerReaction === meta.key));
    btn.setAttribute("aria-label", `Select ${meta.label} reaction`);

    const glyph = document.createElement("span");
    glyph.className = "emoji-glyph";
    glyph.textContent = meta.emoji;

    const lbl = document.createElement("span");
    lbl.className = "emoji-label";
    lbl.textContent = meta.label;

    btn.appendChild(glyph);
    btn.appendChild(lbl);
    btn.addEventListener("click", () => {
      selectedComposerReaction = selectedComposerReaction === meta.key ? "" : meta.key;
      renderComposerReactionGrid();
    });
    grid.appendChild(btn);
  }
}

function updateCommentCounter() {
  const len = el("fbCommentInput").value.length;
  const counter = el("fbCharCounter");
  counter.textContent = `${len} / ${MAX_COMMENT_LENGTH}`;
  counter.classList.toggle("warn", len >= 850 && len < MAX_COMMENT_LENGTH);
  counter.classList.toggle("limit", len >= MAX_COMMENT_LENGTH);
}

function applyPublicFeedbackSummary(summary, reactionOnlyCounts) {
  el("fbPublicTotalComments").textContent = String(summary?.totalComments ?? 0);
  el("fbPublicTotalReactions").textContent = String(summary?.totalReactions ?? 0);
  el("fbPublicPositive").textContent = String(summary?.sentiment?.positive ?? 0);
  el("fbPublicNeutral").textContent = String(summary?.sentiment?.neutral ?? 0);
  el("fbPublicNegative").textContent = String(summary?.sentiment?.negative ?? 0);

  const breakdown = el("fbReactionBreakdown");
  clearElement(breakdown);
  const counts = summary?.reactionCounts || {};
  for (const meta of REACTION_META) {
    const pill = document.createElement("div");
    pill.className = "breakdown-pill";
    pill.setAttribute(
      "title",
      `${meta.label}: ${Number(counts[meta.key] || 0)} total (${Number(reactionOnlyCounts?.[meta.key] || 0)} reaction-only)`
    );

    const left = document.createElement("span");
    left.className = "breakdown-left";
    left.textContent = `${meta.emoji} ${meta.label}`;

    const right = document.createElement("span");
    right.className = "breakdown-count";
    right.textContent = String(Number(counts[meta.key] || 0));

    pill.appendChild(left);
    pill.appendChild(right);
    breakdown.appendChild(pill);
  }
}

async function loadPublicFeedback() {
  showMessage(el("fbHistoryError"), "");
  showMessage(el("fbHistoryStatus"), "Loading feedback...");
  try {
    const sort = el("fbPublicSort").value;
    const data = await api(
      `/api/v1/feedback?clientId=${encodeURIComponent(viewerClientId)}&sort=${encodeURIComponent(sort)}`
    );
    applyPublicFeedbackSummary(data.summary, data.reactionOnlyCounts);
    renderPublicFeedbackItems(data.items || []);
    showMessage(
      el("fbHistoryStatus"),
      (data.items || []).length ? "" : "No written feedback yet. Be the first to share your thoughts!"
    );
  } catch (err) {
    showMessage(el("fbHistoryStatus"), "");
    showMessage(el("fbHistoryError"), `Could not load feedback: ${err.message}`);
  }
}

function renderPublicFeedbackItems(items) {
  const container = el("fbHistoryList");
  clearElement(container);

  for (const item of items) {
    const card = document.createElement("article");
    card.className = "feedback-item-card";

    const head = document.createElement("div");
    head.className = "history-head";

    const author = document.createElement("strong");
    author.textContent = item.authorLabel || "PD User";
    head.appendChild(author);

    if (item.reaction && REACTION_BY_KEY[item.reaction]) {
      const tag = document.createElement("span");
      tag.className = "badge REACTION_TAG";
      tag.textContent = `${REACTION_BY_KEY[item.reaction].emoji} ${REACTION_BY_KEY[item.reaction].label}`;
      head.appendChild(tag);
    }
    card.appendChild(head);

    const body = document.createElement("p");
    body.className = "feedback-comment-text";
    body.textContent = item.comment;
    card.appendChild(body);

    const meta = document.createElement("p");
    meta.className = "history-meta";
    meta.textContent = formatDate(item.createdAt);
    card.appendChild(meta);

    const rxHolder = document.createElement("div");
    const renderBar = (summary) => {
      clearElement(rxHolder);
      const { wrap } = buildReactionBar("feedback", item.id, summary, (updated) => {
        item.reactions = updated;
        renderBar(updated);
        loadPublicFeedbackSummaryOnly();
      });
      rxHolder.appendChild(wrap);
    };
    renderBar(item.reactions);
    card.appendChild(rxHolder);

    attachLongPressAndContext(card, `feedback:${item.id}`, togglePopover);
    container.appendChild(card);
  }
}

async function loadPublicFeedbackSummaryOnly() {
  try {
    const data = await api(`/api/v1/feedback?clientId=${encodeURIComponent(viewerClientId)}&limit=1`);
    applyPublicFeedbackSummary(data.summary, data.reactionOnlyCounts);
  } catch {}
}

el("feedbackForm").addEventListener("submit", async (e) => {
  e.preventDefault();
  showMessage(el("fbFormError"), "");
  showMessage(el("fbFormNotice"), "");

  const authorLabel = el("fbAuthorInput").value.trim();
  const comment = el("fbCommentInput").value.trim();
  const reaction = selectedComposerReaction;

  if (!comment && !reaction) {
    showMessage(el("fbFormError"), "Please choose an emoji reaction or write a feedback message.");
    return;
  }
  if (comment.length > MAX_COMMENT_LENGTH) {
    showMessage(el("fbFormError"), `Please keep your message under ${MAX_COMMENT_LENGTH} characters.`);
    return;
  }

  const submitBtn = el("fbSubmitBtn");
  submitBtn.disabled = true;
  submitBtn.textContent = "Sending...";
  try {
    await api("/api/v1/feedback", {
      method: "POST",
      body: {
        clientId: viewerClientId,
        authorLabel,
        reaction: reaction || null,
        comment,
      },
    });
    el("fbCommentInput").value = "";
    selectedComposerReaction = "";
    renderComposerReactionGrid();
    updateCommentCounter();
    showMessage(el("fbFormNotice"), "Asante! Your feedback has been submitted successfully.");
    await loadPublicFeedback();
  } catch (err) {
    showMessage(el("fbFormError"), err.message);
  } finally {
    submitBtn.disabled = false;
    submitBtn.textContent = "Send Feedback";
  }
});

el("fbClearBtn").addEventListener("click", () => {
  el("fbAuthorInput").value = "";
  el("fbCommentInput").value = "";
  selectedComposerReaction = "";
  renderComposerReactionGrid();
  updateCommentCounter();
  showMessage(el("fbFormError"), "");
  showMessage(el("fbFormNotice"), "");
});
el("fbCommentInput").addEventListener("input", updateCommentCounter);
el("fbPublicSort").addEventListener("change", () => loadPublicFeedback());

/* ==================== Admin Center (Preserved + Feedback Management) ==================== */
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
  clearElement(container);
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
  applyTopbarProfile(profile);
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
  if (currentAdminTab === "feedback") {
    await loadAdminFeedback();
  }
}

async function loadAdminFeedback() {
  if (!sessionToken) return;
  showMessage(el("admFbError"), "");
  const params = new URLSearchParams({
    reaction: el("admFbReactionFilter").value,
    status: el("admFbStatusFilter").value,
    sort: el("admFbSort").value,
  });
  const q = el("admFbSearch").value.trim();
  if (q) params.set("q", q);
  try {
    const data = await api(`/api/v1/admin/feedback?${params.toString()}`);
    const s = data.stats || {};
    el("admFbTotal").textContent = String(s.totalSubmissions ?? 0);
    el("admFbComments").textContent = String(s.totalComments ?? 0);
    el("admFbReactions").textContent = String(s.totalReactions ?? 0);
    el("admFbPositive").textContent = String(s.sentiment?.positive ?? 0);
    el("admFbNeutral").textContent = String(s.sentiment?.neutral ?? 0);
    el("admFbNegative").textContent = String(s.sentiment?.negative ?? 0);
    el("admFbPending").textContent = String(s.pendingCount ?? 0);
    el("admFbReviewed").textContent = String(s.reviewedCount ?? 0);
    renderAdminFeedbackList(data.items || []);
  } catch (err) {
    showMessage(el("admFbError"), err.message);
  }
}

function renderAdminFeedbackList(items) {
  const container = el("admFbList");
  clearElement(container);
  if (!items.length) {
    const empty = document.createElement("p");
    empty.className = "muted";
    empty.textContent = "No feedback entries match the current filters.";
    container.appendChild(empty);
    return;
  }

  for (const item of items) {
    const card = document.createElement("article");
    card.className = "history-item";

    const head = document.createElement("div");
    head.className = "history-head";

    const titleWrap = document.createElement("div");
    const author = document.createElement("strong");
    author.textContent = item.authorLabel || "PD User";
    titleWrap.appendChild(author);

    const badges = document.createElement("div");
    badges.className = "badge-row";
    if (item.reaction && REACTION_BY_KEY[item.reaction]) {
      const rBadge = document.createElement("span");
      rBadge.className = "badge REACTION_TAG";
      rBadge.textContent = `${REACTION_BY_KEY[item.reaction].emoji} ${REACTION_BY_KEY[item.reaction].label}`;
      badges.appendChild(rBadge);
    }
    const statusBadge = document.createElement("span");
    statusBadge.className = `badge ${item.isReviewed ? "REVIEWED" : "PENDING"}`;
    statusBadge.textContent = item.isReviewed ? "REVIEWED" : "PENDING";
    badges.appendChild(statusBadge);

    head.appendChild(titleWrap);
    head.appendChild(badges);
    card.appendChild(head);

    const body = document.createElement("p");
    body.className = "feedback-comment-text";
    body.textContent = item.comment || "(Reaction-only submission)";
    card.appendChild(body);

    const rxRow = document.createElement("div");
    rxRow.className = "reaction-bar";
    const rxCounts = item.reactions?.counts || {};
    for (const meta of REACTION_META) {
      const cnt = Number(rxCounts[meta.key] || 0);
      if (cnt <= 0) continue;
      const chip = document.createElement("span");
      chip.className = "reaction-chip static-chip";
      chip.textContent = `${meta.emoji} ${cnt}`;
      rxRow.appendChild(chip);
    }
    if (rxRow.firstChild) card.appendChild(rxRow);

    const meta = document.createElement("p");
    meta.className = "history-meta";
    meta.textContent = `Submitted: ${formatDate(item.createdAt)}${item.reviewedAt ? ` • Reviewed: ${formatDate(item.reviewedAt)}` : ""}`;
    card.appendChild(meta);

    const actions = document.createElement("div");
    actions.className = "history-actions";

    const reviewBtn = document.createElement("button");
    reviewBtn.type = "button";
    reviewBtn.className = `btn btn-sm ${item.isReviewed ? "btn-outline" : "btn-success"}`;
    reviewBtn.textContent = item.isReviewed ? "Mark Unreviewed" : "Mark Reviewed";
    reviewBtn.addEventListener("click", async () => {
      showMessage(el("admFbError"), "");
      showMessage(el("admFbNotice"), "");
      try {
        await api(`/api/v1/admin/feedback/${encodeURIComponent(item.id)}/review`, {
          method: "POST",
          body: { reviewed: !item.isReviewed },
        });
        showMessage(el("admFbNotice"), !item.isReviewed ? "Marked as reviewed." : "Marked as pending review.");
        await loadAdminFeedback();
      } catch (err) {
        showMessage(el("admFbError"), err.message);
      }
    });
    actions.appendChild(reviewBtn);

    const deleteBtn = document.createElement("button");
    deleteBtn.type = "button";
    deleteBtn.className = "btn btn-danger btn-sm";
    deleteBtn.textContent = "Delete";
    deleteBtn.addEventListener("click", () => {
      pendingDeleteFeedbackId = item.id;
      el("deleteFeedbackPreview").textContent = item.comment || `${item.reaction || "feedback"} reaction`;
      showMessage(el("deleteFeedbackError"), "");
      el("deleteFeedbackDialog").showModal();
    });
    actions.appendChild(deleteBtn);

    card.appendChild(actions);
    container.appendChild(card);
  }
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

/* ==================== Event Wiring ==================== */
el("navHubBtn").addEventListener("click", () => switchView("hub"));
el("navFeedbackBtn").addEventListener("click", () => switchView("feedback"));
el("navAdminBtn").addEventListener("click", () => switchView("admin"));
el("openFeedbackCta").addEventListener("click", () => switchView("feedback"));
el("backToHubBtn").addEventListener("click", () => switchView("hub"));

el("adminTabAnnouncements").addEventListener("click", () => switchAdminTab("announcements"));
el("adminTabFeedback").addEventListener("click", () => switchAdminTab("feedback"));

el("admFbRefreshBtn").addEventListener("click", () => loadAdminFeedback());
el("admFbReactionFilter").addEventListener("change", () => loadAdminFeedback());
el("admFbStatusFilter").addEventListener("change", () => loadAdminFeedback());
el("admFbSort").addEventListener("change", () => loadAdminFeedback());
let searchDebounce = null;
el("admFbSearch").addEventListener("input", () => {
  clearTimeout(searchDebounce);
  searchDebounce = setTimeout(() => loadAdminFeedback(), 250);
});

el("cancelDeleteFeedbackBtn").addEventListener("click", () => {
  pendingDeleteFeedbackId = null;
  el("deleteFeedbackDialog").close();
});
el("confirmDeleteFeedbackBtn").addEventListener("click", async () => {
  if (!pendingDeleteFeedbackId) return;
  showMessage(el("deleteFeedbackError"), "");
  try {
    await api(`/api/v1/admin/feedback/${encodeURIComponent(pendingDeleteFeedbackId)}`, {
      method: "DELETE",
    });
    pendingDeleteFeedbackId = null;
    el("deleteFeedbackDialog").close();
    showMessage(el("admFbNotice"), "Feedback deleted.");
    await loadAdminFeedback();
  } catch (err) {
    showMessage(el("deleteFeedbackError"), err.message);
  }
});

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
    setVisible(el("topbarActions"), currentView === "admin");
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

// ---- Initial Boot ----
renderComposerReactionGrid();
updateCommentCounter();

const params = new URLSearchParams(window.location.search);
const initialHash = window.location.hash.replace("#", "").toLowerCase();
if (params.get("view") === "admin" || initialHash === "admin") {
  switchView("admin");
} else if (params.get("view") === "feedback" || initialHash === "feedback") {
  switchView("feedback");
} else {
  switchView("hub");
}
