"use client";

import type { ClusterOverviewResponse, ClusterServer } from "@/lib/types";
import { useContext, useEffect, useRef, useState } from "react";
import { Network, RefreshCw, Settings2, SlidersHorizontal } from "lucide-react";
import { format } from "date-format-parse";
import { SubPage } from "../sub-page";
import { $ } from "@/lib/i18n";
import { sendGetRequest, toastError } from "@/lib/api";
import { VersionContext } from "@/contexts/api-context";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Card } from "@/components/ui/card";
import { cn } from "@/lib/utils";
import { emitter } from "@/lib/emitter";
import { useLoadingDone } from "@/hooks/use-loading-done";
import { ClusterServerSheet } from "./server-sheet";
import { RedisConfigDialog } from "./redis-config-dialog";
import { ClusterSettingsDialog } from "./settings-dialog";
import { ClusterNodePanel } from "./node-config";

const POLL_INTERVAL_MS = 4000;

function ServerCard({
  server,
  onClick
}: {
  server: ClusterServer
  onClick: () => void
}) {
  const node = server.node;
  const snapshot = node?.snapshot ?? null;
  const nodeConnected = node?.connected ?? false;
  const ping = server.ping;

  const playerCount = snapshot ? snapshot.playerCount : (ping?.online ? ping.onlinePlayers : server.proxyPlayerCount);
  const maxPlayers = snapshot ? snapshot.maxPlayerCount : (ping?.maxPlayers ?? null);

  return (
    <Card
      className="p-4 rounded-md flex flex-col gap-2 dark:bg-transparent hover:bg-muted cursor-pointer"
      onClick={onClick}>
      <div className="flex justify-between items-center gap-2">
        <div className="min-w-0 flex items-center gap-2">
          <span className={cn(
            "size-2 rounded-full shrink-0",
            nodeConnected ? "bg-green-500" : (ping?.online ? "bg-yellow-500" : "bg-muted-foreground/40")
          )}/>
          <span className="font-semibold truncate">{server.name}</span>
        </div>
        <Badge
          variant="outline"
          className={cn(nodeConnected ? "text-green-600 border-green-600/40" : "text-muted-foreground")}>
          {nodeConnected ? $("cluster.server.node-connected") : $("cluster.server.node-missing")}
        </Badge>
      </div>
      <span className="text-xs text-muted-foreground">
        {server.host ? `${server.host}:${server.port}` : "—"}
      </span>
      <div className="mt-1 flex flex-wrap gap-x-4 gap-y-1 text-sm">
        <span>
          {$("cluster.server.players")}: {playerCount ?? "—"}
          {maxPlayers != null && ` / ${maxPlayers}`}
        </span>
        {snapshot?.monitor && <span>TPS: {snapshot.monitor.tps.toFixed(2)}</span>}
        {snapshot?.monitor && <span>CPU: {snapshot.monitor.cpu.toFixed(1)}%</span>}
        {snapshot?.monitor && <span>{$("cluster.server.memory")}: {snapshot.monitor.memory.toFixed(1)}%</span>}
        {ping?.online && <span>{$("cluster.server.latency")}: {ping.latencyMs}ms</span>}
        {snapshot?.mcVersion && <span>{snapshot.mcVersion}</span>}
      </div>
      {node && (
        <span className="text-xs text-muted-foreground">
          {node.serverType ?? ""}
          {node.opanelVersion ? ` · OPanel ${node.opanelVersion}` : ""}
          {" · "}
          {$("cluster.server.last-seen")}: {format(new Date(node.lastSeen), "HH:mm:ss")}
        </span>
      )}
    </Card>
  );
}

function ClusterHubPanel({
  overview,
  onRefresh
}: {
  overview: ClusterOverviewResponse | null
  onRefresh: () => void
}) {
  const [selected, setSelected] = useState<string | null>(null);
  const [configOpen, setConfigOpen] = useState(false);
  const [settingsOpen, setSettingsOpen] = useState(false);

  const redis = overview?.redis;
  let statusText = $("cluster.status.redis-disabled");
  if(overview?.enabled) {
    statusText = redis?.connected ? $("cluster.status.redis-connected") : $("cluster.status.redis-disconnected");
  }

  return (
    <>
      <div className="flex flex-wrap justify-between items-center gap-2">
        <div className="flex items-center gap-2 text-sm">
          <span className={cn(
            "size-2 rounded-full",
            overview?.enabled && redis?.connected ? "bg-green-500" : "bg-muted-foreground/40"
          )}/>
          <span>{statusText}</span>
          {overview?.enabled && !redis?.connected && redis?.error && (
            <span className="text-xs text-red-500">
              {$("cluster.status.redis-error", redis.error)}
            </span>
          )}
        </div>
        <div className="flex items-center gap-2">
          <Button variant="outline" size="sm" onClick={() => setSettingsOpen(true)}>
            <SlidersHorizontal />
            {$("cluster.action.settings")}
          </Button>
          <Button variant="outline" size="sm" onClick={() => setConfigOpen(true)}>
            <Settings2 />
            {$("cluster.action.configure")}
          </Button>
          <Button
            variant="ghost"
            size="icon"
            title={$("cluster.action.refresh")}
            onClick={onRefresh}>
            <RefreshCw />
          </Button>
        </div>
      </div>

      {
        (!overview || overview.servers.length === 0)
        ? (
          <div className="py-12 text-center text-sm text-muted-foreground">
            {$("cluster.empty")}
          </div>
        )
        : (
          <div className="grid md:grid-cols-2 xl:grid-cols-3 gap-3">
            {overview.servers.map((server) => (
              <ServerCard
                key={server.name}
                server={server}
                onClick={() => setSelected(server.name)}/>
            ))}
          </div>
        )
      }

      <ClusterServerSheet
        serverName={selected}
        onOpenChange={(open) => {
          if(!open) setSelected(null);
        }}
        onChanged={onRefresh}/>

      <RedisConfigDialog
        open={configOpen}
        onOpenChange={setConfigOpen}
        onSaved={onRefresh}/>

      <ClusterSettingsDialog
        open={settingsOpen}
        onOpenChange={setSettingsOpen}/>
    </>
  );
}

export default function ClusterPage() {
  const versionCtx = useContext(VersionContext);
  const [overview, setOverview] = useState<ClusterOverviewResponse | null>(null);
  const errorShownRef = useRef(false);

  const fetchOverview = async (silent = false) => {
    try {
      const res = await sendGetRequest<ClusterOverviewResponse>("/api/cluster");
      setOverview(res);
      errorShownRef.current = false;
    } catch (e: any) {
      if(silent || errorShownRef.current) return;
      errorShownRef.current = true;
      toastError(e, $("cluster.fetch.error"), [
        [401, $("common.error.401")],
        [500, $("common.error.500")]
      ]);
    } finally {
      emitter.emit("loading-done");
    }
  };

  useEffect(() => {
    fetchOverview();
    const timer = setInterval(() => fetchOverview(true), POLL_INTERVAL_MS);
    emitter.on("refresh-data", () => fetchOverview());

    return () => {
      clearInterval(timer);
      emitter.removeAllListeners("refresh-data");
    };
  // oxlint-disable-next-line react/exhaustive-deps
  }, [versionCtx]);

  useLoadingDone();

  if(!versionCtx) return <></>;

  const hubSupported = Boolean(versionCtx.cluster);

  return (
    <SubPage
      title={hubSupported ? $("cluster.title") : $("cluster.node.title")}
      description={hubSupported ? $("cluster.description") : $("cluster.node.description")}
      category={$("sidebar.server")}
      icon={<Network />}
      pageClassName="gap-4">
      {
        hubSupported
        ? <ClusterHubPanel overview={overview} onRefresh={() => fetchOverview(true)}/>
        : <ClusterNodePanel overview={overview} onSaved={() => fetchOverview(true)}/>
      }
    </SubPage>
  );
}
