"use client";

import type { ClusterServerDetail } from "@/lib/types";
import { useCallback, useEffect, useState } from "react";
import { toast } from "sonner";
import { Power, RotateCw, Send, Square } from "lucide-react";
import { format } from "date-format-parse";
import { $ } from "@/lib/i18n";
import { sendGetRequest, sendPostRequest, toastError } from "@/lib/api";
import { cn } from "@/lib/utils";
import { googleSansCode } from "@/lib/fonts";
import { Alert } from "@/components/alert";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import {
  Sheet,
  SheetClose,
  SheetContent,
  SheetFooter,
  SheetHeader,
  SheetTitle
} from "@/components/ui/sheet";

function formatUptime(ms: number) {
  const totalSeconds = Math.floor(ms / 1000);
  const days = Math.floor(totalSeconds / 86400);
  const hours = Math.floor((totalSeconds % 86400) / 3600);
  const minutes = Math.floor((totalSeconds % 3600) / 60);
  if(days > 0) return `${days}d ${hours}h`;
  if(hours > 0) return `${hours}h ${minutes}m`;
  return `${minutes}m`;
}

function Stat({ label, value }: { label: string, value: string }) {
  return (
    <div className="flex flex-col">
      <span className="text-xs text-muted-foreground">{label}</span>
      <span className={cn("text-sm", googleSansCode.className)}>{value}</span>
    </div>
  );
}

type PlayerRow = {
  name?: string
  uuid?: string
  isOnline?: boolean
  ping?: number
  gamemode?: string
};

export function ClusterServerSheet({
  serverName,
  onOpenChange,
  onChanged
}: {
  serverName: string | null
  onOpenChange: (open: boolean) => void
  onChanged?: () => void
}) {
  const [detail, setDetail] = useState<ClusterServerDetail | null>(null);
  const [loading, setLoading] = useState(false);
  const [command, setCommand] = useState("");
  const [busy, setBusy] = useState(false);

  const fetchDetail = useCallback(async () => {
    if(!serverName) return;
    setLoading(true);
    try {
      const res = await sendGetRequest<ClusterServerDetail>(`/api/cluster/servers/${encodeURIComponent(serverName)}`);
      setDetail(res);
    } catch (e: any) {
      toastError(e, $("cluster.server.detail.error"), [
        [401, $("common.error.401")],
        [404, $("cluster.server.detail.error")],
        [500, $("common.error.500")]
      ]);
    } finally {
      setLoading(false);
    }
  }, [serverName]);

  useEffect(() => {
    if(!serverName) return;
    setDetail(null);
    setCommand("");
    fetchDetail();
  }, [serverName, fetchDetail]);

  const sendCommand = async () => {
    if(!serverName || command.trim().length === 0) return;
    setBusy(true);
    try {
      await sendPostRequest(`/api/cluster/servers/${encodeURIComponent(serverName)}/command`, command.trim());
      toast.success($("cluster.server.command.success"));
      setCommand("");
    } catch (e: any) {
      toastError(e, $("cluster.server.command.error"), [
        [401, $("common.error.401")],
        [409, $("cluster.server.command.error")],
        [500, $("common.error.500")],
        [504, $("cluster.server.command.error")]
      ]);
    } finally {
      setBusy(false);
    }
  };

  const runAction = async (action: "reload" | "restart" | "stop") => {
    if(!serverName) return;
    setBusy(true);
    try {
      await sendPostRequest(`/api/cluster/servers/${encodeURIComponent(serverName)}/action?type=${action}`);
      toast.success($("cluster.server.action.success"));
      onChanged?.();
    } catch (e: any) {
      toastError(e, $("cluster.server.action.error"), [
        [401, $("common.error.401")],
        [409, $("cluster.server.action.error")],
        [500, $("common.error.500")],
        [504, $("cluster.server.action.error")]
      ]);
    } finally {
      setBusy(false);
    }
  };

  const node = detail?.node ?? null;
  const snapshot = node?.snapshot ?? null;
  const nodeConnected = node?.connected ?? false;
  const players = (detail?.players ?? null) as PlayerRow[] | null;

  return (
    <Sheet open={serverName !== null} onOpenChange={onOpenChange}>
      <SheetContent className="sm:max-w-lg overflow-y-auto">
        <SheetHeader>
          <SheetTitle>{serverName ?? ""}</SheetTitle>
        </SheetHeader>

        {loading && !detail && (
          <div className="px-4 py-6 text-sm text-muted-foreground">...</div>
        )}

        {detail && (
          <div className="flex-1 px-4 pb-4 flex flex-col gap-5">
            <div className="flex flex-wrap items-center gap-2 text-xs text-muted-foreground">
              <Badge
                variant="outline"
                className={cn(nodeConnected ? "text-green-600 border-green-600/40" : "text-muted-foreground")}>
                {nodeConnected ? $("cluster.server.node-connected") : $("cluster.server.node-missing")}
              </Badge>
              <span>{detail.host ? `${detail.host}:${detail.port}` : "—"}</span>
              {detail.ping?.online && (
                <span>{$("cluster.server.latency")}: {detail.ping.latencyMs}ms</span>
              )}
            </div>

            {!node && (
              <div className="text-sm text-muted-foreground">{$("cluster.server.no-node")}</div>
            )}

            {node && !nodeConnected && (
              <div className="text-sm text-muted-foreground">
                {$("cluster.server.last-seen")}: {format(new Date(node.lastSeen), "HH:mm:ss")}
              </div>
            )}

            {node && snapshot && (
              <div className="flex flex-col gap-3">
                <div className="text-sm font-semibold">{$("cluster.server.node-info")}</div>
                <div className="grid grid-cols-3 gap-3">
                  <Stat label={$("cluster.server.players")} value={`${snapshot.playerCount} / ${snapshot.maxPlayerCount}`}/>
                  <Stat label={$("cluster.server.uptime")} value={formatUptime(snapshot.uptime)}/>
                  <Stat label={$("cluster.server.version")} value={snapshot.mcVersion ?? "—"}/>
                  {snapshot.monitor && (
                    <>
                      <Stat label="TPS" value={snapshot.monitor.tps.toFixed(2)}/>
                      <Stat label="CPU" value={snapshot.monitor.cpu.toFixed(1) +"%"}/>
                      <Stat label={$("cluster.server.memory")} value={snapshot.monitor.memory.toFixed(1) +"%"}/>
                    </>
                  )}
                </div>
                {node.serverType && (
                  <div className="text-xs text-muted-foreground">
                    {node.serverType} · OPanel {node.opanelVersion ?? "—"} ·{" "}
                    {$("cluster.server.last-seen")}: {format(new Date(node.lastSeen), "HH:mm:ss")}
                  </div>
                )}
              </div>
            )}

            {snapshot && nodeConnected && (
              <div className="flex flex-col gap-2">
                <div className="text-sm font-semibold">{$("cluster.server.command")}</div>
                <div className="flex gap-2">
                  <Input
                    className="flex-1 rounded-sm"
                    placeholder={$("cluster.server.command-placeholder")}
                    value={command}
                    maxLength={256}
                    disabled={busy}
                    onChange={(e) => setCommand(e.target.value)}
                    onKeyDown={(e) => {
                      if(e.key === "Enter" && !e.nativeEvent.isComposing) sendCommand();
                    }}/>
                  <Button size="icon" title={$("cluster.server.command.send")} disabled={busy || command.trim().length === 0} onClick={() => sendCommand()}>
                    <Send />
                  </Button>
                </div>
                <div className="flex flex-wrap gap-2">
                  <Button
                    variant="outline"
                    size="sm"
                    disabled={busy}
                    onClick={() => runAction("reload")}>
                    <Power />
                    {$("cluster.server.action.reload")}
                  </Button>
                  <Alert
                    title={$("cluster.server.action.confirm", serverName ?? "", $("cluster.server.action.restart"))}
                    onAction={() => runAction("restart")}
                    asChild>
                    <Button variant="outline" size="sm" disabled={busy}>
                      <RotateCw />
                      {$("cluster.server.action.restart")}
                    </Button>
                  </Alert>
                  <Alert
                    title={$("cluster.server.action.confirm", serverName ?? "", $("cluster.server.action.stop"))}
                    onAction={() => runAction("stop")}
                    asChild>
                    <Button variant="outline" size="sm" disabled={busy}>
                      <Square />
                      {$("cluster.server.action.stop")}
                    </Button>
                  </Alert>
                </div>
              </div>
            )}

            <div className="flex flex-col gap-2">
              <div className="text-sm font-semibold">{$("cluster.server.players-list")}</div>
              {
                (!players || players.length === 0)
                ? (
                  <div className="text-sm text-muted-foreground">{$("cluster.server.no-players")}</div>
                )
                : (
                  <div className="flex flex-col divide-y">
                    {players.map((player, i) => (
                      <div key={player.uuid ?? i} className="py-1.5 flex justify-between items-center text-sm">
                        <span>{player.name ?? "—"}</span>
                        <span className={cn("text-xs text-muted-foreground", googleSansCode.className)}>
                          {player.ping != null ? `${player.ping}ms` : ""}
                        </span>
                      </div>
                    ))}
                  </div>
                )
              }
            </div>
          </div>
        )}

        <SheetFooter>
          <SheetClose asChild>
            <Button variant="outline">{$("dialog.close")}</Button>
          </SheetClose>
        </SheetFooter>
      </SheetContent>
    </Sheet>
  );
}
