"use client";

import type { ClusterNodeConfigResponse, ClusterOverviewResponse } from "@/lib/types";
import { useCallback, useEffect, useState } from "react";
import { toast } from "sonner";
import { $ } from "@/lib/i18n";
import { sendGetRequest, sendPostRequest, toastError } from "@/lib/api";
import { cn } from "@/lib/utils";
import { googleSansCode } from "@/lib/fonts";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Switch } from "@/components/ui/switch";

export function ClusterNodePanel({
  overview,
  onSaved
}: {
  overview: ClusterOverviewResponse | null
  onSaved?: () => void
}) {
  const [loaded, setLoaded] = useState(false);
  const [enabled, setEnabled] = useState(false);
  const [nodeName, setNodeName] = useState("");
  const [interval, setInterval] = useState("5");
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
      const res = await sendGetRequest<ClusterNodeConfigResponse>("/api/cluster/node-config");
      setEnabled(res.enabled);
      setNodeName(res.node ?? "");
      setInterval(String(res.interval ?? 5));
      setHost(res.host ?? "");
      setPort(String(res.port ?? 6379));
      setUsername(res.username ?? "");
      setPassword("");
      setPasswordSet(Boolean(res.passwordSet));
      setDatabase(String(res.database ?? 0));
      setPrefix(res.prefix ?? "opanel:cluster");
      setSsl(Boolean(res.ssl));
      setLoaded(true);
    } catch (e: any) {
      toastError(e, $("cluster.config.fetch.error"), [
        [401, $("common.error.401")],
        [500, $("common.error.500")]
      ]);
    }
  }, []);

  useEffect(() => {
    fetchConfig();
  }, [fetchConfig]);

  const handleSave = async () => {
    setSaving(true);
    try {
      const body: Record<string, unknown> = {
        enabled,
        node: nodeName.trim(),
        interval: Number(interval),
        host: host.trim(),
        port: Number(port),
        username: username.trim(),
        database: Number(database),
        prefix: prefix.trim(),
        ssl
      };
      if(password.length > 0) body.password = password;

      await sendPostRequest("/api/cluster/node-config", body);
      toast.success($("cluster.config.save.success"));
      setPassword("");
      fetchConfig();
      onSaved?.();
    } catch (e: any) {
      toastError(e, $("cluster.node.name-invalid"), [
        [400, $("cluster.node.name-invalid")],
        [401, $("common.error.401")],
        [500, $("common.error.500")]
      ]);
    } finally {
      setSaving(false);
    }
  };

  const nodeStatus = overview?.node;

  let statusText = $("cluster.node.disabled");
  if(nodeStatus?.enabled) {
    statusText = nodeStatus.connected ? $("cluster.node.connected") : $("cluster.node.disconnected");
  }

  let dotClassName = "bg-muted-foreground/40";
  if(nodeStatus?.enabled) {
    dotClassName = nodeStatus.connected ? "bg-green-500" : "bg-yellow-500";
  }

  return (
    <div className="flex flex-col gap-4">
      <div className="flex flex-wrap items-center gap-2 text-sm">
        <span className={cn("size-2 rounded-full", dotClassName)}/>
        <span>{statusText}</span>
        {nodeStatus?.enabled && !nodeStatus.connected && nodeStatus.error && (
          <span className="text-xs text-red-500">
            {$("cluster.node.error", nodeStatus.error)}
          </span>
        )}
        {nodeStatus?.enabled && nodeStatus.name && (
          <span className={cn("text-xs text-muted-foreground", googleSansCode.className)}>
            {nodeStatus.name} · {nodeStatus.interval}s
          </span>
        )}
      </div>

      <Card className="max-w-xl p-4 rounded-md flex flex-col gap-4 dark:bg-transparent">
        <div className="flex justify-between items-center gap-2">
          <Label>{$("cluster.node.enabled")}</Label>
          <Switch checked={enabled} onCheckedChange={setEnabled}/>
        </div>

        <div className="grid grid-cols-3 gap-2">
          <div className="col-span-2 flex flex-col gap-1.5">
            <Label htmlFor="cluster-node-name">{$("cluster.node.name")}</Label>
            <Input
              id="cluster-node-name"
              value={nodeName}
              placeholder="lobby"
              className="rounded-sm"
              onChange={(e) => setNodeName(e.target.value)}/>
          </div>
          <div className="flex flex-col gap-1.5">
            <Label htmlFor="cluster-node-interval">{$("cluster.node.interval")}</Label>
            <Input
              id="cluster-node-interval"
              value={interval}
              inputMode="numeric"
              className={cn("rounded-sm", googleSansCode.className)}
              onChange={(e) => setInterval(e.target.value)}/>
          </div>
        </div>
        <span className="-mt-2 text-xs text-muted-foreground">{$("cluster.node.name-hint")}</span>

        <div className="grid grid-cols-3 gap-2">
          <div className="col-span-2 flex flex-col gap-1.5">
            <Label htmlFor="cluster-node-host">{$("cluster.config.host")}</Label>
            <Input
              id="cluster-node-host"
              value={host}
              className="rounded-sm"
              onChange={(e) => setHost(e.target.value)}/>
          </div>
          <div className="flex flex-col gap-1.5">
            <Label htmlFor="cluster-node-port">{$("cluster.config.port")}</Label>
            <Input
              id="cluster-node-port"
              value={port}
              inputMode="numeric"
              className={cn("rounded-sm", googleSansCode.className)}
              onChange={(e) => setPort(e.target.value)}/>
          </div>
        </div>

        <div className="grid grid-cols-2 gap-2">
          <div className="flex flex-col gap-1.5">
            <Label htmlFor="cluster-node-username">{$("cluster.config.username")}</Label>
            <Input
              id="cluster-node-username"
              value={username}
              className="rounded-sm"
              onChange={(e) => setUsername(e.target.value)}/>
          </div>
          <div className="flex flex-col gap-1.5">
            <Label htmlFor="cluster-node-password">{$("cluster.config.password")}</Label>
            <Input
              id="cluster-node-password"
              type="password"
              value={password}
              placeholder={passwordSet ? $("cluster.config.password-keep") : ""}
              className="rounded-sm"
              onChange={(e) => setPassword(e.target.value)}/>
          </div>
        </div>

        <div className="grid grid-cols-2 gap-2">
          <div className="flex flex-col gap-1.5">
            <Label htmlFor="cluster-node-database">{$("cluster.config.database")}</Label>
            <Input
              id="cluster-node-database"
              value={database}
              inputMode="numeric"
              className={cn("rounded-sm", googleSansCode.className)}
              onChange={(e) => setDatabase(e.target.value)}/>
          </div>
          <div className="flex flex-col gap-1.5">
            <Label htmlFor="cluster-node-prefix">{$("cluster.config.prefix")}</Label>
            <Input
              id="cluster-node-prefix"
              value={prefix}
              className={cn("rounded-sm", googleSansCode.className)}
              onChange={(e) => setPrefix(e.target.value)}/>
          </div>
        </div>

        <div className="flex justify-between items-center gap-2">
          <Label htmlFor="cluster-node-ssl">{$("cluster.config.ssl")}</Label>
          <Switch id="cluster-node-ssl" checked={ssl} onCheckedChange={setSsl}/>
        </div>

        <div>
          <Button disabled={!loaded || saving} onClick={() => handleSave()}>
            {$("cluster.config.save")}
          </Button>
        </div>
      </Card>
    </div>
  );
}
