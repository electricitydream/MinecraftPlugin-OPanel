"use client";

import type { ClusterSettingsResponse } from "@/lib/types";
import { useCallback, useEffect, useState } from "react";
import { toast } from "sonner";
import { $ } from "@/lib/i18n";
import { sendGetRequest, sendPostRequest, toastError } from "@/lib/api";
import { cn } from "@/lib/utils";
import { googleSansCode } from "@/lib/fonts";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle
} from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Switch } from "@/components/ui/switch";

export function ClusterSettingsDialog({
  open,
  onOpenChange
}: {
  open: boolean
  onOpenChange: (open: boolean) => void
}) {
  const [connected, setConnected] = useState(false);
  const [configured, setConfigured] = useState(false);
  const [mcpEnabled, setMcpEnabled] = useState(false);
  const [applyToHub, setApplyToHub] = useState(true);
  const [maskedToken, setMaskedToken] = useState<string | null>(null);
  const [generatedToken, setGeneratedToken] = useState<string | null>(null);
  const [mapEnabled, setMapEnabled] = useState(false);
  const [saving, setSaving] = useState(false);

  const fetchSettings = useCallback(async () => {
    try {
      const res = await sendGetRequest<ClusterSettingsResponse>("/api/cluster/settings");
      setConnected(Boolean(res.connected));
      setConfigured(Boolean(res.configured));
      setMcpEnabled(Boolean(res.defaults?.mcp?.enabled));
      setApplyToHub(res.defaults?.mcp?.applyToHub !== false);
      setMaskedToken(res.defaults?.mcp?.maskedToken ?? null);
      setMapEnabled(Boolean(res.defaults?.map?.enabled));
    } catch (e: any) {
      toastError(e, $("cluster.settings.fetch.error"), [
        [400, $("cluster.settings.hub-only")],
        [401, $("common.error.401")],
        [500, $("common.error.500")]
      ]);
    }
  }, []);

  useEffect(() => {
    if(!open) return;
    setGeneratedToken(null);
    fetchSettings();
  }, [open, fetchSettings]);

  const save = async (generateToken: boolean) => {
    setSaving(true);
    try {
      const res = await sendPostRequest<{ accessToken?: string }>("/api/cluster/settings", {
        mcp: { enabled: mcpEnabled, generateToken, applyToHub },
        map: { enabled: mapEnabled }
      });
      if(generateToken && res?.accessToken) {
        setGeneratedToken(res.accessToken);
        toast.success($("cluster.settings.mcp.generated"));
      } else {
        toast.success($("cluster.config.save.success"));
        onOpenChange(false);
      }
      fetchSettings();
    } catch (e: any) {
      toastError(e, $("cluster.settings.save.error"), [
        [400, $("common.error.400")],
        [401, $("common.error.401")],
        [409, $("cluster.settings.redis-disconnected")],
        [500, $("common.error.500")],
        [503, $("cluster.settings.write-failed")]
      ]);
    } finally {
      setSaving(false);
    }
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="sm:max-w-lg">
        <DialogHeader>
          <DialogTitle>{$("cluster.settings.title")}</DialogTitle>
          <DialogDescription>{$("cluster.settings.description")}</DialogDescription>
        </DialogHeader>

        <div className="flex flex-col gap-4">
          {!connected && (
            <div className="text-sm text-red-500">{$("cluster.settings.blocked")}</div>
          )}
          {connected && !configured && (
            <div className="text-sm text-muted-foreground">{$("cluster.settings.not-configured")}</div>
          )}

          <div className="flex flex-col gap-2">
            <div className="flex justify-between items-center gap-2">
              <Label>{$("cluster.settings.mcp.enabled")}</Label>
              <Switch checked={mcpEnabled} onCheckedChange={setMcpEnabled}/>
            </div>
            <div className="flex justify-between items-center gap-2">
              <Label htmlFor="cluster-settings-apply-hub">{$("cluster.settings.mcp.apply-hub")}</Label>
              <Switch id="cluster-settings-apply-hub" checked={applyToHub} onCheckedChange={setApplyToHub}/>
            </div>
            <span className="text-xs text-muted-foreground">{$("cluster.settings.mcp.apply-hub-hint")}</span>
            <div className="flex flex-col gap-1.5">
              <Label htmlFor="cluster-settings-token">{$("cluster.settings.mcp.token")}</Label>
              <div className="flex gap-2">
                <Input
                  id="cluster-settings-token"
                  readOnly
                  className={cn("flex-1 rounded-sm", googleSansCode.className)}
                  value={generatedToken ?? maskedToken ?? $("cluster.settings.mcp.token-empty")}/>
                <Button
                  variant="outline"
                  disabled={!connected || saving}
                  onClick={() => save(true)}>
                  {$("cluster.settings.mcp.generate")}
                </Button>
              </div>
              {generatedToken && (
                <span className="text-xs text-amber-600">{$("cluster.settings.mcp.generated")}</span>
              )}
            </div>
          </div>

          <div className="flex flex-col gap-1.5">
            <div className="flex justify-between items-center gap-2">
              <Label htmlFor="cluster-settings-map">{$("cluster.settings.map.enabled")}</Label>
              <Switch id="cluster-settings-map" checked={mapEnabled} onCheckedChange={setMapEnabled}/>
            </div>
            <span className="text-xs text-muted-foreground">{$("cluster.settings.map.hint")}</span>
          </div>
        </div>

        <DialogFooter>
          <Button variant="outline" onClick={() => onOpenChange(false)}>
            {$("dialog.cancel")}
          </Button>
          <Button disabled={!connected || saving} onClick={() => save(false)}>
            {$("cluster.config.save")}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
