"use client";

import { useEffect, useLayoutEffect } from "react";
import { getSettings } from "@/lib/settings";
import { doAutoUpdateCheck } from "@/lib/update";

const RELOAD_GUARD_KEY = "opanel.reload-guard";
const RELOAD_GUARD_WINDOW_MS = 30_000;
const STALE_BUNDLE_ERROR_PATTERN = /Loading chunk|ChunkLoadError|dynamically imported module|Importing a module script failed|another deployment's payload|Failed to load module script|module script but the server responded with a MIME type/i;

function errorMessageOf(reason: unknown): string {
  if(typeof reason === "string") return reason;
  if(reason instanceof Error) return `${reason.name}: ${reason.message}`;
  try {
    return String(reason);
  } catch {
    return "";
  }
}

function reloadOnceForStaleBundle() {
  try {
    const last = Number(sessionStorage.getItem(RELOAD_GUARD_KEY) ?? "0");
    if(!Number.isNaN(last) && Date.now() - last < RELOAD_GUARD_WINDOW_MS) return;
    sessionStorage.setItem(RELOAD_GUARD_KEY, String(Date.now()));
  } catch {
    return;
  }
  window.location.reload();
}

export function BrowserInit() {
  useLayoutEffect(() => {
    // Noto Sans CJK selects regional glyphs based on the document language.
    document.documentElement.lang = getSettings("system.language");
  }, []);

  useEffect(() => {
    doAutoUpdateCheck();
  }, []);

  useEffect(() => {
    const handleError = (event: ErrorEvent) => {
      const message = event.error ? errorMessageOf(event.error) : (event.message ?? "");
      if(STALE_BUNDLE_ERROR_PATTERN.test(message)) {
        reloadOnceForStaleBundle();
        return;
      }
      // Resource (script/link) load failures do not produce a useful ErrorEvent.message;
      // capture them from the failing element instead so stale chunk references can reload.
      const target = event.target;
      const failedScript = target instanceof HTMLScriptElement && Boolean(target.src);
      const failedPreload = target instanceof HTMLLinkElement && target.rel === "modulepreload" && Boolean(target.href);
      if(failedScript || failedPreload) {
        reloadOnceForStaleBundle();
      }
    };
    const handleRejection = (event: PromiseRejectionEvent) => {
      if(STALE_BUNDLE_ERROR_PATTERN.test(errorMessageOf(event.reason))) {
        reloadOnceForStaleBundle();
      }
    };
    // Capture phase is required for resource (script/link) error events.
    window.addEventListener("error", handleError, true);
    window.addEventListener("unhandledrejection", handleRejection);
    return () => {
      window.removeEventListener("error", handleError, true);
      window.removeEventListener("unhandledrejection", handleRejection);
    };
  }, []);

  return <></>;
}
