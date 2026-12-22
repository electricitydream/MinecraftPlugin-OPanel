"use client";

import { useEffect, useLayoutEffect } from "react";
import { getSettings } from "@/lib/settings";
import { doAutoUpdateCheck } from "@/lib/update";

const RELOAD_GUARD_KEY = "opanel.reload-guard";
const RELOAD_GUARD_WINDOW_MS = 30_000;
const STALE_BUNDLE_ERROR_PATTERN = /Loading chunk|ChunkLoadError|dynamically imported module|Importing a module script failed|another deployment's payload/i;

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
      }
    };
    const handleRejection = (event: PromiseRejectionEvent) => {
      if(STALE_BUNDLE_ERROR_PATTERN.test(errorMessageOf(event.reason))) {
        reloadOnceForStaleBundle();
      }
    };
    window.addEventListener("error", handleError);
    window.addEventListener("unhandledrejection", handleRejection);
    return () => {
      window.removeEventListener("error", handleError);
      window.removeEventListener("unhandledrejection", handleRejection);
    };
  }, []);

  return <></>;
}
