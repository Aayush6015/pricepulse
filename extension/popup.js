const API_BASE = 'http://localhost:8080/api/v1';
const NEW_CONTAINER_VALUE = '__NEW__';

const SUPPORTED_STORES = [
  {
    match: 'amazon.in',
    label: 'AMAZON.IN',
    productPattern: /\/(?:dp|gp\/product|gp\/aw\/d)\/[a-z0-9]{10}(?:\/|$)/i,
  },
  {
    match: 'flipkart.com',
    label: 'FLIPKART',
    productPattern: /\/p\/itm[a-z0-9]+/i,
  },
  {
    match: 'myntra.com',
    label: 'MYNTRA',
    productPattern: /\/\d+\/buy(?:\/|$)/i,
  },
  {
    match: 'ajio.com',
    label: 'AJIO',
    productPattern: /\/p\/[a-z0-9_-]+/i,
  },
  {
    match: 'thesouledstore.com',
    label: 'SOULED STORE',
    productPattern: /^\/product\/[^/]+/i,
  },
];

const state = {
  savedEmails: [],
  activeEmail: '',
  userId: null,
  containers: [],
  containerItemsMap: {},
  tabUrl: '',
  tabTitle: '',
  matchedDomainStore: null,
  supportedProduct: null,
  isDuplicateInSelected: false,
};

const els = {
  setupView: document.getElementById('setup-view'),
  setupAddForm: document.getElementById('setup-add-form'),
  setupEmailInput: document.getElementById('setup-email-input'),
  setupEmailList: document.getElementById('setup-email-list'),
  setupError: document.getElementById('setup-error'),
  setupContinueBtn: document.getElementById('setup-continue-btn'),

  trackerView: document.getElementById('tracker-view'),
  storeBadge: document.getElementById('store-badge'),
  tabDomain: document.getElementById('tab-domain'),
  tabTitle: document.getElementById('tab-title'),
  statusBanner: document.getElementById('status-banner'),

  emailSelect: document.getElementById('email-select'),
  toggleAddEmailBtn: document.getElementById('toggle-add-email-btn'),
  inlineEmailForm: document.getElementById('inline-email-form'),
  inlineEmailInput: document.getElementById('inline-email-input'),

  containerSelect: document.getElementById('container-select'),
  newContainerGroup: document.getElementById('new-container-group'),
  newContainerInput: document.getElementById('new-container-input'),

  trackForm: document.getElementById('track-form'),
  targetPriceInput: document.getElementById('target-price-input'),
  submitTrackBtn: document.getElementById('submit-track-btn'),
};

async function apiRequest(path, options = {}) {
  const response = await fetch(`${API_BASE}${path}`, {
    ...options,
    headers: {
      'Content-Type': 'application/json',
      ...(options.headers || {}),
    },
  });

  if (!response.ok) {
    let detail = `HTTP ${response.status}`;
    try {
      const body = await response.json();
      if (body.detail) detail = body.detail;
    } catch {
    }
    const err = new Error(detail);
    err.status = response.status;
    throw err;
  }

  if (response.status === 204) return null;
  return response.json();
}

function inspectTabUrl(rawUrl) {
  try {
    const url = new URL(rawUrl);
    if (!['http:', 'https:'].includes(url.protocol)) {
      return { domainStore: null, productStore: null };
    }
    const host = url.hostname.toLowerCase();
    const domainStore =
      SUPPORTED_STORES.find((s) => host === s.match || host.endsWith(`.${s.match}`)) || null;

    if (!domainStore) {
      return { domainStore: null, productStore: null };
    }

    const isProductPage = domainStore.productPattern.test(url.pathname);
    return {
      domainStore,
      productStore: isProductPage ? domainStore : null,
    };
  } catch {
    return { domainStore: null, productStore: null };
  }
}

function normalizeForComparison(rawUrl) {
  try {
    const parsed = new URL(rawUrl);
    const cleanPath = parsed.pathname.replace(/\/+$/, '').toLowerCase();
    return `${parsed.hostname.replace(/^www\./, '').toLowerCase()}${cleanPath}`;
  } catch {
    return rawUrl.trim().toLowerCase();
  }
}

function extractProductKey(normalizedUrl) {
  const amazonAsin = normalizedUrl.match(/\/(?:dp|gp\/product|gp\/aw\/d)\/([a-z0-9]{10})/);
  if (amazonAsin) return `amazon:${amazonAsin[1]}`;

  const flipkartItm = normalizedUrl.match(/\/p\/(itm[a-z0-9]+)/);
  if (flipkartItm) return `flipkart:${flipkartItm[1]}`;

  const myntraBuy = normalizedUrl.match(/\/(\d+)\/buy$/);
  if (myntraBuy) return `myntra:${myntraBuy[1]}`;

  const ajioCode = normalizedUrl.match(/\/p\/([a-z0-9_-]+)/);
  if (ajioCode) return `ajio:${ajioCode[1]}`;

  return null;
}

function isSameProductUrl(tabUrl, canonicalUrl) {
  const normTab = normalizeForComparison(tabUrl);
  const normCanonical = normalizeForComparison(canonicalUrl);
  if (normTab === normCanonical) return true;

  const keyA = extractProductKey(normTab);
  const keyB = extractProductKey(normCanonical);
  return Boolean(keyA && keyB && keyA === keyB);
}

function showBanner(type, message) {
  els.statusBanner.className = `banner banner-${type}`;
  els.statusBanner.textContent = message;
  els.statusBanner.classList.remove('hidden');
}

function hideBanner() {
  els.statusBanner.classList.add('hidden');
}

function setFormEnabled(enabled) {
  els.targetPriceInput.disabled = !enabled;
  els.submitTrackBtn.disabled = !enabled;
}

function renderSetupChips() {
  els.setupEmailList.innerHTML = '';
  for (const email of state.savedEmails) {
    const chip = document.createElement('span');
    chip.className = 'chip';
    chip.textContent = email;

    const removeBtn = document.createElement('button');
    removeBtn.type = 'button';
    removeBtn.textContent = '×';
    removeBtn.title = `Remove ${email}`;
    removeBtn.addEventListener('click', () => {
      state.savedEmails = state.savedEmails.filter((e) => e !== email);
      renderSetupChips();
    });

    chip.appendChild(removeBtn);
    els.setupEmailList.appendChild(chip);
  }
  els.setupContinueBtn.disabled = state.savedEmails.length === 0;
}

function renderEmailDropdown() {
  els.emailSelect.innerHTML = '';
  for (const email of state.savedEmails) {
    const opt = document.createElement('option');
    opt.value = email;
    opt.textContent = email.toUpperCase();
    if (email === state.activeEmail) opt.selected = true;
    els.emailSelect.appendChild(opt);
  }
}

function renderContainerDropdown() {
  els.containerSelect.innerHTML = '';

  const general = state.containers.filter((c) => c.name.trim().toUpperCase() === 'GENERAL');
  const custom = state.containers.filter((c) => c.name.trim().toUpperCase() !== 'GENERAL');
  const ordered = [...general, ...custom];

  for (const container of ordered) {
    const opt = document.createElement('option');
    opt.value = String(container.id);
    opt.textContent = `${container.name.toUpperCase()} [${String(container.itemCount ?? 0).padStart(2, '0')}]`;
    els.containerSelect.appendChild(opt);
  }

  const newOpt = document.createElement('option');
  newOpt.value = NEW_CONTAINER_VALUE;
  newOpt.textContent = '+ MAKE NEW CONTAINER...';
  els.containerSelect.appendChild(newOpt);

  handleContainerSelectionChange();
}

function handleContainerSelectionChange() {
  const selectedVal = els.containerSelect.value;
  const isCreatingNew = selectedVal === NEW_CONTAINER_VALUE;

  els.newContainerGroup.classList.toggle('hidden', !isCreatingNew);
  els.newContainerInput.required = isCreatingNew;

  if (!state.supportedProduct) {
    setFormEnabled(false);
    return;
  }

  if (isCreatingNew) {
    state.isDuplicateInSelected = false;
    hideBanner();
    setFormEnabled(true);
    els.newContainerInput.focus();
    return;
  }

  const containerId = Number(selectedVal);
  const existingItems = state.containerItemsMap[containerId] || [];
  const duplicateItem = existingItems.find((item) =>
    (item.storeListings || []).some((listing) => isSameProductUrl(state.tabUrl, listing.canonicalUrl))
  );

  if (duplicateItem) {
    state.isDuplicateInSelected = true;
    const containerObj = state.containers.find((c) => c.id === containerId);
    const containerName = containerObj ? containerObj.name.toUpperCase() : 'THIS CONTAINER';
    showBanner(
      'warn',
      `ALREADY IN ${containerName} // TARGET ₹${Math.round(duplicateItem.targetPrice).toLocaleString('en-IN')}`
    );
    setFormEnabled(false);
  } else {
    state.isDuplicateInSelected = false;
    hideBanner();
    setFormEnabled(true);
  }
}

async function loadWorkspaceForEmail(email) {
  if (state.supportedProduct) {
    hideBanner();
  }
  setFormEnabled(false);
  els.containerSelect.innerHTML = '<option>LOADING CONTAINERS...</option>';

  try {
    const user = await apiRequest('/users/session', {
      method: 'POST',
      body: JSON.stringify({ email }),
    });
    state.userId = user.id;
    state.activeEmail = email;
    await chrome.storage.local.set({
      savedEmails: state.savedEmails,
      activeEmail: state.activeEmail,
    });

    const containers = await apiRequest(`/users/${user.id}/containers`);
    state.containers = containers;

    const itemEntries = await Promise.all(
      containers.map(async (c) => {
        const items = await apiRequest(`/users/${user.id}/containers/${c.id}/items`);
        return [c.id, items];
      })
    );
    state.containerItemsMap = Object.fromEntries(itemEntries);

    renderContainerDropdown();
  } catch (err) {
    showBanner('error', `BACKEND ERROR: ${err.message.toUpperCase()}`);
  }
}

async function initActiveTab() {
  const [tab] = await chrome.tabs.query({ active: true, currentWindow: true });
  state.tabUrl = tab?.url || '';
  state.tabTitle = tab?.title || state.tabUrl || 'Unknown Page';

  const { domainStore, productStore } = inspectTabUrl(state.tabUrl);
  state.matchedDomainStore = domainStore;
  state.supportedProduct = productStore;

  els.tabTitle.textContent = state.tabTitle;

  if (productStore) {
    els.storeBadge.textContent = productStore.label;
    els.storeBadge.classList.remove('unsupported');
    els.tabDomain.textContent = 'PRODUCT PAGE READY';
  } else if (domainStore) {
    els.storeBadge.textContent = domainStore.label;
    els.storeBadge.classList.add('unsupported');
    els.tabDomain.textContent = 'NOT A PRODUCT PAGE';
    showBanner(
      'warn',
      `OPEN AN INDIVIDUAL PRODUCT PAGE ON ${domainStore.label} (CATEGORY OR SEARCH PAGES CANNOT BE TRACKED).`
    );
    setFormEnabled(false);
  } else {
    els.storeBadge.textContent = 'UNSUPPORTED SITE';
    els.storeBadge.classList.add('unsupported');
    els.tabDomain.textContent = 'OPEN A PRODUCT PAGE';
    showBanner(
      'warn',
      'OPEN A SINGLE PRODUCT PAGE ON AMAZON.IN, FLIPKART, MYNTRA, AJIO, OR THE SOULED STORE TO TRACK.'
    );
    setFormEnabled(false);
  }
}

async function enterTrackerView() {
  els.setupView.classList.add('hidden');
  els.trackerView.classList.remove('hidden');
  renderEmailDropdown();
  await initActiveTab();
  await loadWorkspaceForEmail(state.activeEmail);
}

els.setupAddForm.addEventListener('submit', (e) => {
  e.preventDefault();
  const email = els.setupEmailInput.value.trim().toLowerCase();
  if (!email || !email.includes('@')) return;

  if (!state.savedEmails.includes(email)) {
    state.savedEmails.push(email);
  }
  els.setupEmailInput.value = '';
  renderSetupChips();
});

els.setupContinueBtn.addEventListener('click', async () => {
  if (state.savedEmails.length === 0) return;
  state.activeEmail = state.savedEmails[0];
  await chrome.storage.local.set({
    savedEmails: state.savedEmails,
    activeEmail: state.activeEmail,
  });
  await enterTrackerView();
});

els.emailSelect.addEventListener('change', async () => {
  const chosen = els.emailSelect.value;
  await loadWorkspaceForEmail(chosen);
});

els.toggleAddEmailBtn.addEventListener('click', () => {
  els.inlineEmailForm.classList.toggle('hidden');
  if (!els.inlineEmailForm.classList.contains('hidden')) {
    els.inlineEmailInput.focus();
  }
});

els.inlineEmailForm.addEventListener('submit', async (e) => {
  e.preventDefault();
  const email = els.inlineEmailInput.value.trim().toLowerCase();
  if (!email || !email.includes('@')) return;

  if (!state.savedEmails.includes(email)) {
    state.savedEmails.push(email);
  }
  state.activeEmail = email;
  els.inlineEmailInput.value = '';
  els.inlineEmailForm.classList.add('hidden');

  renderEmailDropdown();
  await loadWorkspaceForEmail(email);
});

els.containerSelect.addEventListener('change', handleContainerSelectionChange);

els.trackForm.addEventListener('submit', async (e) => {
  e.preventDefault();
  if (!state.supportedProduct || !state.userId || state.isDuplicateInSelected) return;

  const targetPrice = Number(els.targetPriceInput.value);
  if (!targetPrice || targetPrice <= 0) {
    showBanner('error', 'ENTER A VALID TARGET PRICE ABOVE ₹0');
    return;
  }

  const originalBtnText = els.submitTrackBtn.textContent;
  setFormEnabled(false);
  els.submitTrackBtn.textContent = 'SCRAPING...';
  hideBanner();

  try {
    let containerId;
    let containerName;

    if (els.containerSelect.value === NEW_CONTAINER_VALUE) {
      const rawName = els.newContainerInput.value.trim();
      if (!rawName) {
        showBanner('error', 'ENTER A NAME FOR THE NEW CONTAINER');
        setFormEnabled(true);
        els.submitTrackBtn.textContent = originalBtnText;
        return;
      }
      const createdContainer = await apiRequest(`/users/${state.userId}/containers`, {
        method: 'POST',
        body: JSON.stringify({ name: rawName }),
      });
      containerId = createdContainer.id;
      containerName = createdContainer.name;
      state.containers.push(createdContainer);
      state.containerItemsMap[containerId] = [];
    } else {
      containerId = Number(els.containerSelect.value);
      const existing = state.containers.find((c) => c.id === containerId);
      containerName = existing ? existing.name : 'WATCHLIST';
    }

    const trackedItem = await apiRequest(
      `/users/${state.userId}/containers/${containerId}/items`,
      {
        method: 'POST',
        body: JSON.stringify({
          url: state.tabUrl,
          targetPrice,
        }),
      }
    );

    state.containerItemsMap[containerId] = [
      trackedItem,
      ...(state.containerItemsMap[containerId] || []),
    ];
    const targetContainer = state.containers.find((c) => c.id === containerId);
    if (targetContainer) {
      targetContainer.itemCount = (targetContainer.itemCount ?? 0) + 1;
    }

    els.newContainerInput.value = '';
    els.targetPriceInput.value = '';
    renderContainerDropdown();
    els.containerSelect.value = String(containerId);
    handleContainerSelectionChange();

    showBanner(
      'success',
      `ADDED TO ${containerName.toUpperCase()} // CURRENT ₹${Math.round(trackedItem.lowestCurrentPrice).toLocaleString('en-IN')}`
    );
  } catch (err) {
    if (err.status === 409) {
      showBanner('warn', err.message.toUpperCase());
    } else {
      showBanner('error', `FAILED: ${err.message.toUpperCase()}`);
      setFormEnabled(true);
    }
  } finally {
    els.submitTrackBtn.textContent = originalBtnText;
  }
});

(async function boot() {
  const stored = await chrome.storage.local.get(['savedEmails', 'activeEmail']);
  state.savedEmails = Array.isArray(stored.savedEmails) ? stored.savedEmails : [];
  state.activeEmail = stored.activeEmail || state.savedEmails[0] || '';

  if (state.savedEmails.length === 0) {
    els.setupView.classList.remove('hidden');
    renderSetupChips();
  } else {
    await enterTrackerView();
  }
})();