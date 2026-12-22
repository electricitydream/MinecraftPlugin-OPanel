import { describe, expect, it } from "vitest";
import { isProtectedPluginFile, isProtectedPluginName } from "./plugin-utils";

describe("isProtectedPluginName", () => {
  it("treats OPanel as protected regardless of case", () => {
    expect(isProtectedPluginName("OPanel")).toBe(true);
    expect(isProtectedPluginName("opanel")).toBe(true);
  });

  it("leaves other plugins manageable", () => {
    expect(isProtectedPluginName("EssentialsX")).toBe(false);
    expect(isProtectedPluginName("Velocity")).toBe(false);
  });
});

describe("isProtectedPluginFile", () => {
  it("matches the OPanel jar in both states", () => {
    expect(isProtectedPluginFile("OPanel.jar")).toBe(true);
    expect(isProtectedPluginFile("opanel-paper-26.1-build-2.3.0-pre4.jar")).toBe(true);
    expect(isProtectedPluginFile("opanel-velocity-4-build-2.3.0-pre4.jar.disabled")).toBe(true);
  });

  it("does not match unrelated jars", () => {
    expect(isProtectedPluginFile("EssentialsX-2.20.jar")).toBe(false);
    expect(isProtectedPluginFile("myopanel-addon.jar")).toBe(false);
  });
});
