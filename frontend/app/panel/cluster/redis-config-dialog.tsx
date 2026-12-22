"use client";

import type { ClusterConfigResponse } from "@/lib/types";
import { useCallback, useEffect, useState } from "react";
import { toast } from "sonner";
import { $ } from "@/lib/i18n";
import { sendGetRequest, sendPostRequest, toastError } from "@/lib/api";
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
import { googleSansCode } from "@/lib/fonts";
import { cn } from "@/lib/utils";

export function RedisConfigDialog({
  open,
  onOpenChange,
  onSaved
}: {
  open: boolean
  onOpenChange: (open: boolean) => void
  onSaved?: () => void
}) {
  const [enabled, setEnabled] = useState(false);
  const [host, setHost] = useState("127.0.0.1");
  const [port, setPort] = useState("6379");
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [passwordSet, setPasswordSet] = useState(false);
  const [database, setDatabase] = useState("0");
  const [prefix, setPrefix] = useState("opanel:cluster");
  const [ssl, setSsl] = useState(false);
  const [saving, setSaving] = useState(false);

  const fetchConfig = useCallback(async () => {
    try {
      const res = await sendGetRequest<ClusterConfigResponse>("/api/cluster/config");
      setEnabled(res.enabled);
      setHost(res.host ?? "");
      setPort(String(res.port ?? 6379));
      setUsername(res.username ?? "");
      setPassword("");
      setPasswordSet(Boolean(res.passwordSet));
      setDatabase(String(res.database ?? 0));
      setPrefix(res.prefix ?? "opanel:cluster");
      setSsl(Boolean(res.ssl));
    } catch (e: any) {
      toastError(e, $("cluster.config.fetch.error"), [
        [401, $("common.error.401")],
        [500, $("common.error.500")]
      ]);
    }
  }, []);

  useEffect(() => {
    if(open) fetchConfig();
  }, [open, fetchConfig]);

  const handleSave = async () => {
    setSaving(true);
    try {
      const body: Record<string, unknown> = {
        enabled,
        host: host.trim(),
        port: Number(port),
        username: username.trim(),
        database: Number(database),
        prefix: prefix.trim(),
        ssl
      };
      if(password.length > 0) body.password = password;

      await sendPostRequest("/api/cluster/config", body);
      toast.success($("cluster.config.save.success"));
      onSaved?.();
      onOpenChange(false);
    } catch (e: any) {
      toastError(e, $("cluster.config.save.error"), [
        [400, $("common.error.400")],
        [401, $("common.error.401")],
        [500, $("common.error.500")]
      ]);
    } finally {
      setSaving(false);
    }
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="sm:max-w-lg">
        <DialogHeader>
          <DialogTitle>{$("cluster.config.title")}</DialogTitle>
          <DialogDescription>{$("cluster.config.description")}</DialogDescription>
        </DialogHeader>

        <div className="flex flex-col gap-3">
          <div className="flex justify-between items-center gap-2">
            <Label>{$("cluster.config.enabled")}</Label>
            <Switch checked={enabled} onCheckedChange={setEnabled}/>
          </div>

          <div className="grid grid-cols-3 gap-2">
            <div className="col-span-2 flex flex-col gap-1.5">
              <Label htmlFor="cluster-redis-host">{$("cluster.config.host")}</Label>
              <Input
                id="cluster-redis-host"
                value={host}
                className="rounded-sm"
                onChange={(e) => setHost(e.target.value)}/>
            </div>
            <div className="flex flex-col gap-1.5">
              <Label htmlFor="cluster-redis-port">{$("cluster.config.port")}</Label>
              <Input
                id="cluster-redis-port"
                value={port}
                inputMode="numeric"
                className={cn("rounded-sm", googleSansCode.className)}
                onChange={(e) => setPort(e.target.value)}/>
            </div>
          </div>

          <div className="grid grid-cols-2 gap-2">
            <div className="flex flex-col gap-1.5">
              <Label htmlFor="cluster-redis-username">{$("cluster.config.username")}</Label>
              <Input
                id="cluster-redis-username"
                value={username}
                className="rounded-sm"
                onChange={(e) => setUsername(e.target.value)}/>
            </div>
            <div className="flex flex-col gap-1.5">
              <Label htmlFor="cluster-redis-password">{$("cluster.config.password")}</Label>
              <Input
                id="cluster-redis-password"
                type="password"
                value={password}
                placeholder={passwordSet ? $("cluster.config.password-keep") : ""}
                className="rounded-sm"
                onChange={(e) => setPassword(e.target.value)}/>
            </div>
          </div>

          <div className="grid grid-cols-2 gap-2">
            <div className="flex flex-col gap-1.5">
              <Label htmlFor="cluster-redis-database">{$("cluster.config.database")}</Label>
              <Input
                id="cluster-redis-database"
                value={database}
                inputMode="numeric"
                className={cn("rounded-sm", googleSansCode.className)}
                onChange={(e) => setDatabase(e.target.value)}/>
            </div>
            <div className="flex flex-col gap-1.5">
              <Label htmlFor="cluster-redis-prefix">{$("cluster.config.prefix")}</Label>
              <Input
                id="cluster-redis-prefix"
                value={prefix}
                className={cn("rounded-sm", googleSansCode.className)}
                onChange={(e) => setPrefix(e.target.value)}/>
            </div>
          </div>

          <div className="flex justify-between items-center gap-2">
            <Label htmlFor="cluster-redis-ssl">{$("cluster.config.ssl")}</Label>
            <Switch id="cluster-redis-ssl" checked={ssl} onCheckedChange={setSsl}/>
          </div>
        </div>

        <DialogFooter>
          <Button variant="outline" onClick={() => onOpenChange(false)}>
            {$("dialog.cancel")}
          </Button>
          <Button disabled={saving} onClick={() => handleSave()}>
            {$("cluster.config.save")}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
