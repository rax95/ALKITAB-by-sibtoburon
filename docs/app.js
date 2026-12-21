// ALKITAB by raxx — Installable Progressive Web App
// Uses safe DOM APIs (textContent / createElement) for all remote Firestore & Bible data.

const FIREBASE_CONFIG = {
  projectId: "gen-lang-client-0590271092",
  appId: "1:1088496038536:web:alkitab-raxx-pwa",
  databaseId: "ai-studio-android-alkitabb-a8ae22cb-ceb0-4d67-8407-9929a033c73f"
};

const STORAGE_KEYS = {
  prefs: "alkitab_pwa_prefs_v1",
  bookmarks: "alkitab_pwa_bookmarks_v1",
  highlights: "alkitab_pwa_highlights_v1"
};

const BOOKS = window.BIBLE_BOOKS || [];
const TRANSLATIONS = window.BIBLE_TRANSLATIONS || [];

const DEFAULT_PREFS = {
  lang: "ms",
  theme: "auto",
  bookUsfm: "JHN",
  chapter: 3,
  translation: "TB",
  fontSize: 17,
  fontBold: false,
  pedomanFontSize: 16
};

const state = {
  prefs: loadJson(STORAGE_KEYS.prefs, DEFAULT_PREFS),
  bookmarks: loadJson(STORAGE_KEYS.bookmarks, []),
  highlights: loadJson(STORAGE_KEYS.highlights, []),
  activeTab: "bible",
  bibleView: "read",
  currentVerses: [],
  selectedVerses: new Set(),
  searchQuery: "",
  pedomanOffsetDays: 0,
  discussions: [],
  discussionsLoaded: false,
  discussionsError: null,
  discussionSearch: "",
  customTranslations: [],
  deferredInstallPrompt: null,
  pickerTestament: "OT",
  pickerSelectedBook: null,
  wheelHue: 45,
  wheelSat: 0.72,
  wheelVal: 0.95
};

const I18N = {
  ms: {
    headerSubtitle: "Edisi Web • Boleh Dipasang",
    install: "Pasang",
    read: "Baca",
    saved: "Disimpan",
    searchChapterPh: "Cari dalam bab ini...",
    prev: "← Sebelumnya",
    next: "Seterusnya →",
    selectedCount: (n) => `${n} ayat dipilih`,
    bookmark: "Bookmark",
    color: "Warna",
    clearColor: "Padam Warna",
    copy: "Salin",
    share: "Kongsi",
    savedTitle: "Bookmark & Sorotan",
    savedSub: "Disimpan secara setempat pada pelayar ini. Anda boleh eksport atau import sandaran JSON di tab Akaun.",
    emptySaved: "Belum ada ayat yang ditanda buku atau disorot.",
    loadingChapter: "Memuatkan bab Alkitab…",
    chapterFallbackTitle: (ref, code) => `${ref} (${code})`,
    chapterFallbackBody: (code) =>
      `Teks penuh untuk ${code} tidak tersedia melalui API pelayar terbuka atas sebab hak cipta. Anda boleh membacanya terus di Bible.com atau tukar ke terjemahan TB, NIV, NLT, NKJV, KJV, atau WEB.`,
    chapterErrorBody: "Tidak dapat memuatkan teks bab buat masa ini. Semak sambungan internet atau buka di Bible.com.",
    openBibleCom: "Buka di Bible.com ↗",
    switchToTb: "Baca TB",
    switchToKjv: "Baca KJV",
    today: "Hari Ini",
    pedomanBody:
      "Renungan harian diselaraskan mengikut zon masa Asia/Kuching (UTC+8). Tekan butang di bawah untuk membaca teks penuh Pedoman Harian rasmi untuk tarikh yang dipilih.",
    pedomanOpen: "Buka pedomanharian.org ↗",
    discSearchPh: "Cari perbincangan komuniti...",
    discLoading: "Memuatkan perbincangan dari awan…",
    discEmpty: "Tiada perbincangan ditemui.",
    discError: "Tidak dapat memuatkan perbincangan (luar talian atau sambungan gagal).",
    discRepliesLoading: "Memuatkan balasan…",
    discNoReplies: "Belum ada balasan.",
    discLikes: (n) => `${n} suka`,
    pwaBadge: "PWA • iOS, Android & Desktop",
    installTitle: "Pasang ALKITAB by raxx",
    installSub: "Gunakan seperti aplikasi sebenar di skrin utama iPhone, iPad, Android, atau komputer anda.",
    installBtn: "Pasang Aplikasi",
    iosGuideBtn: "Panduan iOS Safari",
    installInstalled: "Aplikasi sudah dijalankan dalam mod dipasang.",
    installReady: "Pelayar anda menyokong pemasangan terus. Tekan Pasang Aplikasi.",
    installManual: "Pada iPhone/iPad Safari: tekan Kongsi → Tambah ke Skrin Utama.",
    shareLinkTitle: "Pautan Versi Web",
    shareLinkSub: "Salin atau kongsi pautan ini untuk dibuka di mana-mana pelayar.",
    copyLink: "Salin Pautan",
    settingsTitle: "Tetapan",
    langLabel: "Bahasa",
    langSub: "Bahasa Melayu atau English",
    themeLabel: "Tema",
    themeSub: "Auto, Terang, atau Gelap",
    themeAuto: "Auto",
    themeLight: "Terang",
    themeDark: "Gelap",
    backupTitle: "Data Ayat Tersimpan",
    backupSub: "Bookmark dan sorotan anda disimpan secara setempat dalam pelayar ini.",
    bookmarksStat: "Bookmark",
    highlightsStat: "Sorotan",
    exportJson: "Eksport JSON",
    importJson: "Import JSON",
    cloudCatalogTitle: "Terjemahan Tersuai (Awan)",
    cloudCatalogSub: "Senarai terjemahan Alkitab yang dimuat naik melalui aplikasi Android.",
    cloudCatalogEmpty: "Tiada terjemahan tersuai ditemui atau sedang luar talian.",
    navBible: "Alkitab",
    navPedoman: "Pedoman",
    navDiscussions: "Perbincangan",
    navAccount: "Akaun",
    pickerTitle: "Pilih Kitab & Bab",
    ot: "Perjanjian Lama",
    nt: "Perjanjian Baru",
    backBooks: "← Kitab",
    wheelTitle: "Roda Warna Sorotan",
    wheelBrightness: "Kecerahan",
    wheelPreview: "Pratonton sorotan ayat",
    cancel: "Batal",
    applyColor: "Guna Warna",
    iosTitle: "Pasang di iPhone / iPad (Safari)",
    iosDone: "Faham",
    toastCopied: "Disalin ke papan klip!",
    toastLinkCopied: "Pautan web disalin!",
    toastBookmarked: "Ayat ditanda buku.",
    toastUnbookmarked: "Bookmark dibuang.",
    toastHighlighted: "Warna sorotan disimpan.",
    toastHighlightCleared: "Sorotan warna dipadam.",
    toastExported: "Sandaran JSON dimuat turun.",
    toastImported: (b, h) => `Berjaya import ${b} bookmark & ${h} sorotan.`,
    toastImportError: "Fail JSON tidak sah."
  },
  en: {
    headerSubtitle: "Web Edition • Installable",
    install: "Install",
    read: "Read",
    saved: "Saved",
    searchChapterPh: "Search in this chapter...",
    prev: "← Previous",
    next: "Next →",
    selectedCount: (n) => `${n} verse${n > 1 ? "s" : ""} selected`,
    bookmark: "Bookmark",
    color: "Color",
    clearColor: "Clear Color",
    copy: "Copy",
    share: "Share",
    savedTitle: "Bookmarks & Highlights",
    savedSub: "Saved locally in this browser. Export or import a JSON backup from the Account tab.",
    emptySaved: "No bookmarked or highlighted verses yet.",
    loadingChapter: "Loading Bible chapter…",
    chapterFallbackTitle: (ref, code) => `${ref} (${code})`,
    chapterFallbackBody: (code) =>
      `Full text for ${code} is not available via open browser APIs due to publisher licensing. Open it directly on Bible.com or switch to TB, NIV, NLT, NKJV, KJV, or WEB.`,
    chapterErrorBody: "Could not load this chapter right now. Check your connection or open it on Bible.com.",
    openBibleCom: "Open on Bible.com ↗",
    switchToTb: "Read TB",
    switchToKjv: "Read KJV",
    today: "Today",
    pedomanBody:
      "Daily devotional date follows the Asia/Kuching timezone (UTC+8). Tap below to read the full official Pedoman Harian devotional for the selected date.",
    pedomanOpen: "Open pedomanharian.org ↗",
    discSearchPh: "Search community discussions...",
    discLoading: "Loading discussions from the cloud…",
    discEmpty: "No discussions found.",
    discError: "Unable to load discussions (offline or connection unavailable).",
    discRepliesLoading: "Loading replies…",
    discNoReplies: "No replies yet.",
    discLikes: (n) => `${n} like${n === 1 ? "" : "s"}`,
    pwaBadge: "PWA • iOS, Android & Desktop",
    installTitle: "Install ALKITAB by raxx",
    installSub: "Add it to your Home Screen on iPhone, iPad, Android, or desktop for an app-like experience.",
    installBtn: "Install App",
    iosGuideBtn: "iOS Safari Guide",
    installInstalled: "Already running as an installed app.",
    installReady: "Your browser supports direct install. Tap Install App.",
    installManual: "On iPhone/iPad Safari: tap Share → Add to Home Screen.",
    shareLinkTitle: "Web App Link",
    shareLinkSub: "Copy or share this link to open on any browser or device.",
    copyLink: "Copy Link",
    settingsTitle: "Settings",
    langLabel: "Language",
    langSub: "Bahasa Melayu or English",
    themeLabel: "Theme",
    themeSub: "Auto, Light, or Dark",
    themeAuto: "Auto",
    themeLight: "Light",
    themeDark: "Dark",
    backupTitle: "Saved Verses Data",
    backupSub: "Your bookmarks and highlights are stored locally in this browser.",
    bookmarksStat: "Bookmarks",
    highlightsStat: "Highlights",
    exportJson: "Export JSON",
    importJson: "Import JSON",
    cloudCatalogTitle: "Custom Translations (Cloud)",
    cloudCatalogSub: "Bible translations uploaded from the Android app.",
    cloudCatalogEmpty: "No custom translations found or currently offline.",
    navBible: "Bible",
    navPedoman: "Pedoman",
    navDiscussions: "Discussions",
    navAccount: "Account",
    pickerTitle: "Choose Book & Chapter",
    ot: "Old Testament",
    nt: "New Testament",
    backBooks: "← Books",
    wheelTitle: "Highlight Color Wheel",
    wheelBrightness: "Brightness",
    wheelPreview: "Verse highlight preview",
    cancel: "Cancel",
    applyColor: "Apply Color",
    iosTitle: "Install on iPhone / iPad (Safari)",
    iosDone: "Got it",
    toastCopied: "Copied to clipboard!",
    toastLinkCopied: "Web link copied!",
    toastBookmarked: "Verse bookmarked.",
    toastUnbookmarked: "Bookmark removed.",
    toastHighlighted: "Highlight color saved.",
    toastHighlightCleared: "Highlight cleared.",
    toastExported: "JSON backup downloaded.",
    toastImported: (b, h) => `Imported ${b} bookmarks & ${h} highlights.`,
    toastImportError: "Invalid JSON backup file."
  }
};

function t() {
  return I18N[state.prefs.lang === "en" ? "en" : "ms"];
}

function loadJson(key, fallback) {
  try {
    const raw = localStorage.getItem(key);
    if (!raw) return Array.isArray(fallback) ? [...fallback] : { ...fallback };
    const parsed = JSON.parse(raw);
    if (Array.isArray(fallback)) return Array.isArray(parsed) ? parsed : [];
    return { ...fallback, ...(parsed || {}) };
  } catch {
    return Array.isArray(fallback) ? [...fallback] : { ...fallback };
  }
}

function savePrefs() {
  try {
    localStorage.setItem(STORAGE_KEYS.prefs, JSON.stringify(state.prefs));
  } catch {}
}

function saveBookmarks() {
  try {
    localStorage.setItem(STORAGE_KEYS.bookmarks, JSON.stringify(state.bookmarks));
  } catch {}
  updateSavedCounts();
}

function saveHighlights() {
  try {
    localStorage.setItem(STORAGE_KEYS.highlights, JSON.stringify(state.highlights));
  } catch {}
  updateSavedCounts();
}

function getBook(usfm) {
  return BOOKS.find((b) => b.usfm === usfm) || BOOKS[42] || BOOKS[0];
}

function getTranslation(code) {
  return TRANSLATIONS.find((tr) => tr.code === code) || TRANSLATIONS[1] || TRANSLATIONS[0];
}

function bookNameForTranslation(book, code) {
  if (!book) return "";
  if (code === "BDK") return book.bdk || book.bm;
  if (code === "BM" || code === "TB") return book.bm;
  return book.en;
}

function bibleComUrl(book, chapter, translationCode) {
  const tr = getTranslation(translationCode);
  return `https://www.bible.com/bible/${tr.youVersionId}/${book.usfm}.${chapter}.${tr.code}`;
}

function el(tag, className, text) {
  const node = document.createElement(tag);
  if (className) node.className = className;
  if (text !== undefined && text !== null) node.textContent = String(text);
  return node;
}

function showToast(msg) {
  const toast = document.getElementById("toast");
  toast.textContent = msg;
  toast.classList.remove("hidden");
  clearTimeout(showToast._timer);
  showToast._timer = setTimeout(() => toast.classList.add("hidden"), 2600);
}

function stripHtmlToPlain(html) {
  const tmp = document.createElement("div");
  tmp.innerHTML = String(html || "")
    .replace(/<br\s*\/?>/gi, " ")
    .replace(/<sup[^>]*>.*?<\/sup>/gi, "");
  return (tmp.textContent || "").replace(/\s+/g, " ").trim();
}

// --- THEME & LANGUAGE ---
function applyTheme() {
  const root = document.documentElement;
  if (state.prefs.theme === "light" || state.prefs.theme === "dark") {
    root.setAttribute("data-theme", state.prefs.theme);
  } else {
    root.removeAttribute("data-theme");
  }
  document.querySelectorAll("[data-theme-opt]").forEach((btn) => {
    btn.classList.toggle("active", btn.dataset.themeOpt === state.prefs.theme);
  });
}

function applyLanguage() {
  const d = t();
  document.documentElement.lang = state.prefs.lang === "en" ? "en" : "ms";
  document.getElementById("headerSubtitle").textContent = d.headerSubtitle;
  document.getElementById("headerInstallLabel").textContent = d.install;
  document.getElementById("bibleReadViewBtn").textContent = d.read;
  document.getElementById("bibleSavedViewBtn").innerHTML = `${d.saved} (<span id="savedBadgeCount">${state.bookmarks.length + state.highlights.length}</span>)`;
  document.getElementById("chapterSearchInput").placeholder = d.searchChapterPh;
  document.getElementById("prevChapterBtn").textContent = d.prev;
  document.getElementById("nextChapterBtn").textContent = d.next;
  document.getElementById("selBookmarkBtn").textContent = d.bookmark;
  document.getElementById("selColorWheelBtn").textContent = d.color;
  document.getElementById("selClearColorBtn").textContent = d.clearColor;
  document.getElementById("selCopyBtn").textContent = d.copy;
  document.getElementById("selShareBtn").textContent = d.share;
  document.getElementById("savedBookmarksTitle").textContent = d.savedTitle;
  document.getElementById("savedBookmarksSub").textContent = d.savedSub;
  document.getElementById("pedomanTodayBtn").textContent = d.today;
  document.getElementById("pedomanBodyText").textContent = d.pedomanBody;
  document.getElementById("pedomanSourceLink").textContent = d.pedomanOpen;
  document.getElementById("discussionSearchInput").placeholder = d.discSearchPh;
  document.getElementById("pwaBadge").textContent = d.pwaBadge;
  document.getElementById("installCardTitle").textContent = d.installTitle;
  document.getElementById("installCardSub").textContent = d.installSub;
  document.getElementById("installAppBtn").textContent = d.installBtn;
  document.getElementById("iosGuideBtn").textContent = d.iosGuideBtn;
  document.getElementById("shareLinkTitle").textContent = d.shareLinkTitle;
  document.getElementById("shareLinkSub").textContent = d.shareLinkSub;
  document.getElementById("copyWebUrlBtn").textContent = d.copyLink;
  document.getElementById("shareWebUrlBtn").textContent = d.share;
  document.getElementById("settingsTitle").textContent = d.settingsTitle;
  document.getElementById("langSettingLabel").textContent = d.langLabel;
  document.getElementById("langSettingSub").textContent = d.langSub;
  document.getElementById("themeSettingLabel").textContent = d.themeLabel;
  document.getElementById("themeSettingSub").textContent = d.themeSub;
  document.getElementById("themeAutoBtn").textContent = d.themeAuto;
  document.getElementById("themeLightBtn").textContent = d.themeLight;
  document.getElementById("themeDarkBtn").textContent = d.themeDark;
  document.getElementById("backupTitle").textContent = d.backupTitle;
  document.getElementById("backupSub").textContent = d.backupSub;
  document.getElementById("statBookmarksLabel").textContent = d.bookmarksStat;
  document.getElementById("statHighlightsLabel").textContent = d.highlightsStat;
  document.getElementById("exportBackupBtn").textContent = d.exportJson;
  document.getElementById("importBackupBtn").textContent = d.importJson;
  document.getElementById("cloudCatalogTitle").textContent = d.cloudCatalogTitle;
  document.getElementById("cloudCatalogSub").textContent = d.cloudCatalogSub;
  document.getElementById("navBibleLabel").textContent = d.navBible;
  document.getElementById("navPedomanLabel").textContent = d.navPedoman;
  document.getElementById("navDiscussionsLabel").textContent = d.navDiscussions;
  document.getElementById("navAccountLabel").textContent = d.navAccount;
  document.getElementById("bookPickerTitle").textContent = d.pickerTitle;
  document.getElementById("pickerOtBtn").textContent = d.ot;
  document.getElementById("pickerNtBtn").textContent = d.nt;
  document.getElementById("pickerBackToBooksBtn").textContent = d.backBooks;
  document.getElementById("colorWheelTitle").textContent = d.wheelTitle;
  document.getElementById("wheelBrightnessLabel").textContent = d.wheelBrightness;
  document.getElementById("wheelPreviewText").textContent = d.wheelPreview;
  document.getElementById("cancelColorWheelBtn").textContent = d.cancel;
  document.getElementById("applyColorWheelBtn").textContent = d.applyColor;
  document.getElementById("iosGuideTitle").textContent = d.iosTitle;
  document.getElementById("doneIosGuideBtn").textContent = d.iosDone;
  document.getElementById("langMsBtn").classList.toggle("active", state.prefs.lang !== "en");
  document.getElementById("langEnBtn").classList.toggle("active", state.prefs.lang === "en");

  const steps = document.getElementById("iosGuideSteps");
  steps.innerHTML = "";
  const list = state.prefs.lang === "en"
    ? [
        "Open this link in Safari on your iPhone or iPad.",
        "Tap the Share button at the bottom of the screen.",
        "Scroll down and choose Add to Home Screen.",
        "Tap Add. The ALKITAB cross icon will appear like a native app."
      ]
    : [
        "Buka pautan ini menggunakan pelayar Safari pada iPhone atau iPad.",
        "Tekan ikon Kongsi (Share) di bahagian bawah skrin.",
        "Tatal ke bawah dan pilih Tambah ke Skrin Utama (Add to Home Screen).",
        "Tekan Tambah (Add). Ikon salib ALKITAB akan muncul seperti aplikasi biasa."
      ];
  list.forEach((line) => steps.appendChild(el("li", "", line)));

  updateInstallNote();
  updatePedomanView();
  updateSelectionOverlay();
  renderDiscussions();
  renderCustomTranslations();
  renderSavedVerses();
}

// --- NAVIGATION ---
function switchTab(tab) {
  state.activeTab = tab;
  ["bible", "pedoman", "discussions", "account"].forEach((id) => {
    document.getElementById(`tab-${id}`).classList.toggle("hidden", id !== tab);
    document.querySelector(`.nav-item[data-tab="${id}"]`).classList.toggle("active", id === tab);
  });
  if (tab === "discussions" && !state.discussionsLoaded) {
    fetchDiscussionsFromFirestore();
  }
  if (tab === "account") {
    updateShareUrl();
    updateSavedCounts();
  }
  window.scrollTo({ top: 0, behavior: "instant" });
}

// --- BIBLE READER ---
function populateTranslations() {
  const select = document.getElementById("translationSelect");
  select.innerHTML = "";
  TRANSLATIONS.forEach((tr) => {
    const opt = document.createElement("option");
    opt.value = tr.code;
    opt.textContent = tr.code;
    select.appendChild(opt);
  });
  select.value = state.prefs.translation;
}

function updateBibleHeader() {
  const book = getBook(state.prefs.bookUsfm);
  const label = `${bookNameForTranslation(book, state.prefs.translation)} ${state.prefs.chapter}`;
  document.getElementById("currentRefLabel").textContent = label;
  document.getElementById("chapterHeadingTitle").textContent = label;
  document.getElementById("chapterVersionBadge").textContent = state.prefs.translation;
  document.getElementById("openBibleComTopLink").href = bibleComUrl(book, state.prefs.chapter, state.prefs.translation);
  document.getElementById("fontBoldBtn").classList.toggle("bold-on", !!state.prefs.fontBold);
  document.getElementById("prevChapterBtn").disabled = book.num === 1 && state.prefs.chapter === 1;
  document.getElementById("nextChapterBtn").disabled = book.num === 66 && state.prefs.chapter === book.chapters;
}

function verseKey(usfm, ch, verseNum, trCode) {
  return `${trCode}__${usfm}__${ch}__${verseNum}`;
}

function getHighlight(usfm, ch, verseNum, trCode) {
  const key = verseKey(usfm, ch, verseNum, trCode);
  return state.highlights.find((h) => h.id === key);
}

function isBookmarked(usfm, ch, verseNum, trCode) {
  const key = verseKey(usfm, ch, verseNum, trCode);
  return state.bookmarks.some((b) => b.id === key);
}

function hexToSoftRgba(hex, alpha = 0.28) {
  const clean = String(hex || "#FFD54F").replace("#", "");
  if (clean.length !== 6) return `rgba(255, 213, 79, ${alpha})`;
  const r = parseInt(clean.slice(0, 2), 16);
  const g = parseInt(clean.slice(2, 4), 16);
  const b = parseInt(clean.slice(4, 6), 16);
  return `rgba(${r}, ${g}, ${b}, ${alpha})`;
}

async function loadChapter() {
  clearSelection();
  updateBibleHeader();
  const container = document.getElementById("bibleContentArea");
  const d = t();
  const book = getBook(state.prefs.bookUsfm);
  const tr = getTranslation(state.prefs.translation);

  container.innerHTML = "";
  container.appendChild(el("div", "loading-box", d.loadingChapter));

  if (!tr.bollsCode && !tr.bibleApiCode) {
    state.currentVerses = [];
    renderFallbackCard(
      d.chapterFallbackTitle(`${bookNameForTranslation(book, tr.code)} ${state.prefs.chapter}`, tr.code),
      d.chapterFallbackBody(tr.code),
      bibleComUrl(book, state.prefs.chapter, tr.code)
    );
    return;
  }

  let verses = null;
  if (tr.bollsCode) {
    try {
      const res = await fetch(`https://bolls.life/get-chapter/${encodeURIComponent(tr.bollsCode)}/${book.num}/${state.prefs.chapter}/`);
      if (res.ok) {
        const data = await res.json();
        if (Array.isArray(data) && data.length > 0) {
          verses = data.map((v) => ({
            verse: Number(v.verse),
            text: stripHtmlToPlain(v.text)
          })).filter((v) => v.verse > 0 && v.text);
        }
      }
    } catch {}
  }

  if (!verses && tr.bibleApiCode) {
    try {
      const query = encodeURIComponent(`${book.en} ${state.prefs.chapter}`);
      const res = await fetch(`https://bible-api.com/${query}?translation=${encodeURIComponent(tr.bibleApiCode)}`);
      if (res.ok) {
        const data = await res.json();
        if (Array.isArray(data.verses) && data.verses.length > 0) {
          verses = data.verses.map((v) => ({
            verse: Number(v.verse),
            text: String(v.text || "").replace(/\s+/g, " ").trim()
          })).filter((v) => v.verse > 0 && v.text);
        }
      }
    } catch {}
  }

  if (!verses || verses.length === 0) {
    state.currentVerses = [];
    renderFallbackCard(
      `${bookNameForTranslation(book, tr.code)} ${state.prefs.chapter}`,
      d.chapterErrorBody,
      bibleComUrl(book, state.prefs.chapter, tr.code)
    );
    return;
  }

  state.currentVerses = verses;
  renderVerses();
}

function renderFallbackCard(title, body, url) {
  const d = t();
  const container = document.getElementById("bibleContentArea");
  container.innerHTML = "";
  const card = el("div", "notice-card");
  card.appendChild(el("h3", "", title));
  card.appendChild(el("p", "", body));
  const actions = el("div", "notice-actions");
  const link = el("a", "pill-btn primary", d.openBibleCom);
  link.href = url;
  link.target = "_blank";
  link.rel = "noopener";
  link.style.textDecoration = "none";
  actions.appendChild(link);
  const tbBtn = el("button", "pill-btn", d.switchToTb);
  tbBtn.type = "button";
  tbBtn.addEventListener("click", () => {
    state.prefs.translation = "TB";
    document.getElementById("translationSelect").value = "TB";
    savePrefs();
    loadChapter();
  });
  const kjvBtn = el("button", "pill-btn", d.switchToKjv);
  kjvBtn.type = "button";
  kjvBtn.addEventListener("click", () => {
    state.prefs.translation = "KJV";
    document.getElementById("translationSelect").value = "KJV";
    savePrefs();
    loadChapter();
  });
  actions.appendChild(tbBtn);
  actions.appendChild(kjvBtn);
  card.appendChild(actions);
  container.appendChild(card);
}

function renderVerses() {
  const container = document.getElementById("bibleContentArea");
  container.innerHTML = "";
  const q = state.searchQuery.trim().toLowerCase();
  const filtered = q
    ? state.currentVerses.filter((v) => v.text.toLowerCase().includes(q) || String(v.verse) === q)
    : state.currentVerses;

  const book = getBook(state.prefs.bookUsfm);
  const trCode = state.prefs.translation;

  filtered.forEach((v) => {
    const row = el("div", "verse-item");
    if (state.selectedVerses.has(v.verse)) row.classList.add("selected");
    row.style.fontSize = `${state.prefs.fontSize}px`;
    row.style.fontWeight = state.prefs.fontBold ? "700" : "400";

    const hl = getHighlight(book.usfm, state.prefs.chapter, v.verse, trCode);
    if (hl && !state.selectedVerses.has(v.verse)) {
      row.style.background = hexToSoftRgba(hl.colorCode, 0.30);
    }

    row.appendChild(el("span", "verse-num", v.verse));
    row.appendChild(document.createTextNode(v.text));
    if (isBookmarked(book.usfm, state.prefs.chapter, v.verse, trCode)) {
      row.appendChild(el("span", "verse-bm-dot", "★"));
    }

    row.addEventListener("click", () => toggleVerseSelection(v.verse));
    container.appendChild(row);
  });
}

function toggleVerseSelection(num) {
  if (state.selectedVerses.has(num)) state.selectedVerses.delete(num);
  else state.selectedVerses.add(num);
  updateSelectionOverlay();
  renderVerses();
}

function clearSelection() {
  state.selectedVerses.clear();
  updateSelectionOverlay();
  if (state.currentVerses.length > 0) renderVerses();
}

function updateSelectionOverlay() {
  const overlay = document.getElementById("selectionOverlay");
  const count = state.selectedVerses.size;
  overlay.classList.toggle("hidden", count === 0);
  if (count > 0) {
    document.getElementById("selectionCountText").textContent = t().selectedCount(count);
  }
}

function selectedVerseObjects() {
  const nums = Array.from(state.selectedVerses).sort((a, b) => a - b);
  return nums.map((n) => state.currentVerses.find((v) => v.verse === n)).filter(Boolean);
}

function formatSelectedText() {
  const list = selectedVerseObjects();
  const book = getBook(state.prefs.bookUsfm);
  const name = bookNameForTranslation(book, state.prefs.translation);
  const nums = list.map((v) => v.verse);
  const spec = nums.length === 1 ? `${nums[0]}` : `${nums[0]}-${nums[nums.length - 1]}`;
  const header = `${name} ${state.prefs.chapter}:${spec} (${state.prefs.translation})`;
  const body = list.map((v) => `[${v.verse}] ${v.text}`).join(" ");
  return `${header}\n${body}`;
}

function toggleBookmarkSelected() {
  const list = selectedVerseObjects();
  if (!list.length) return;
  const book = getBook(state.prefs.bookUsfm);
  const name = bookNameForTranslation(book, state.prefs.translation);
  const allSaved = list.every((v) => isBookmarked(book.usfm, state.prefs.chapter, v.verse, state.prefs.translation));
  if (allSaved) {
    const keys = new Set(list.map((v) => verseKey(book.usfm, state.prefs.chapter, v.verse, state.prefs.translation)));
    state.bookmarks = state.bookmarks.filter((b) => !keys.has(b.id));
    showToast(t().toastUnbookmarked);
  } else {
    const now = Date.now();
    list.forEach((v) => {
      const id = verseKey(book.usfm, state.prefs.chapter, v.verse, state.prefs.translation);
      state.bookmarks = state.bookmarks.filter((b) => b.id !== id);
      state.bookmarks.unshift({
        id,
        usfmBook: book.usfm,
        chapter: state.prefs.chapter,
        verseNumber: v.verse,
        reference: `${name} ${state.prefs.chapter}:${v.verse}`,
        text: v.text,
        translationCode: state.prefs.translation,
        savedAtMillis: now
      });
    });
    showToast(t().toastBookmarked);
  }
  saveBookmarks();
  clearSelection();
  renderSavedVerses();
}

function applyHighlightColor(hexColor) {
  const list = selectedVerseObjects();
  if (!list.length) return;
  const book = getBook(state.prefs.bookUsfm);
  const name = bookNameForTranslation(book, state.prefs.translation);
  const now = Date.now();
  list.forEach((v) => {
    const id = verseKey(book.usfm, state.prefs.chapter, v.verse, state.prefs.translation);
    state.highlights = state.highlights.filter((h) => h.id !== id);
    state.highlights.unshift({
      id,
      usfmBook: book.usfm,
      chapter: state.prefs.chapter,
      verseNumber: v.verse,
      reference: `${name} ${state.prefs.chapter}:${v.verse}`,
      text: v.text,
      translationCode: state.prefs.translation,
      colorCode: hexColor.toUpperCase(),
      updatedAtMillis: now
    });
  });
  saveHighlights();
  showToast(t().toastHighlighted);
  clearSelection();
  renderSavedVerses();
}

function clearHighlightSelected() {
  const list = selectedVerseObjects();
  if (!list.length) return;
  const book = getBook(state.prefs.bookUsfm);
  const keys = new Set(list.map((v) => verseKey(book.usfm, state.prefs.chapter, v.verse, state.prefs.translation)));
  state.highlights = state.highlights.filter((h) => !keys.has(h.id));
  saveHighlights();
  showToast(t().toastHighlightCleared);
  clearSelection();
  renderSavedVerses();
}

async function copyText(text, successMsg) {
  try {
    await navigator.clipboard.writeText(text);
  } catch {
    const ta = document.createElement("textarea");
    ta.value = text;
    ta.style.position = "fixed";
    ta.style.opacity = "0";
    document.body.appendChild(ta);
    ta.select();
    try { document.execCommand("copy"); } catch {}
    ta.remove();
  }
  showToast(successMsg || t().toastCopied);
}

function updateSavedCounts() {
  const b = state.bookmarks.length;
  const h = state.highlights.length;
  const badge = document.getElementById("savedBadgeCount");
  if (badge) badge.textContent = String(b + h);
  document.getElementById("statBookmarksCount").textContent = String(b);
  document.getElementById("statHighlightsCount").textContent = String(h);
}

function renderSavedVerses() {
  const list = document.getElementById("savedVersesList");
  list.innerHTML = "";
  const combined = [
    ...state.bookmarks.map((b) => ({ kind: "bookmark", item: b })),
    ...state.highlights.map((h) => ({ kind: "highlight", item: h }))
  ];
  if (combined.length === 0) {
    list.appendChild(el("div", "loading-box", t().emptySaved));
    return;
  }
  combined.forEach(({ kind, item }) => {
    const card = el("div", "saved-item");
    if (kind === "highlight") {
      card.style.borderLeft = `5px solid ${item.colorCode}`;
    }
    const refRow = el("div", "saved-item-ref");
    refRow.appendChild(el("span", "", `${kind === "bookmark" ? "★ " : ""}${item.reference} (${item.translationCode})`));
    const tag = el("span", "badge", kind === "bookmark" ? t().bookmark : item.colorCode);
    refRow.appendChild(tag);
    card.appendChild(refRow);
    card.appendChild(el("div", "saved-item-text", item.text));
    card.addEventListener("click", () => {
      state.prefs.bookUsfm = item.usfmBook;
      state.prefs.chapter = item.chapter;
      if (TRANSLATIONS.some((tr) => tr.code === item.translationCode)) {
        state.prefs.translation = item.translationCode;
        document.getElementById("translationSelect").value = item.translationCode;
      }
      savePrefs();
      setBibleSubView("read");
      loadChapter();
    });
    list.appendChild(card);
  });
}

function setBibleSubView(mode) {
  state.bibleView = mode;
  const isRead = mode === "read";
  document.getElementById("bibleReadContainer").classList.toggle("hidden", !isRead);
  document.getElementById("bibleSavedContainer").classList.toggle("hidden", isRead);
  document.getElementById("bibleReadViewBtn").classList.toggle("primary", isRead);
  document.getElementById("bibleSavedViewBtn").classList.toggle("primary", !isRead);
  if (!isRead) renderSavedVerses();
}

function stepChapter(delta) {
  const book = getBook(state.prefs.bookUsfm);
  let idx = BOOKS.findIndex((b) => b.usfm === book.usfm);
  let ch = state.prefs.chapter + delta;
  if (ch < 1) {
    if (idx > 0) {
      idx -= 1;
      ch = BOOKS[idx].chapters;
    } else ch = 1;
  } else if (ch > book.chapters) {
    if (idx < BOOKS.length - 1) {
      idx += 1;
      ch = 1;
    } else ch = book.chapters;
  }
  state.prefs.bookUsfm = BOOKS[idx].usfm;
  state.prefs.chapter = ch;
  savePrefs();
  loadChapter();
}

// --- BOOK PICKER MODAL ---
function openBookPicker() {
  state.pickerSelectedBook = null;
  document.getElementById("bookPickerModal").classList.remove("hidden");
  renderBookPicker();
}

function renderBookPicker() {
  const body = document.getElementById("bookPickerBody");
  body.innerHTML = "";
  const backBtn = document.getElementById("pickerBackToBooksBtn");
  const otBtn = document.getElementById("pickerOtBtn");
  const ntBtn = document.getElementById("pickerNtBtn");

  if (state.pickerSelectedBook) {
    backBtn.classList.remove("hidden");
    otBtn.classList.add("hidden");
    ntBtn.classList.add("hidden");
    const grid = el("div", "chapter-grid");
    for (let c = 1; c <= state.pickerSelectedBook.chapters; c++) {
      const btn = el("button", "ch-tile", String(c));
      btn.type = "button";
      if (state.pickerSelectedBook.usfm === state.prefs.bookUsfm && c === state.prefs.chapter) {
        btn.classList.add("active");
      }
      btn.addEventListener("click", () => {
        state.prefs.bookUsfm = state.pickerSelectedBook.usfm;
        state.prefs.chapter = c;
        savePrefs();
        document.getElementById("bookPickerModal").classList.add("hidden");
        setBibleSubView("read");
        loadChapter();
      });
      grid.appendChild(btn);
    }
    body.appendChild(grid);
  } else {
    backBtn.classList.add("hidden");
    otBtn.classList.remove("hidden");
    ntBtn.classList.remove("hidden");
    otBtn.classList.toggle("primary", state.pickerTestament === "OT");
    ntBtn.classList.toggle("primary", state.pickerTestament === "NT");
    const grid = el("div", "book-grid");
    BOOKS.filter((b) => (state.pickerTestament === "OT" ? b.ot : !b.ot)).forEach((book) => {
      const btn = el("button", "book-tile", bookNameForTranslation(book, state.prefs.translation));
      btn.type = "button";
      if (book.usfm === state.prefs.bookUsfm) btn.classList.add("active");
      btn.addEventListener("click", () => {
        if (book.chapters === 1) {
          state.prefs.bookUsfm = book.usfm;
          state.prefs.chapter = 1;
          savePrefs();
          document.getElementById("bookPickerModal").classList.add("hidden");
          setBibleSubView("read");
          loadChapter();
        } else {
          state.pickerSelectedBook = book;
          renderBookPicker();
        }
      });
      grid.appendChild(btn);
    });
    body.appendChild(grid);
  }
}

// --- CANVAS HSV COLOR WHEEL ---
function hsvToHex(h, s, v) {
  const f = (n) => {
    const k = (n + h / 60) % 6;
    const c = v - v * s * Math.max(Math.min(k, 4 - k, 1), 0);
    return Math.round(255 * c).toString(16).padStart(2, "0");
  };
  return `#${f(5)}${f(3)}${f(1)}`.toUpperCase();
}

function drawColorWheel() {
  const canvas = document.getElementById("colorWheelCanvas");
  const ctx = canvas.getContext("2d");
  const size = canvas.width;
  const radius = size / 2;
  const img = ctx.createImageData(size, size);
  const data = img.data;
  const v = state.wheelVal;

  for (let y = 0; y < size; y++) {
    for (let x = 0; x < size; x++) {
      const dx = x - radius;
      const dy = y - radius;
      const dist = Math.sqrt(dx * dx + dy * dy);
      const idx = (y * size + x) * 4;
      if (dist <= radius) {
        const sat = Math.min(dist / radius, 1);
        let hue = (Math.atan2(dy, dx) * 180) / Math.PI;
        if (hue < 0) hue += 360;
        const k = (n) => {
          const m = (n + hue / 60) % 6;
          return v - v * sat * Math.max(Math.min(m, 4 - m, 1), 0);
        };
        data[idx] = Math.round(k(5) * 255);
        data[idx + 1] = Math.round(k(3) * 255);
        data[idx + 2] = Math.round(k(1) * 255);
        data[idx + 3] = 255;
      } else {
        data[idx + 3] = 0;
      }
    }
  }
  ctx.putImageData(img, 0, 0);

  // Selector ring
  const rad = (state.wheelHue * Math.PI) / 180;
  const sx = radius + Math.cos(rad) * state.wheelSat * (radius - 4);
  const sy = radius + Math.sin(rad) * state.wheelSat * (radius - 4);
  ctx.beginPath();
  ctx.arc(sx, sy, 9, 0, Math.PI * 2);
  ctx.lineWidth = 3;
  ctx.strokeStyle = "#FFFFFF";
  ctx.stroke();
  ctx.beginPath();
  ctx.arc(sx, sy, 10.5, 0, Math.PI * 2);
  ctx.lineWidth = 1.5;
  ctx.strokeStyle = "rgba(0,0,0,0.45)";
  ctx.stroke();

  const hex = hsvToHex(state.wheelHue, state.wheelSat, state.wheelVal);
  document.getElementById("wheelPreviewSwatch").style.background = hex;
  document.getElementById("wheelHexLabel").textContent = hex;
  const preview = document.getElementById("wheelPreviewText");
  preview.style.background = hexToSoftRgba(hex, 0.32);
  preview.style.padding = "2px 6px";
  preview.style.borderRadius = "6px";
}

function handleWheelPointer(e) {
  const canvas = document.getElementById("colorWheelCanvas");
  const rect = canvas.getBoundingClientRect();
  const clientX = e.touches ? e.touches[0].clientX : e.clientX;
  const clientY = e.touches ? e.touches[0].clientY : e.clientY;
  const x = ((clientX - rect.left) / rect.width) * canvas.width;
  const y = ((clientY - rect.top) / rect.height) * canvas.height;
  const r = canvas.width / 2;
  const dx = x - r;
  const dy = y - r;
  const dist = Math.min(Math.sqrt(dx * dx + dy * dy), r);
  let hue = (Math.atan2(dy, dx) * 180) / Math.PI;
  if (hue < 0) hue += 360;
  state.wheelHue = hue;
  state.wheelSat = dist / r;
  drawColorWheel();
}

// --- PEDOMAN (Asia/Kuching UTC+8) ---
function kuchingDate(offsetDays = 0) {
  const nowUtc = Date.now() + offsetDays * 86400000;
  const shifted = new Date(nowUtc + 8 * 3600000);
  return shifted;
}

function updatePedomanView() {
  const dt = kuchingDate(state.pedomanOffsetDays);
  const y = dt.getUTCFullYear();
  const m = String(dt.getUTCMonth() + 1).padStart(2, "0");
  const d = String(dt.getUTCDate()).padStart(2, "0");
  const formatted = `${d}/${m}/${y}`;
  const label = state.pedomanOffsetDays === 0 ? `${t().today} • ${formatted}` : formatted;
  document.getElementById("pedomanDateLabel").textContent = label;
  document.getElementById("pedomanCardTitle").textContent = `Pedoman Harian (${formatted})`;
  document.getElementById("pedomanBodyText").style.fontSize = `${state.prefs.pedomanFontSize}px`;
  document.getElementById("pedomanSourceLink").href = `https://pedomanharian.org/?date=${y}-${m}-${d}`;
}

// --- FIRESTORE REST READER (zero build step, works anywhere including iOS Safari) ---
function firestoreRestBase() {
  return `https://firestore.googleapis.com/v1/projects/${FIREBASE_CONFIG.projectId}/databases/${FIREBASE_CONFIG.databaseId}/documents`;
}

function fsVal(field) {
  if (!field) return null;
  if ("stringValue" in field) return field.stringValue;
  if ("integerValue" in field) return Number(field.integerValue);
  if ("doubleValue" in field) return Number(field.doubleValue);
  if ("booleanValue" in field) return Boolean(field.booleanValue);
  if ("timestampValue" in field) return field.timestampValue;
  return null;
}

function docIdFromName(name) {
  const parts = String(name || "").split("/");
  return parts[parts.length - 1] || "";
}

async function fetchDiscussionsFromFirestore() {
  state.discussionsError = null;
  renderDiscussions();
  try {
    const url = `${firestoreRestBase()}/discussions?pageSize=40`;
    const res = await fetch(url);
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    const data = await res.json();
    const docs = Array.isArray(data.documents) ? data.documents : [];
    state.discussions = docs
      .map((doc) => {
        const f = doc.fields || {};
        return {
          id: docIdFromName(doc.name),
          title: fsVal(f.title) || "",
          content: fsVal(f.content) || "",
          authorName: fsVal(f.authorName) || "Ahli",
          likesCount: fsVal(f.likesCount) || 0,
          published: fsVal(f.published) !== false,
          createdAt: fsVal(f.createdAt) || ""
        };
      })
      .filter((d) => d.published && d.title)
      .sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt)));
    state.discussionsLoaded = true;
  } catch (err) {
    state.discussionsError = String(err.message || err);
    state.discussionsLoaded = true;
  }
  renderDiscussions();
}

function renderDiscussions() {
  const container = document.getElementById("discussionsList");
  const d = t();
  container.innerHTML = "";
  if (!state.discussionsLoaded) {
    container.appendChild(el("div", "loading-box", d.discLoading));
    return;
  }
  if (state.discussionsError) {
    const box = el("div", "notice-card");
    box.appendChild(el("p", "", d.discError));
    const retry = el("button", "pill-btn primary", "Cuba Lagi");
    retry.type = "button";
    retry.addEventListener("click", () => {
      state.discussionsLoaded = false;
      fetchDiscussionsFromFirestore();
    });
    box.appendChild(retry);
    container.appendChild(box);
    return;
  }
  const q = state.discussionSearch.trim().toLowerCase();
  const list = q
    ? state.discussions.filter((p) => p.title.toLowerCase().includes(q) || p.content.toLowerCase().includes(q) || p.authorName.toLowerCase().includes(q))
    : state.discussions;

  if (list.length === 0) {
    container.appendChild(el("div", "loading-box", d.discEmpty));
    return;
  }
  list.forEach((post) => {
    const card = el("div", "card discussion-card");
    const meta = el("div", "discussion-meta");
    meta.appendChild(el("strong", "", post.authorName));
    meta.appendChild(el("span", "", formatIsoDate(post.createdAt)));
    card.appendChild(meta);
    card.appendChild(el("h3", "discussion-title", post.title));
    if (post.content) card.appendChild(el("p", "discussion-body", post.content));
    const footer = el("div", "discussion-footer");
    footer.appendChild(el("span", "", d.discLikes(post.likesCount)));
    card.appendChild(footer);
    card.addEventListener("click", () => openDiscussionDetail(post));
    container.appendChild(card);
  });
}

async function openDiscussionDetail(post) {
  const modal = document.getElementById("discussionModal");
  const body = document.getElementById("discussionModalBody");
  document.getElementById("discussionModalTitle").textContent = post.title;
  body.innerHTML = "";
  const meta = el("div", "discussion-meta");
  meta.appendChild(el("strong", "", post.authorName));
  meta.appendChild(el("span", "", formatIsoDate(post.createdAt)));
  body.appendChild(meta);
  const content = el("p", "", post.content);
  content.style.whiteSpace = "pre-wrap";
  content.style.marginTop = "8px";
  body.appendChild(content);

  const repliesBox = el("div", "", "");
  repliesBox.appendChild(el("div", "loading-box", t().discRepliesLoading));
  body.appendChild(repliesBox);
  modal.classList.remove("hidden");

  try {
    const res = await fetch(`${firestoreRestBase()}/discussions/${encodeURIComponent(post.id)}/replies?pageSize=60`);
    const data = await res.json();
    const docs = Array.isArray(data.documents) ? data.documents : [];
    const replies = docs
      .map((doc) => {
        const f = doc.fields || {};
        return {
          id: docIdFromName(doc.name),
          authorName: fsVal(f.authorName) || "Ahli",
          text: fsVal(f.text) || "",
          parentReplyId: fsVal(f.parentReplyId),
          createdAt: fsVal(f.createdAt) || ""
        };
      })
      .sort((a, b) => String(a.createdAt).localeCompare(String(b.createdAt)));

    repliesBox.innerHTML = "";
    if (replies.length === 0) {
      repliesBox.appendChild(el("div", "loading-box", t().discNoReplies));
    } else {
      replies.forEach((r) => {
        const rc = el("div", r.parentReplyId ? "reply-card nested" : "reply-card");
        const rm = el("div", "reply-meta");
        rm.appendChild(el("strong", "", r.authorName));
        rm.appendChild(el("span", "", formatIsoDate(r.createdAt)));
        rc.appendChild(rm);
        rc.appendChild(el("p", "reply-text", r.text));
        repliesBox.appendChild(rc);
      });
    }
  } catch {
    repliesBox.innerHTML = "";
    repliesBox.appendChild(el("div", "loading-box", t().discNoReplies));
  }
}

async function fetchCustomTranslationsCatalog() {
  try {
    const res = await fetch(`${firestoreRestBase()}/bible_translations?pageSize=40`);
    if (!res.ok) return;
    const data = await res.json();
    const docs = Array.isArray(data.documents) ? data.documents : [];
    state.customTranslations = docs.map((doc) => {
      const f = doc.fields || {};
      return {
        code: fsVal(f.code) || docIdFromName(doc.name),
        displayName: fsVal(f.displayName) || "",
        languageLabel: fsVal(f.languageLabel) || "",
        fileFormat: fsVal(f.fileFormat) || "",
        bookCount: fsVal(f.bookCount) || 0,
        chapterCount: fsVal(f.chapterCount) || 0
      };
    });
    renderCustomTranslations();
  } catch {}
}

function renderCustomTranslations() {
  const list = document.getElementById("customTranslationsList");
  list.innerHTML = "";
  if (!state.customTranslations.length) {
    list.appendChild(el("div", "loading-box", t().cloudCatalogEmpty));
    return;
  }
  state.customTranslations.forEach((item) => {
    const row = el("div", "saved-item");
    const top = el("div", "saved-item-ref");
    top.appendChild(el("span", "", `${item.displayName} (${item.code})`));
    top.appendChild(el("span", "badge", item.fileFormat));
    row.appendChild(top);
    row.appendChild(el("div", "saved-item-text", `${item.languageLabel} • ${item.bookCount} kitab • ${item.chapterCount} bab`));
    list.appendChild(row);
  });
}

function formatIsoDate(iso) {
  if (!iso) return "";
  const dt = new Date(iso);
  if (Number.isNaN(dt.getTime())) return "";
  return dt.toLocaleDateString(state.prefs.lang === "en" ? "en-MY" : "ms-MY", {
    day: "numeric",
    month: "short",
    year: "numeric"
  });
}

// --- ACCOUNT / PWA INSTALL / BACKUP ---
function shareableUrl() {
  if (window.location.protocol === "file:") {
    return "https://gen-lang-client-0590271092.web.app";
  }
  return window.location.href.split("#")[0];
}

function updateShareUrl() {
  document.getElementById("currentWebUrlText").textContent = shareableUrl();
}

function isStandaloneMode() {
  return window.matchMedia("(display-mode: standalone)").matches || window.navigator.standalone === true;
}

function updateInstallNote() {
  const note = document.getElementById("installStatusNote");
  const headerBtn = document.getElementById("headerInstallBtn");
  if (isStandaloneMode()) {
    note.textContent = t().installInstalled;
    headerBtn.classList.add("hidden");
  } else if (state.deferredInstallPrompt) {
    note.textContent = t().installReady;
    headerBtn.classList.remove("hidden");
  } else {
    note.textContent = t().installManual;
    headerBtn.classList.add("hidden");
  }
}

async function triggerInstall() {
  if (state.deferredInstallPrompt) {
    state.deferredInstallPrompt.prompt();
    try { await state.deferredInstallPrompt.userChoice; } catch {}
    state.deferredInstallPrompt = null;
    updateInstallNote();
  } else {
    document.getElementById("iosGuideModal").classList.remove("hidden");
  }
}

function exportBackupJson() {
  const payload = {
    app: "ALKITAB by raxx",
    exportedAt: new Date().toISOString(),
    bookmarks: state.bookmarks,
    highlights: state.highlights
  };
  const blob = new Blob([JSON.stringify(payload, null, 2)], { type: "application/json" });
  const a = document.createElement("a");
  a.href = URL.createObjectURL(blob);
  a.download = `alkitab-backup-${new Date().toISOString().slice(0, 10)}.json`;
  a.click();
  setTimeout(() => URL.revokeObjectURL(a.href), 2000);
  showToast(t().toastExported);
}

function importBackupJson(file) {
  const reader = new FileReader();
  reader.onload = () => {
    try {
      const parsed = JSON.parse(String(reader.result || "{}"));
      const bms = Array.isArray(parsed.bookmarks) ? parsed.bookmarks : [];
      const hls = Array.isArray(parsed.highlights) ? parsed.highlights : [];
      const bmMap = new Map(state.bookmarks.map((b) => [b.id, b]));
      bms.forEach((b) => { if (b && b.id) bmMap.set(b.id, b); });
      const hlMap = new Map(state.highlights.map((h) => [h.id, h]));
      hls.forEach((h) => { if (h && h.id) hlMap.set(h.id, h); });
      state.bookmarks = Array.from(bmMap.values());
      state.highlights = Array.from(hlMap.values());
      saveBookmarks();
      saveHighlights();
      renderVerses();
      renderSavedVerses();
      showToast(t().toastImported(bms.length, hls.length));
    } catch {
      showToast(t().toastImportError);
    }
  };
  reader.readAsText(file);
}

// --- EVENT WIRING ---
function wireEvents() {
  document.querySelectorAll(".nav-item").forEach((btn) => {
    btn.addEventListener("click", () => switchTab(btn.dataset.tab));
  });

  document.getElementById("themeToggleBtn").addEventListener("click", () => {
    const order = ["auto", "light", "dark"];
    state.prefs.theme = order[(order.indexOf(state.prefs.theme) + 1) % order.length];
    savePrefs();
    applyTheme();
  });

  document.querySelectorAll("[data-theme-opt]").forEach((btn) => {
    btn.addEventListener("click", () => {
      state.prefs.theme = btn.dataset.themeOpt;
      savePrefs();
      applyTheme();
    });
  });

  document.getElementById("langMsBtn").addEventListener("click", () => {
    state.prefs.lang = "ms";
    savePrefs();
    applyLanguage();
    updateBibleHeader();
  });

  document.getElementById("langEnBtn").addEventListener("click", () => {
    state.prefs.lang = "en";
    savePrefs();
    applyLanguage();
    updateBibleHeader();
  });

  // Bible controls
  document.getElementById("bookPickerBtn").addEventListener("click", openBookPicker);
  document.getElementById("closeBookPickerBtn").addEventListener("click", () => {
    document.getElementById("bookPickerModal").classList.add("hidden");
  });
  document.getElementById("pickerOtBtn").addEventListener("click", () => {
    state.pickerTestament = "OT";
    renderBookPicker();
  });
  document.getElementById("pickerNtBtn").addEventListener("click", () => {
    state.pickerTestament = "NT";
    renderBookPicker();
  });
  document.getElementById("pickerBackToBooksBtn").addEventListener("click", () => {
    state.pickerSelectedBook = null;
    renderBookPicker();
  });

  document.getElementById("searchToggleBtn").addEventListener("click", () => {
    const row = document.getElementById("chapterSearchRow");
    row.classList.toggle("hidden");
    if (!row.classList.contains("hidden")) document.getElementById("chapterSearchInput").focus();
  });
  document.getElementById("chapterSearchInput").addEventListener("input", (e) => {
    state.searchQuery = e.target.value;
    renderVerses();
  });
  document.getElementById("clearSearchBtn").addEventListener("click", () => {
    state.searchQuery = "";
    document.getElementById("chapterSearchInput").value = "";
    document.getElementById("chapterSearchRow").classList.add("hidden");
    renderVerses();
  });

  document.getElementById("fontSmallerBtn").addEventListener("click", () => {
    state.prefs.fontSize = Math.max(13, state.prefs.fontSize - 1);
    savePrefs();
    renderVerses();
  });
  document.getElementById("fontLargerBtn").addEventListener("click", () => {
    state.prefs.fontSize = Math.min(28, state.prefs.fontSize + 1);
    savePrefs();
    renderVerses();
  });
  document.getElementById("fontBoldBtn").addEventListener("click", () => {
    state.prefs.fontBold = !state.prefs.fontBold;
    savePrefs();
    updateBibleHeader();
    renderVerses();
  });

  document.getElementById("translationSelect").addEventListener("change", (e) => {
    state.prefs.translation = e.target.value;
    savePrefs();
    loadChapter();
  });

  document.getElementById("bibleReadViewBtn").addEventListener("click", () => setBibleSubView("read"));
  document.getElementById("bibleSavedViewBtn").addEventListener("click", () => setBibleSubView("saved"));
  document.getElementById("prevChapterBtn").addEventListener("click", () => stepChapter(-1));
  document.getElementById("nextChapterBtn").addEventListener("click", () => stepChapter(1));

  // Selection overlay
  document.getElementById("deselectAllBtn").addEventListener("click", clearSelection);
  document.getElementById("selBookmarkBtn").addEventListener("click", toggleBookmarkSelected);
  document.getElementById("selClearColorBtn").addEventListener("click", clearHighlightSelected);
  document.getElementById("selCopyBtn").addEventListener("click", () => {
    copyText(formatSelectedText(), t().toastCopied);
    clearSelection();
  });
  document.getElementById("selShareBtn").addEventListener("click", async () => {
    const txt = formatSelectedText();
    if (navigator.share) {
      try { await navigator.share({ text: txt }); } catch {}
    } else {
      await copyText(txt, t().toastCopied);
    }
    clearSelection();
  });
  document.getElementById("selColorWheelBtn").addEventListener("click", () => {
    document.getElementById("colorWheelModal").classList.remove("hidden");
    drawColorWheel();
  });

  // Color wheel modal
  const canvas = document.getElementById("colorWheelCanvas");
  let dragging = false;
  canvas.addEventListener("pointerdown", (e) => { dragging = true; handleWheelPointer(e); });
  window.addEventListener("pointermove", (e) => { if (dragging) handleWheelPointer(e); });
  window.addEventListener("pointerup", () => { dragging = false; });
  document.getElementById("wheelBrightness").addEventListener("input", (e) => {
    state.wheelVal = Number(e.target.value) / 100;
    drawColorWheel();
  });
  const closeWheel = () => document.getElementById("colorWheelModal").classList.add("hidden");
  document.getElementById("closeColorWheelBtn").addEventListener("click", closeWheel);
  document.getElementById("cancelColorWheelBtn").addEventListener("click", closeWheel);
  document.getElementById("applyColorWheelBtn").addEventListener("click", () => {
    const hex = hsvToHex(state.wheelHue, state.wheelSat, state.wheelVal);
    closeWheel();
    applyHighlightColor(hex);
  });

  // Pedoman
  document.getElementById("pedomanPrevBtn").addEventListener("click", () => {
    state.pedomanOffsetDays -= 1;
    updatePedomanView();
  });
  document.getElementById("pedomanNextBtn").addEventListener("click", () => {
    state.pedomanOffsetDays += 1;
    updatePedomanView();
  });
  document.getElementById("pedomanTodayBtn").addEventListener("click", () => {
    state.pedomanOffsetDays = 0;
    updatePedomanView();
  });
  document.getElementById("pedomanSmallerBtn").addEventListener("click", () => {
    state.prefs.pedomanFontSize = Math.max(13, state.prefs.pedomanFontSize - 1);
    savePrefs();
    updatePedomanView();
  });
  document.getElementById("pedomanLargerBtn").addEventListener("click", () => {
    state.prefs.pedomanFontSize = Math.min(26, state.prefs.pedomanFontSize + 1);
    savePrefs();
    updatePedomanView();
  });

  // Discussions
  document.getElementById("discussionSearchInput").addEventListener("input", (e) => {
    state.discussionSearch = e.target.value;
    renderDiscussions();
  });
  document.getElementById("closeDiscussionModalBtn").addEventListener("click", () => {
    document.getElementById("discussionModal").classList.add("hidden");
  });

  // Account / Install / Backup
  document.getElementById("headerInstallBtn").addEventListener("click", triggerInstall);
  document.getElementById("installAppBtn").addEventListener("click", triggerInstall);
  document.getElementById("iosGuideBtn").addEventListener("click", () => {
    document.getElementById("iosGuideModal").classList.remove("hidden");
  });
  document.getElementById("closeIosGuideBtn").addEventListener("click", () => {
    document.getElementById("iosGuideModal").classList.add("hidden");
  });
  document.getElementById("doneIosGuideBtn").addEventListener("click", () => {
    document.getElementById("iosGuideModal").classList.add("hidden");
  });
  document.getElementById("copyWebUrlBtn").addEventListener("click", () => {
    copyText(shareableUrl(), t().toastLinkCopied);
  });
  document.getElementById("shareWebUrlBtn").addEventListener("click", async () => {
    const url = shareableUrl();
    if (navigator.share) {
      try { await navigator.share({ title: "ALKITAB by raxx", url }); } catch {}
    } else {
      await copyText(url, t().toastLinkCopied);
    }
  });
  document.getElementById("exportBackupBtn").addEventListener("click", exportBackupJson);
  document.getElementById("importBackupBtn").addEventListener("click", () => {
    document.getElementById("importBackupInput").click();
  });
  document.getElementById("importBackupInput").addEventListener("change", (e) => {
    const file = e.target.files && e.target.files[0];
    if (file) importBackupJson(file);
    e.target.value = "";
  });

  // Close modals when clicking backdrop
  document.querySelectorAll(".modal-backdrop").forEach((bd) => {
    bd.addEventListener("click", (e) => {
      if (e.target === bd) bd.classList.add("hidden");
    });
  });

  // PWA install event
  window.addEventListener("beforeinstallprompt", (e) => {
    e.preventDefault();
    state.deferredInstallPrompt = e;
    updateInstallNote();
  });
  window.addEventListener("appinstalled", () => {
    state.deferredInstallPrompt = null;
    updateInstallNote();
  });
}

function registerServiceWorker() {
  if ("serviceWorker" in navigator && (location.protocol === "https:" || location.hostname === "localhost" || location.hostname === "127.0.0.1")) {
    navigator.serviceWorker.register("./sw.js").catch(() => {});
  }
}

function init() {
  populateTranslations();
  applyTheme();
  wireEvents();
  applyLanguage();
  updateShareUrl();
  updateSavedCounts();
  loadChapter();
  fetchCustomTranslationsCatalog();
  registerServiceWorker();
}

init();
