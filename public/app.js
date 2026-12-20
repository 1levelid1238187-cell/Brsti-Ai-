(() => {
  const DEFAULT_CLOUD_FUNCTION_BASE =
    "https://us-central1-gen-lang-client-0627018852.cloudfunctions.net/nairaAiProxy";

  const isLocalStatic =
    location.hostname === "127.0.0.1" || location.hostname === "localhost";
  const API_BASE =
    window.BRSTI_API_BASE ||
    (location.hostname.endsWith(".web.app") || location.hostname.endsWith(".firebaseapp.com")
      ? "/api"
      : DEFAULT_CLOUD_FUNCTION_BASE);

  async function apiRequest(path, { method = "GET", body = null, token = "" } = {}) {
    const headers = { "Content-Type": "application/json" };
    if (token) headers["X-Admin-Token"] = token;
    const res = await fetch(`${API_BASE}${path}`, {
      method,
      headers,
      body: body ? JSON.stringify(body) : undefined,
    });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) {
      throw new Error(data.error || `Request failed (${res.status})`);
    }
    return data;
  }

  function showMsg(el, text, ok = true) {
    if (!el) return;
    el.textContent = text;
    el.classList.remove("hidden", "ok", "err");
    el.classList.add(ok ? "ok" : "err");
  }

  function safeHref(raw) {
    const s = String(raw || "").trim();
    if (!s) return "";
    try {
      const u = new URL(/^https?:\/\//i.test(s) ? s : `https://${s}`);
      return u.protocol === "http:" || u.protocol === "https:" ? u.toString() : "";
    } catch (_) {
      return "";
    }
  }

  // ---- Storefront & PC Companion (index.html) ----
  const freeChip = document.getElementById("liveFreeQuotaChip");
  const priceChip = document.getElementById("livePriceChip");
  const freeDesc = document.getElementById("freeDescText");
  const customLinksRow = document.getElementById("customLinksRow");
  const lookupBtn = document.getElementById("lookupBtn");
  const unlinkBtn = document.getElementById("unlinkBtn");
  const lookupInput = document.getElementById("lookupLicenseInput");
  const portalStatus = document.getElementById("portalStatus");

  const pcPairCodeInput = document.getElementById("pcPairCodeInput");
  const pcConnectBtn = document.getElementById("pcConnectBtn");
  const pcLinkStatus = document.getElementById("pcLinkStatus");
  const pcRelayArea = document.getElementById("pcRelayArea");
  const pcSendTextInput = document.getElementById("pcSendTextInput");
  const pcSendNoteBtn = document.getElementById("pcSendNoteBtn");
  const pcRefreshBtn = document.getElementById("pcRefreshBtn");
  const pcNotesList = document.getElementById("pcNotesList");
  let activePairCode = new URLSearchParams(location.search).get("code") || "";

  if (freeChip) {
    apiRequest("/app/public-config")
      .then((cfg) => {
        freeChip.textContent = cfg.freeModeEnabled
          ? `Daily Free Limit: ${cfg.freeDailyMinutes} min/day`
          : "Free Mode: Paused";
        priceChip.textContent = `Pro Plan: ${cfg.licensePriceText || "Lifetime Pro"}`;
        if (freeDesc) {
          freeDesc.textContent = cfg.freeModeEnabled
            ? `Protidin ${cfg.freeDailyMinutes} minute voice chat`
            : "Currently Pro only";
        }
        if (customLinksRow && Array.isArray(cfg.customLinks) && cfg.customLinks.length > 0) {
          customLinksRow.innerHTML = "";
          cfg.customLinks.forEach((lnk) => {
            const href = safeHref(lnk.url);
            if (!href || !lnk.label) return;
            const a = document.createElement("a");
            a.className = "btn-soft";
            a.href = href;
            a.target = "_blank";
            a.rel = "noopener noreferrer";
            a.textContent = lnk.label;
            customLinksRow.appendChild(a);
          });
          if (customLinksRow.children.length > 0) {
            customLinksRow.classList.remove("hidden");
          }
        }
      })
      .catch(() => {
        freeChip.textContent = "Daily Free Limit: 15 min/day";
        priceChip.textContent = "Pro Plan: Lifetime Pro";
      });
  }

  function renderPcNotes(notes) {
    if (!pcNotesList) return;
    pcNotesList.innerHTML = "";
    if (!Array.isArray(notes) || notes.length === 0) {
      const empty = document.createElement("div");
      empty.style.fontSize = "13px";
      empty.style.color = "var(--text-slate)";
      empty.textContent = "Kono shared note ba link ekhono nei. Nicher box theke pathao!";
      pcNotesList.appendChild(empty);
      return;
    }
    notes.forEach((n) => {
      const item = document.createElement("div");
      item.className = "status-msg";
      item.style.marginTop = "0";
      const badge = document.createElement("strong");
      badge.textContent = `${n.sender || "PHONE"}: `;
      item.appendChild(badge);
      if (n.text) {
        item.appendChild(document.createTextNode(n.text + " "));
      }
      if (n.url) {
        const href = safeHref(n.url);
        if (href) {
          const a = document.createElement("a");
          a.href = href;
          a.target = "_blank";
          a.rel = "noopener noreferrer";
          a.textContent = href;
          a.style.color = "var(--royal)";
          item.appendChild(a);
        }
      }
      pcNotesList.appendChild(item);
    });
  }

  async function refreshPcPairState(code) {
    const clean = String(code || "").trim().toUpperCase();
    if (!clean) return showMsg(pcLinkStatus, "Pairing code likho.", false);
    try {
      const res = await apiRequest(`/pc-link/state?pairingCode=${encodeURIComponent(clean)}`);
      activePairCode = res.pairingCode || clean;
      showMsg(pcLinkStatus, `Connected: ${res.deviceModel} (${res.userName}) • Code ${activePairCode}`, true);
      if (pcRelayArea) pcRelayArea.classList.remove("hidden");
      renderPcNotes(res.notes);
    } catch (err) {
      showMsg(pcLinkStatus, err.message, false);
    }
  }

  if (pcPairCodeInput && activePairCode) {
    pcPairCodeInput.value = activePairCode.toUpperCase();
    refreshPcPairState(activePairCode);
  }
  if (pcConnectBtn && pcPairCodeInput) {
    pcConnectBtn.addEventListener("click", () => refreshPcPairState(pcPairCodeInput.value));
  }
  if (pcRefreshBtn) {
    pcRefreshBtn.addEventListener("click", () => refreshPcPairState(activePairCode || pcPairCodeInput?.value));
  }
  if (pcSendNoteBtn && pcSendTextInput) {
    pcSendNoteBtn.addEventListener("click", async () => {
      const raw = pcSendTextInput.value.trim();
      if (!raw || !activePairCode) return;
      const isUrl = /^https?:\/\//i.test(raw) || /^[a-z0-9-]+\.[a-z]{2,}/i.test(raw);
      try {
        const res = await apiRequest("/pc-link/send", {
          method: "POST",
          body: {
            pairingCode: activePairCode,
            sender: "PC",
            pcLabel: navigator.platform || "PC Browser",
            text: isUrl ? "" : raw,
            url: isUrl ? safeHref(raw) : "",
          },
        });
        pcSendTextInput.value = "";
        renderPcNotes(res.notes);
      } catch (err) {
        showMsg(pcLinkStatus, err.message, false);
      }
    });
  }

  if (lookupBtn && lookupInput) {
    lookupBtn.addEventListener("click", async () => {
      const key = lookupInput.value.trim();
      if (!key) return showMsg(portalStatus, "License key likho.", false);
      try {
        const res = await apiRequest("/app/license/lookup", {
          method: "POST",
          body: { licenseKey: key },
        });
        const bound = res.isBound
          ? `Bound to ${res.boundDeviceModel || "Phone"}`
          : "Not bound to any phone yet";
        showMsg(portalStatus, `${res.licenseMasked} • ${res.status} • ${res.planName} • ${bound}`, true);
      } catch (err) {
        showMsg(portalStatus, err.message, false);
      }
    });
  }

  if (unlinkBtn && lookupInput) {
    unlinkBtn.addEventListener("click", async () => {
      const key = lookupInput.value.trim();
      if (!key) return showMsg(portalStatus, "License key likho.", false);
      try {
        const res = await apiRequest("/app/license/unlink", {
          method: "POST",
          body: { licenseKey: key },
        });
        showMsg(portalStatus, res.message, true);
      } catch (err) {
        showMsg(portalStatus, err.message, false);
      }
    });
  }

  // ---- Website Admin Panel (admin.html) ----
  const adminAuthCard = document.getElementById("adminAuthCard");
  if (!adminAuthCard) return;

  const TOKEN_KEY = "brsti_web_admin_token";
  let adminInitialized = true;
  let adminToken = sessionStorage.getItem(TOKEN_KEY) || "";

  const passcodeInput = document.getElementById("adminPasscodeInput");
  const authSubmitBtn = document.getElementById("adminAuthSubmitBtn");
  const authMsg = document.getElementById("adminAuthMsg");
  const dashboardEl = document.getElementById("adminDashboard");
  const logoutBtn = document.getElementById("logoutAdminBtn");

  const cfgFreeMinutes = document.getElementById("cfgFreeMinutes");
  const cfgPriceText = document.getElementById("cfgPriceText");
  const cfgWebsiteUrl = document.getElementById("cfgWebsiteUrl");
  const cfgFreeEnabled = document.getElementById("cfgFreeEnabled");
  const cfgPcLock = document.getElementById("cfgPcLock");
  const cfgServerShutdown = document.getElementById("cfgServerShutdown");
  const cfgUpdatePopup = document.getElementById("cfgUpdatePopup");
  const cfgPopupTitle = document.getElementById("cfgPopupTitle");
  const cfgPopupMsg = document.getElementById("cfgPopupMsg");
  const cfgUpdateUrl = document.getElementById("cfgUpdateUrl");
  const customLinksContainer = document.getElementById("customLinksContainer");
  const addCustomLinkBtn = document.getElementById("addCustomLinkBtn");
  const saveConfigBtn = document.getElementById("saveConfigBtn");
  const cfgStatusMsg = document.getElementById("cfgStatusMsg");

  const genPlanName = document.getElementById("genPlanName");
  const genCount = document.getElementById("genCount");
  const genLicensesBtn = document.getElementById("genLicensesBtn");
  const genResultMsg = document.getElementById("genResultMsg");

  const admName = document.getElementById("admName");
  const admEmail = document.getElementById("admEmail");
  const admDevice = document.getElementById("admDevice");
  const admBio = document.getElementById("admBio");
  const admCreatorName = document.getElementById("admCreatorName");
  const admCreatorBio = document.getElementById("admCreatorBio");
  const saveAdminProfileBtn = document.getElementById("saveAdminProfileBtn");
  const admProfileStatusMsg = document.getElementById("admProfileStatusMsg");

  const curPassInput = document.getElementById("curPassInput");
  const newPassInput = document.getElementById("newPassInput");
  const changePassBtn = document.getElementById("changePassBtn");
  const changePassMsg = document.getElementById("changePassMsg");

  const refreshDashBtn = document.getElementById("refreshDashBtn");
  const licensesTableBody = document.getElementById("licensesTableBody");
  const devicesTableBody = document.getElementById("devicesTableBody");

  const clearWebsiteUrlBtn = document.getElementById("clearWebsiteUrlBtn");
  const siteTitleInput = document.getElementById("siteTitleInput");
  const siteSlugInput = document.getElementById("siteSlugInput");
  const siteHtmlInput = document.getElementById("siteHtmlInput");
  const publishSiteBtn = document.getElementById("publishSiteBtn");
  const refreshSitesBtn = document.getElementById("refreshSitesBtn");
  const sitePublishMsg = document.getElementById("sitePublishMsg");
  const hostedSitesList = document.getElementById("hostedSitesList");

  let customLinkRows = [];

  if (clearWebsiteUrlBtn && cfgWebsiteUrl) {
    clearWebsiteUrlBtn.addEventListener("click", () => {
      cfgWebsiteUrl.value = "";
      showMsg(cfgStatusMsg, "Buy URL removed. Save settings to sync.", true);
    });
  }

  function renderCustomLinksEditor() {
    if (!customLinksContainer) return;
    customLinksContainer.innerHTML = "";
    customLinkRows.forEach((row, idx) => {
      const wrap = document.createElement("div");
      wrap.className = "row-gap";
      wrap.style.flexWrap = "wrap";

      const labelIn = document.createElement("input");
      labelIn.className = "neu-inset";
      labelIn.placeholder = "Button Label";
      labelIn.value = row.label || "";
      labelIn.readOnly = !row.editing;
      labelIn.style.flex = "1";
      labelIn.oninput = () => {
        customLinkRows[idx].label = labelIn.value;
      };

      const urlIn = document.createElement("input");
      urlIn.className = "neu-inset";
      urlIn.placeholder = "https://…";
      urlIn.value = row.url || "";
      urlIn.readOnly = !row.editing;
      urlIn.style.flex = "1.4";
      urlIn.oninput = () => {
        customLinkRows[idx].url = urlIn.value;
      };

      const editBtn = document.createElement("button");
      editBtn.type = "button";
      editBtn.className = "chip";
      editBtn.textContent = row.editing ? "Done" : "Edit";
      editBtn.onclick = () => {
        customLinkRows[idx].editing = !customLinkRows[idx].editing;
        renderCustomLinksEditor();
      };

      const delBtn = document.createElement("button");
      delBtn.type = "button";
      delBtn.className = "btn-danger";
      delBtn.textContent = "Delete";
      delBtn.onclick = () => {
        customLinkRows.splice(idx, 1);
        renderCustomLinksEditor();
      };

      wrap.appendChild(labelIn);
      wrap.appendChild(urlIn);
      wrap.appendChild(editBtn);
      wrap.appendChild(delBtn);
      customLinksContainer.appendChild(wrap);
    });
  }

  if (addCustomLinkBtn) {
    addCustomLinkBtn.addEventListener("click", () => {
      if (customLinkRows.length >= 8) return;
      customLinkRows.push({ label: "", url: "", editing: true });
      renderCustomLinksEditor();
    });
  }

  async function loadHostedSites() {
    if (!hostedSitesList || !adminToken) return;
    try {
      const res = await apiRequest("/web-admin/sites", { token: adminToken });
      const sites = Array.isArray(res.sites) ? res.sites : [];
      hostedSitesList.innerHTML = "";
      if (!sites.length) {
        hostedSitesList.innerHTML = '<div style="font-size:13px;color:var(--text-slate);">No live websites published yet.</div>';
        return;
      }
      sites.forEach((site) => {
        const card = document.createElement("div");
        card.className = "row-gap";
        card.style.justifyContent = "space-between";
        card.style.padding = "10px 12px";
        card.style.borderRadius = "14px";
        card.style.background = "rgba(255,255,255,0.45)";

        const info = document.createElement("div");
        info.style.flex = "1";
        info.innerHTML = `<strong>${site.title}</strong><div style="font-size:12px;color:var(--text-slate);word-break:break-all;">${site.liveUrl}</div>`;

        const btns = document.createElement("div");
        btns.className = "row-gap";

        const openA = document.createElement("a");
        openA.href = site.liveUrl;
        openA.target = "_blank";
        openA.rel = "noopener";
        openA.className = "chip";
        openA.textContent = "Open";

        const copyB = document.createElement("button");
        copyB.type = "button";
        copyB.className = "chip";
        copyB.textContent = "Copy Link";
        copyB.onclick = async () => {
          await navigator.clipboard?.writeText(site.liveUrl);
          showMsg(sitePublishMsg, `Copied: ${site.liveUrl}`, true);
        };

        const delB = document.createElement("button");
        delB.type = "button";
        delB.className = "btn-danger";
        delB.textContent = "Delete";
        delB.onclick = async () => {
          try {
            await apiRequest("/web-admin/sites/delete", {
              method: "POST",
              token: adminToken,
              body: { siteId: site.siteId },
            });
            showMsg(sitePublishMsg, `Deleted ${site.siteId}`, true);
            await loadHostedSites();
          } catch (err) {
            showMsg(sitePublishMsg, err.message, false);
          }
        };

        btns.appendChild(openA);
        btns.appendChild(copyB);
        btns.appendChild(delB);
        card.appendChild(info);
        card.appendChild(btns);
        hostedSitesList.appendChild(card);
      });
    } catch (err) {
      if (sitePublishMsg) showMsg(sitePublishMsg, err.message, false);
    }
  }

  document.querySelectorAll(".preset-min").forEach((btn) => {
    btn.addEventListener("click", () => {
      cfgFreeMinutes.value = btn.getAttribute("data-min");
    });
  });

  function formatSec(sec) {
    const m = Math.floor(sec / 60);
    const s = sec % 60;
    return `${m}m ${String(s).padStart(2, "0")}s`;
  }

  async function loadDashboard() {
    try {
      const data = await apiRequest("/web-admin/dashboard", { token: adminToken });
      adminAuthCard.classList.add("hidden");
      dashboardEl.classList.remove("hidden");
      logoutBtn.classList.remove("hidden");

      const cfg = data.subscriptionConfig || {};
      cfgFreeMinutes.value = cfg.freeDailyMinutes ?? 15;
      cfgPriceText.value = cfg.licensePriceText || "৳499 Lifetime Pro";
      cfgWebsiteUrl.value = cfg.websiteUrl ?? "";
      cfgFreeEnabled.checked = cfg.freeModeEnabled !== false;
      const lockedSet = new Set(Array.isArray(cfg.premiumLockedFeatures) ? cfg.premiumLockedFeatures : ["pc_link"]);
      cfgPcLock.checked = cfg.pcLinkRequiresPro !== false || lockedSet.has("pc_link");
      document.querySelectorAll(".prem-lock-cb").forEach((cb) => {
        cb.checked = lockedSet.has(cb.value);
      });
      if (cfgServerShutdown) cfgServerShutdown.checked = Boolean(cfg.serverShutdownEnabled);
      if (cfgUpdatePopup) cfgUpdatePopup.checked = Boolean(cfg.updatePopupEnabled);
      if (cfgPopupTitle) cfgPopupTitle.value = cfg.broadcastPopupTitle || "";
      if (cfgPopupMsg) cfgPopupMsg.value = cfg.broadcastPopupMessage || "";
      if (cfgUpdateUrl) cfgUpdateUrl.value = cfg.updateDownloadUrl || "";
      customLinkRows = Array.isArray(cfg.customLinks)
        ? cfg.customLinks.map((c) => ({ label: c.label || "", url: c.url || "", editing: false }))
        : [];
      renderCustomLinksEditor();
      loadHostedSites();

      const prof = data.adminProfile || {};
      if (admName) admName.value = prof.adminName || "";
      if (admEmail) admEmail.value = prof.adminEmail || "";
      if (admDevice) admDevice.value = prof.adminDevice || "";
      if (admBio) admBio.value = prof.adminBio || "";
      if (admCreatorName) admCreatorName.value = prof.creatorName || "";
      if (admCreatorBio) admCreatorBio.value = prof.creatorBio || "";

      licensesTableBody.innerHTML = "";
      (data.licenses || []).forEach((lic) => {
        const tr = document.createElement("tr");
        const statusClass = lic.status === "ACTIVE" ? "badge-pro" : "badge-revoked";
        tr.innerHTML = `
          <td><strong>${lic.licenseKey}</strong></td>
          <td>${lic.planName}</td>
          <td><span class="badge ${statusClass}">${lic.status}</span></td>
          <td>${lic.boundDeviceId ? lic.boundDeviceModel || lic.boundDeviceId : "Unbound"}</td>
          <td class="row-gap"></td>
        `;
        const actionsCell = tr.lastElementChild;
        if (lic.boundDeviceId) {
          const b = document.createElement("button");
          b.className = "chip";
          b.textContent = "Unlink";
          b.onclick = () => licenseAction(lic.licenseKey, "unlink");
          actionsCell.appendChild(b);
        }
        const toggleBtn = document.createElement("button");
        toggleBtn.className = lic.status === "ACTIVE" ? "btn-danger" : "chip";
        toggleBtn.textContent = lic.status === "ACTIVE" ? "Revoke" : "Restore";
        toggleBtn.onclick = () =>
          licenseAction(lic.licenseKey, lic.status === "ACTIVE" ? "revoke" : "restore");
        actionsCell.appendChild(toggleBtn);
        licensesTableBody.appendChild(tr);
      });

      devicesTableBody.innerHTML = "";
      const nowMs = Date.now();
      (data.deviceQuotas || []).forEach((dev) => {
        const isOnline = Number(dev.lastSeenMs || 0) > 0 && nowMs - Number(dev.lastSeenMs) <= 180000;
        const statusDot = isOnline ? "🟢 Online" : "⚪ Offline";
        const tierLabel = dev.isBanned
          ? "BANNED"
          : (dev.isAdminAccount ? "ADMIN" : (dev.isPro ? "PRO" : "FREE"));
        const tierClass = dev.isBanned
          ? "badge-revoked"
          : (dev.isAdminAccount || dev.isPro ? "badge-pro" : "badge-free");
        const tr = document.createElement("tr");
        tr.innerHTML = `
          <td><strong>${dev.userName || "Brsti User"}</strong><div style="font-size:12px;color:var(--text-slate);">${statusDot}</div></td>
          <td>${dev.deviceModel || dev.deviceId}</td>
          <td>${dev.dateKey || "-"}</td>
          <td>${dev.isAdminAccount ? "Unlimited" : formatSec(dev.usedSecondsToday || 0)}</td>
          <td><span class="badge ${tierClass}">${tierLabel}</span></td>
          <td class="row-gap"></td>
        `;
        const ctrlCell = tr.lastElementChild;
        const adminBtn = document.createElement("button");
        adminBtn.className = "chip";
        adminBtn.textContent = dev.isAdminAccount ? "Remove Admin" : "Make Admin";
        adminBtn.onclick = () => deviceRoleAction(dev.deviceId, !dev.isAdminAccount);
        ctrlCell.appendChild(adminBtn);

        if (!dev.isAdminAccount) {
          const banBtn = document.createElement("button");
          banBtn.className = dev.isBanned ? "chip" : "btn-danger";
          banBtn.textContent = dev.isBanned ? "Unban" : "Ban";
          banBtn.onclick = () => deviceBanAction(dev.deviceId, dev.deviceModel, !dev.isBanned);
          ctrlCell.appendChild(banBtn);
        }
        devicesTableBody.appendChild(tr);
      });
    } catch (err) {
      sessionStorage.removeItem(TOKEN_KEY);
      adminToken = "";
      adminAuthCard.classList.remove("hidden");
      dashboardEl.classList.add("hidden");
      logoutBtn.classList.add("hidden");
      showMsg(authMsg, err.message, false);
    }
  }

  async function licenseAction(licenseKey, action) {
    try {
      await apiRequest("/web-admin/licenses/action", {
        method: "POST",
        token: adminToken,
        body: { licenseKey, action },
      });
      await loadDashboard();
    } catch (err) {
      alert(err.message);
    }
  }

  async function deviceRoleAction(deviceId, makeAdmin) {
    try {
      await apiRequest("/web-admin/device-role", {
        method: "POST",
        token: adminToken,
        body: { deviceId, makeAdmin },
      });
      await loadDashboard();
    } catch (err) {
      alert(err.message);
    }
  }

  async function deviceBanAction(deviceId, deviceModel, ban) {
    try {
      await apiRequest("/web-admin/device-ban", {
        method: "POST",
        token: adminToken,
        body: { deviceId, deviceModel, ban },
      });
      await loadDashboard();
    } catch (err) {
      alert(err.message);
    }
  }

  apiRequest("/web-admin/bootstrap")
    .then((res) => {
      adminInitialized = Boolean(res.initialized);
      if (adminToken && adminInitialized) {
        loadDashboard();
      }
    })
    .catch((err) => {
      if (!isLocalStatic) showMsg(authMsg, err.message, false);
    });

  authSubmitBtn.addEventListener("click", async () => {
    const passcode = passcodeInput.value.trim();
    if (passcode.length < 6) {
      return showMsg(authMsg, "Minimum 6 characters required.", false);
    }
    try {
      const endpoint = adminInitialized ? "/web-admin/login" : "/web-admin/setup-passcode";
      const res = await apiRequest(endpoint, { method: "POST", body: { passcode } });
      adminToken = res.token;
      sessionStorage.setItem(TOKEN_KEY, adminToken);
      adminInitialized = true;
      await loadDashboard();
    } catch (err) {
      showMsg(authMsg, err.message, false);
    }
  });

  logoutBtn.addEventListener("click", () => {
    sessionStorage.removeItem(TOKEN_KEY);
    adminToken = "";
    dashboardEl.classList.add("hidden");
    logoutBtn.classList.add("hidden");
    adminAuthCard.classList.remove("hidden");
  });

  saveConfigBtn.addEventListener("click", async () => {
    try {
      const selectedLocks = [];
      if (cfgPcLock.checked) selectedLocks.push("pc_link");
      document.querySelectorAll(".prem-lock-cb").forEach((cb) => {
        if (cb.checked && !selectedLocks.includes(cb.value)) {
          selectedLocks.push(cb.value);
        }
      });
      await apiRequest("/web-admin/config", {
        method: "POST",
        token: adminToken,
        body: {
          freeDailyMinutes: Number(cfgFreeMinutes.value || 15),
          freeModeEnabled: cfgFreeEnabled.checked,
          pcLinkRequiresPro: cfgPcLock.checked,
          premiumLockedFeatures: selectedLocks,
          licensePriceText: cfgPriceText.value.trim(),
          websiteUrl: cfgWebsiteUrl.value.trim(),
          customLinks: customLinkRows.filter((c) => c.label.trim() && c.url.trim()),
          serverShutdownEnabled: Boolean(cfgServerShutdown?.checked),
          updatePopupEnabled: Boolean(cfgUpdatePopup?.checked),
          broadcastPopupTitle: cfgPopupTitle?.value.trim() || "",
          broadcastPopupMessage: cfgPopupMsg?.value.trim() || "",
          updateDownloadUrl: cfgUpdateUrl?.value.trim() || "",
        },
      });
      showMsg(cfgStatusMsg, "Settings saved! Website ebong Android app sathe sathe sync hobe.", true);
    } catch (err) {
      showMsg(cfgStatusMsg, err.message, false);
    }
  });

  if (saveAdminProfileBtn) {
    saveAdminProfileBtn.addEventListener("click", async () => {
      try {
        await apiRequest("/web-admin/admin-profile", {
          method: "POST",
          token: adminToken,
          body: {
            adminName: admName.value.trim(),
            adminEmail: admEmail.value.trim(),
            adminDevice: admDevice.value.trim(),
            adminBio: admBio.value.trim(),
            creatorName: admCreatorName.value.trim(),
            creatorBio: admCreatorBio.value.trim(),
          },
        });
        showMsg(admProfileStatusMsg, "Admin personal details securely saved.", true);
      } catch (err) {
        showMsg(admProfileStatusMsg, err.message, false);
      }
    });
  }

  if (changePassBtn) {
    changePassBtn.addEventListener("click", async () => {
      const currentPasscode = curPassInput.value.trim();
      const newPasscode = newPassInput.value.trim();
      if (newPasscode.length < 6) {
        return showMsg(changePassMsg, "New password must be at least 6 chars.", false);
      }
      try {
        const res = await apiRequest("/web-admin/change-passcode", {
          method: "POST",
          token: adminToken,
          body: { currentPasscode, newPasscode },
        });
        if (res.token) {
          adminToken = res.token;
          sessionStorage.setItem(TOKEN_KEY, adminToken);
        }
        curPassInput.value = "";
        newPassInput.value = "";
        showMsg(changePassMsg, res.message || "Admin password updated!", true);
      } catch (err) {
        showMsg(changePassMsg, err.message, false);
      }
    });
  }

  genLicensesBtn.addEventListener("click", async () => {
    try {
      const res = await apiRequest("/web-admin/licenses/generate", {
        method: "POST",
        token: adminToken,
        body: {
          planName: genPlanName.value.trim() || "Brsti Ai Pro Lifetime",
          count: Number(genCount.value || 1),
        },
      });
      showMsg(genResultMsg, `Generated: ${(res.created || []).join(", ")}`, true);
      await loadDashboard();
    } catch (err) {
      showMsg(genResultMsg, err.message, false);
    }
  });

  if (publishSiteBtn) {
    publishSiteBtn.addEventListener("click", async () => {
      try {
        const res = await apiRequest("/web-admin/sites/publish", {
          method: "POST",
          token: adminToken,
          body: {
            title: siteTitleInput?.value.trim() || "Brsti Ai Web Site",
            slug: siteSlugInput?.value.trim() || "",
            html: siteHtmlInput?.value || "",
          },
        });
        const liveUrl = res.site?.liveUrl || "";
        showMsg(sitePublishMsg, `Published live: ${liveUrl}`, true);
        await loadHostedSites();
      } catch (err) {
        showMsg(sitePublishMsg, err.message, false);
      }
    });
  }

  if (refreshSitesBtn) {
    refreshSitesBtn.addEventListener("click", loadHostedSites);
  }

  refreshDashBtn.addEventListener("click", loadDashboard);
})();
