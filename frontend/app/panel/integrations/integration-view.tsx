"use client";

import type { IntegrationDetail, LuckPermsGroupInfo } from "@/lib/types";
import { useEffect, useState } from "react";
import { Plug } from "lucide-react";
import { SubPage } from "../sub-page";
import { $ } from "@/lib/i18n";
import { sendGetRequest, toastError } from "@/lib/api";
import { useLoadingDone } from "@/hooks/use-loading-done";
import { Badge } from "@/components/ui/badge";
import { Card } from "@/components/ui/card";
import { cn } from "@/lib/utils";

const SPARK_REFRESH_INTERVAL_MS = 5000;

function integrationDescription(id: string): string {
  switch(id) {
    case "luckperms": return $("integrations.description.luckperms");
    case "spark": return $("integrations.description.spark");
    case "plan": return $("integrations.description.plan");
    case "litebans": return $("integrations.description.litebans");
    default: return "";
  }
}

const WINDOW_LABELS: Record<string, string> = {
  SECONDS_5: "5s",
  SECONDS_10: "10s",
  MINUTES_1: "1m",
  MINUTES_5: "5m",
  MINUTES_15: "15m"
};

function windowLabel(key: string): string {
  return WINDOW_LABELS[key] ?? key;
}

function formatNumber(value: unknown, digits = 2): string {
  return typeof value === "number" && Number.isFinite(value) ? value.toFixed(digits) : "—";
}

function LuckPermsGroups({ groups }: { groups: LuckPermsGroupInfo[] }) {
  return (
    <>
      <span className="text-sm font-semibold">{$("integrations.luckperms.groups")}</span>

      {
        groups.length === 0
        ? (
          <Card className="p-4 rounded-md dark:bg-transparent">
            <span className="text-sm text-muted-foreground">{$("integrations.luckperms.groups.empty")}</span>
          </Card>
        )
        : groups.map((group) => {
          const nodes = group.nodes ?? [];
          return (
            <Card key={group.name} className="p-4 rounded-md flex flex-col gap-3 dark:bg-transparent">
              <div className="flex flex-wrap items-center gap-2">
                <span className="font-semibold break-all">{group.name}</span>
                {group.weight !== undefined && (
                  <Badge variant="outline">
                    {$("integrations.luckperms.groups.weight")} {group.weight}
                  </Badge>
                )}
                <Badge variant="outline">
                  {group.nodeCount ?? nodes.length}
                </Badge>
              </div>

              {
                nodes.length === 0
                ? (
                  <span className="text-sm text-muted-foreground">{$("integrations.luckperms.nodes.empty")}</span>
                )
                : (
                  <div className="flex flex-col divide-y">
                    {nodes.map((node) => (
                      <div key={`${node.key}:${String(node.value)}`} className="py-1.5 flex justify-between items-center gap-2 text-sm">
                        <span className="font-mono break-all">{node.key}</span>
                        <Badge
                          variant="outline"
                          className={cn(node.value ? "text-green-600 border-green-600/40" : "text-red-500 border-red-500/40")}>
                          {node.value ? $("integrations.luckperms.allow") : $("integrations.luckperms.deny")}
                        </Badge>
                      </div>
                    ))}
                  </div>
                )
              }
            </Card>
          );
        })
      }
    </>
  );
}

function SparkData({
  data
}: {
  data: NonNullable<IntegrationDetail["data"]>
}) {
  const tps = data.tps ?? null;
  const mspt = data.mspt ?? null;
  const cpuProcess = data.cpuProcess ?? null;

  return (
    <>
      {tps && (
        <Card className="p-4 rounded-md flex flex-col gap-3 dark:bg-transparent">
          <span className="text-sm font-semibold">{$("integrations.spark.tps")}</span>
          <div className="flex flex-wrap gap-x-6 gap-y-2">
            {Object.entries(tps).map(([window, value]) => (
              <div key={window} className="flex flex-col">
                <span className="text-xs text-muted-foreground">{windowLabel(window)}</span>
                <span className="font-semibold">{formatNumber(value)}</span>
              </div>
            ))}
          </div>
        </Card>
      )}

      {mspt && (
        <Card className="p-4 rounded-md flex flex-col gap-3 dark:bg-transparent">
          <span className="text-sm font-semibold">{$("integrations.spark.mspt")}</span>
          <div className="flex flex-col divide-y">
            <div className="pb-1 grid grid-cols-5 text-xs text-muted-foreground">
              <span>{$("integrations.spark.window")}</span>
              <span>{$("integrations.spark.avg")}</span>
              <span>{$("integrations.spark.max")}</span>
              <span>{$("integrations.spark.min")}</span>
              <span>{$("integrations.spark.p95")}</span>
            </div>
            {Object.entries(mspt).map(([window, info]) => (
              <div key={window} className="py-1.5 grid grid-cols-5 text-sm">
                <span>{windowLabel(window)}</span>
                <span>{formatNumber(info.mean)}</span>
                <span>{formatNumber(info.max)}</span>
                <span>{formatNumber(info.min)}</span>
                <span>{formatNumber(info.p95)}</span>
              </div>
            ))}
          </div>
        </Card>
      )}

      {cpuProcess && (
        <Card className="p-4 rounded-md flex flex-col gap-3 dark:bg-transparent">
          <span className="text-sm font-semibold">{$("integrations.spark.cpu")}</span>
          <div className="flex flex-wrap gap-x-6 gap-y-2">
            {Object.entries(cpuProcess).map(([window, value]) => (
              <div key={window} className="flex flex-col">
                <span className="text-xs text-muted-foreground">{windowLabel(window)}</span>
                <span className="font-semibold">{formatNumber(value * 100, 1)}%</span>
              </div>
            ))}
          </div>
        </Card>
      )}

      {!tps && !mspt && (
        <div className="text-sm text-muted-foreground">{$("integrations.spark.no-tick")}</div>
      )}
    </>
  );
}

export function IntegrationView({ id }: { id: string }) {
  const [detail, setDetail] = useState<IntegrationDetail | null>(null);

  const fetchDetail = async (silent = false) => {
    try {
      const res = await sendGetRequest<IntegrationDetail>(`/api/integrations/${id}`);
      setDetail(res);
    } catch(e: any) {
      if(silent) return;
      toastError(e, $("integrations.fetch.error"), [
        [401, $("common.error.401")],
        [404, $("integrations.not-found")],
        [500, $("common.error.500")]
      ]);
    }
  };

  useEffect(() => {
    fetchDetail();
  // oxlint-disable-next-line react/exhaustive-deps
  }, [id]);

  useEffect(() => {
    if(id !== "spark") return;
    const timer = setInterval(() => {
      if(document.hidden) return;
      fetchDetail(true);
    }, SPARK_REFRESH_INTERVAL_MS);
    return () => clearInterval(timer);
  // oxlint-disable-next-line react/exhaustive-deps
  }, [id]);

  useLoadingDone();

  const name = detail?.name ?? id;
  const description = integrationDescription(id);

  return (
    <SubPage
      title={name}
      description={description}
      category={$("sidebar.integrations")}
      icon={<Plug />}
      className="flex flex-col gap-4">
      {!detail && (
        <div className="text-sm text-muted-foreground">...</div>
      )}

      {detail && !detail.installed && (
        <Card className="p-4 rounded-md flex flex-col gap-1.5 dark:bg-transparent">
          <span className="text-sm">{$("integrations.not-installed", name)}</span>
          <span className="text-xs text-muted-foreground">{$("integrations.not-installed.hint")}</span>
        </Card>
      )}

      {detail && detail.installed && (
        <>
          <Card className="p-4 rounded-md flex flex-col gap-2 dark:bg-transparent">
            <div className="flex flex-wrap items-center gap-2">
              <span className="font-semibold">{detail.name}</span>
              {detail.version && <Badge variant="outline">{detail.version}</Badge>}
              <Badge
                variant="outline"
                className={cn(detail.enabled ? "text-green-600 border-green-600/40" : "text-muted-foreground")}>
                {detail.enabled ? $("integrations.enabled") : $("integrations.disabled")}
              </Badge>
            </div>
            {detail.description && (
              <span className="text-sm text-muted-foreground">{detail.description}</span>
            )}
            {detail.website && (
              <a
                href={detail.website}
                target="_blank"
                rel="noreferrer"
                className="w-fit text-xs underline">
                {$("integrations.website")}
              </a>
            )}
          </Card>

          {id === "luckperms" && detail.error && (
            <div className="text-sm text-red-500">
              {$("integrations.luckperms.api-error", detail.error)}
            </div>
          )}

          {id === "luckperms" && !detail.error && detail.data && (
            <>
              <LuckPermsGroups groups={detail.data.groups ?? []}/>

              <Card className="p-4 rounded-md flex flex-col gap-3 dark:bg-transparent">
                <span className="text-sm font-semibold">
                  {$("integrations.luckperms.users")} ({detail.data.userCount ?? 0})
                </span>
                {
                  (detail.data.users ?? []).length === 0
                  ? (
                    <span className="text-sm text-muted-foreground">{$("integrations.luckperms.users.empty")}</span>
                  )
                  : (
                    <div className="flex flex-col divide-y">
                      {(detail.data.users ?? []).map((user, index) => (
                        <div key={user.uuid ?? index} className="py-1.5 flex justify-between items-center gap-2 text-sm">
                          <span>{user.name ?? user.uuid ?? "—"}</span>
                          {user.primaryGroup && (
                            <Badge variant="outline">{user.primaryGroup}</Badge>
                          )}
                        </div>
                      ))}
                    </div>
                  )
                }
              </Card>
            </>
          )}

          {id === "spark" && detail.error && (
            <div className="text-sm text-red-500">
              {$("integrations.spark.api-error", detail.error)}
            </div>
          )}

          {id === "spark" && !detail.error && detail.data && (
            <SparkData data={detail.data}/>
          )}

          {(id === "plan" || id === "litebans") && (
            <div className="text-sm text-muted-foreground">{$("integrations.coming-soon")}</div>
          )}
        </>
      )}
    </SubPage>
  );
}
