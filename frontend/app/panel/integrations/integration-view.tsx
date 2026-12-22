"use client";

import type { IntegrationDetail } from "@/lib/types";
import { useEffect, useState } from "react";
import { Plug } from "lucide-react";
import { SubPage } from "../sub-page";
import { $ } from "@/lib/i18n";
import { sendGetRequest, toastError } from "@/lib/api";
import { useLoadingDone } from "@/hooks/use-loading-done";
import { Badge } from "@/components/ui/badge";
import { Card } from "@/components/ui/card";
import { cn } from "@/lib/utils";

function integrationDescription(id: string): string {
  switch(id) {
    case "luckperms": return $("integrations.description.luckperms");
    case "spark": return $("integrations.description.spark");
    case "plan": return $("integrations.description.plan");
    case "litebans": return $("integrations.description.litebans");
    default: return "";
  }
}

export function IntegrationView({ id }: { id: string }) {
  const [detail, setDetail] = useState<IntegrationDetail | null>(null);

  const fetchDetail = async () => {
    try {
      const res = await sendGetRequest<IntegrationDetail>(`/api/integrations/${id}`);
      setDetail(res);
    } catch (e: any) {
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

  useLoadingDone();

  const name = detail?.name ?? id;
  const description = integrationDescription(id);

  return (
    <SubPage
      title={name}
      description={description}
      category={$("sidebar.integrations")}
      icon={<Plug />}>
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
              <Card className="p-4 rounded-md flex flex-col gap-3 dark:bg-transparent">
                <span className="text-sm font-semibold">{$("integrations.luckperms.groups")}</span>
                {
                  detail.data.groups.length === 0
                  ? (
                    <span className="text-sm text-muted-foreground">{$("integrations.luckperms.groups.empty")}</span>
                  )
                  : (
                    <div className="flex flex-col divide-y">
                      <div className="pb-1 grid grid-cols-3 text-xs text-muted-foreground">
                        <span>{$("integrations.luckperms.groups.name")}</span>
                        <span>{$("integrations.luckperms.groups.weight")}</span>
                        <span>{$("integrations.luckperms.groups.nodes")}</span>
                      </div>
                      {detail.data.groups.map((group) => (
                        <div key={group.name} className="py-1.5 grid grid-cols-3 text-sm">
                          <span>{group.name}</span>
                          <span>{group.weight ?? "—"}</span>
                          <span>{group.nodes ?? "—"}</span>
                        </div>
                      ))}
                    </div>
                  )
                }
              </Card>

              <Card className="p-4 rounded-md flex flex-col gap-3 dark:bg-transparent">
                <span className="text-sm font-semibold">
                  {$("integrations.luckperms.users")} ({detail.data.userCount})
                </span>
                {
                  detail.data.users.length === 0
                  ? (
                    <span className="text-sm text-muted-foreground">{$("integrations.luckperms.users.empty")}</span>
                  )
                  : (
                    <div className="flex flex-col divide-y">
                      {detail.data.users.map((user, index) => (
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

          {id !== "luckperms" && (
            <div className="text-sm text-muted-foreground">{$("integrations.coming-soon")}</div>
          )}
        </>
      )}
    </SubPage>
  );
}
