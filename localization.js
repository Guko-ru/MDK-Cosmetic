"use strict";

(() => {
  const defaultLocale = "en-US";
  const sourceLocale = "ru-RU";
  const preference = "mdk-wiki-language";
  const languages = new Map([
    ["en-US", "English"],
    ["ru-RU", "Русский"],
    ["ar-SA", "العربية"],
    ["bn-BD", "বাংলা"],
    ["es-ES", "Español (España)"],
    ["es-MX", "Español (México)"],
    ["hi-IN", "हिन्दी"],
    ["id-ID", "Bahasa Indonesia"],
    ["it-IT", "Italiano"],
    ["ja-JP", "日本語"],
    ["pt-BR", "Português (Brasil)"],
    ["zh-CN", "简体中文"],
    ["zh-TW", "繁體中文"]
  ]);
  const normalizedLocales = new Map([...languages.keys()].map(locale => [locale.toLowerCase(), locale]));
  const defaultVariants = new Map([...languages.keys()].reverse().map(locale => [locale.split("-")[0], locale]));
  const url = new URL(location.href);
  const dictionaries = {...window.MDK_UI_LOCALES, ...window.MDK_UI_DEFAULTS};

  function matchLocale(value) {
    if (!value) return null;
    const tag = value.trim().replaceAll("_", "-").toLowerCase();
    const exact = normalizedLocales.get(tag);
    if (exact) return exact;
    const [language, ...qualifiers] = tag.split("-");
    if (language === "zh") {
      if (qualifiers.includes("hant")) return "zh-TW";
      if (qualifiers.includes("hans")) return "zh-CN";
      if (qualifiers.some(region => ["tw", "hk", "mo"].includes(region))) return "zh-TW";
    }
    if (language === "es" && qualifiers.some(region =>
      ["419", "mx", "ar", "bo", "cl", "co", "cr", "cu", "do", "ec", "gt", "hn", "ni", "pa", "pe", "pr", "py",
        "sv", "us", "uy", "ve"].includes(region))) return "es-MX";
    return defaultVariants.get(language) || null;
  }

  function storedLocale() {
    try {
      return localStorage.getItem(preference);
    } catch {
      return null;
    }
  }

  const requestedLocale = matchLocale(url.searchParams.get("lang")) || matchLocale(storedLocale()) ||
    (navigator.languages || []).map(matchLocale).find(Boolean) || matchLocale(navigator.language) || defaultLocale;
  const picker = document.querySelector("#language");
  const status = document.querySelector("#language-status");
  const loading = document.querySelector("#wiki-loading");

  function translate(locale, key, values = {}) {
    const dictionary = dictionaries[locale] || (locale === "es-MX" ? dictionaries["es-ES"] : null);
    const template = dictionary?.[key] ?? dictionaries[defaultLocale][key];
    return template.replace(/\{(\w+)\}/g, (slot, name) => values[name] ?? slot);
  }

  function setLanguage(code) {
    const t = (key, values) => translate(code, key, values);
    window.MDK_LOCALE = {code, t};
    document.documentElement.lang = code;
    document.documentElement.dir = code === "ar-SA" ? "rtl" : "ltr";
    document.title = t("heroTitle");
    document.querySelector('meta[name="description"]').content = t("heroIntro");
    document.querySelector(".skip").textContent = t("skip");
    document.querySelector(".brand").setAttribute("aria-label", t("brand"));
    document.querySelector("#brand-label").textContent = t("wiki");
    document.querySelector("#language-label").textContent = t("language");
    document.querySelector("#sections").setAttribute("aria-label", t("nav"));
    document.querySelector("#search-label").textContent = t("search");
    document.querySelector("#search").placeholder = t("searchHint");
    loading.textContent = t("loading");
    picker.value = code;
  }

  function loadScript(path) {
    return new Promise((resolve, reject) => {
      const script = document.createElement("script");
      script.src = path;
      script.onload = resolve;
      script.onerror = () => reject(new Error("Could not load " + path));
      document.head.append(script);
    });
  }

  async function loadCatalog() {
    for (const locale of new Set([requestedLocale, defaultLocale, sourceLocale])) {
      try {
        await loadScript(locale === sourceLocale ? "catalog.js?v=editorial-1" : `locales/${locale}/catalog.js?v=editorial-1`);
        if (window.MDK_WIKI?.entries?.length) return locale;
      } catch {
        // Continue through the existing catalogs if the requested file could not be loaded.
      }
    }
    throw new Error("No wiki catalog is available");
  }

  for (const [locale, name] of languages) {
    const option = new Option(name, locale);
    option.lang = locale;
    picker.append(option);
  }
  picker.addEventListener("change", () => {
    const selected = picker.value;
    if (!languages.has(selected)) return;
    try {
      localStorage.setItem(preference, selected);
    } catch {
      // The URL also stores the selection when storage is disabled.
    }
    const destination = new URL(location.href);
    destination.searchParams.set("lang", selected);
    location.assign(destination.href);
  });
  picker.closest("label").hidden = false;
  setLanguage(requestedLocale);

  async function start() {
    const locale = await loadCatalog();
    if (locale !== requestedLocale) {
      setLanguage(locale);
      status.textContent = translate(requestedLocale, "fallback", {language: languages.get(locale)});
      status.lang = requestedLocale;
      status.dir = requestedLocale === "ar-SA" ? "rtl" : "ltr";
      status.hidden = false;
    }
    await Promise.all([loadScript("helpers.js?v=locales-1"), loadScript("structures.js?v=locales-1")]);
    await loadScript("wiki.js?v=locales-1");
  }

  start().catch(error => {
    loading.textContent = translate(window.MDK_LOCALE.code, "unavailable");
    console.error(error);
  });
})();
