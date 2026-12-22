import type { Editor, OnMount } from "@monaco-editor/react";
import type { ServerGamerules } from "./gamerules";

export type ArrayItem<A> = A extends (infer T)[] ? T : never;
export type SetState<T> = React.Dispatch<React.SetStateAction<T>>;

export type APIResponse<T> = {
  code: number
  error: string
} & T;

export type ServerType = "Paper" | "Fabric" | "Forge" | "NeoForge" | "Folia" | "Leaves" | "Pumpkin" | "Velocity";

export enum GameMode {
  ADVENTURE = "adventure",
  SURVIVAL = "survival",
  CREATIVE = "creative",
  SPECTATOR = "spectator"
}

export enum Difficulty {
  PEACEFUL = "peaceful",
  EASY = "easy",
  NORMAL = "normal",
  HARD = "hard"
}

export enum Dimension {
  OVERWORLD = "overworld",
  NETHER = "nether",
  THE_END = "the_end"
}

export interface MonitorData {
  cpu: number
  memory: number
  jvmMemory: number
  tps: number
  networkUpload: number
  networkDownload: number
  diskRead: number
  diskWrite: number
}

export interface MonitorHistoryPoint {
  timestamp: number
  durationMs: number
  sampleCount: number
  average: MonitorData
  minimum: MonitorData
  maximum: MonitorData
}

export interface MonitorHistoryResponse {
  from: number
  to: number
  resolutionMs: number
  points: MonitorHistoryPoint[]
}

export interface Save {
  name: string
  displayName: string // base64
  path: string
  size: number
  isPrimaryWorld: boolean
  isLoaded?: boolean
  isSelected: boolean
  defaultGameMode: GameMode
  difficulty: Difficulty
  isDifficultyLocked: boolean
  isHardcore: boolean
  datapacks: Record<string, boolean>
}

export interface Player {
  name: string
  uuid: string
  isOnline: boolean
  isOp: boolean
  isBanned: boolean
  gamemode: GameMode
  position: {
    save?: string
    x: number
    y: number
    z: number
  }
  banReason?: string // base64
  isWhitelisted?: boolean
  ping?: number
  ip?: string
  joinTime?: number
}

/** Bot player may not have a name */
export interface UnnamedPlayer extends Player {
  name: never
}

export interface ItemStack {
  /**
   * - `slot !== -1`: Normal item stack
   * - `slot === -1`: Item stack from item explorer
   */
  slot: number
  id: string
  count: number
  snbt?: string
}

export enum InventoryType {
  MAIN = "main",
  EQUIPMENTS = "equipments",
  ENDER_CHEST = "enderChest"
}

export interface InventoryData {
  size: number
  items: ItemStack[]
}

export interface PlayerInventory {
  hash: string
  main: InventoryData
  equipments: InventoryData
  enderChest: InventoryData
}

export type Whitelist = {
  name: string
  uuid: string
}[];

export interface Plugin {
  fileName: string // base64
  name: string
  version?: string
  description?: string // base64
  authors: string[]
  website?: string
  icon?: string
  size: number
  enabled: boolean
  loaded: boolean
}

export interface Extension {
  fileName: string // base64
  extId: string
  name: string
  version: string
  description: string // base64
  author: string
  size: number
  enabled: boolean
  hasWebIndex: boolean
}

export interface ExtensionPage {
  name: string
  url: string
}

export interface ScheduledTask {
  id: string
  name: string // base64
  cron: string
  commands: string[]
  enabled: boolean
}

export interface ActivityData {
  date: string | null // yyyy-MM-dd'T'HH:mm:ss
  players: { name: string, uuid: string }[]
}

export type EditorRefType = Parameters<OnMount>[0];
export type EditorOptionsType = React.ComponentProps<typeof Editor>["options"];

export enum AvatarProvider {
  MINOTAR = "https://minotar.net/avatar/",
  MINEATAR = "https://api.mineatar.io/face/",
  MCHEADS = "https://api.mcheads.org/head/"
}

export enum SkinProvider {
  MINOTAR = "https://minotar.net/skin/",
  MINEATAR = "https://api.mineatar.io/skin/",
  MCHEADS = "https://api.mcheads.org/skin/"
}

// export enum CapeProvider {
//   /** @see https://github.com/crafatar/crafatar/issues/329#issuecomment-3559253664 */
//   CRAFATAR = "https://avatars.cloudhaven.gg/capes/"
// }

export interface CommandShortcut {
  name: string
  command: string
}

/** `/api/terminal/shortcuts` */
export interface TerminalShortcutsResponse {
  shortcuts: Record<string, string>
}

/** `/api/version` */
export interface VersionResponse {
  serverType: ServerType
  version: string
  map: boolean
  mcdr: boolean
  cluster?: boolean
  monitorHistoryEnabled: boolean
  codeOfConduct: boolean
}

/** `/api/info` */
export interface InfoResponse {
  favicon: string | null
  motd: string // base64
  realtimeMotd?: string // base64, Paper only
  port: number
  maxPlayerCount: number
  whitelist: boolean
  uptime: number
  ingameTime: {
    current: number
    doDaylightCycle: boolean
    paused: boolean
    mspt: number
  }
  system: {
    os: string
    arch: string
    cpuName: string
    cpuCore: number
    cpuThread: number
    memory: number
    jvmMemory: number
    gpus: string[]
    java: string
  }
}

/** `/api/control/properties` */
export interface ServerPropertiesResponse {
  properties: string // base64
}

/** `/api/control/code-of-conduct` */
export interface CodeOfConductResponse {
  codeOfConducts: Record<string, string> // base64
}

/** `/api/control/paper-config` */
export interface PaperServerConfigResponse {
  bukkit: string // base64
  spigot: string // base64
  paper: string // base64
  leaves?: string // base64
}

/** `/api/gamerules` */
export interface GamerulesResponse {
  gamerules: ServerGamerules
}

/** `/api/logs` */
export interface LogsResponse {
  logs: string[]
}

/** `/api/saves` */
export interface SavesResponse {
  saves: Save[]
}

/** `/api/saves/{saveName}` */
export interface DownloadSaveResponse {
  download: string
}

/** `/api/players` */
export interface PlayersResponse {
  maxPlayerCount: number
  whitelist: boolean
}

/** `/api/whitelist` */
export interface WhitelistResponse {
  whitelist: Whitelist
}

/** `/api/banned-ips` */
export interface BannedIpsResponse {
  bannedIps: string[]
}

/** `/api/plugins` */
export interface PluginsResponse {
  plugins: Plugin[]
  folderPath: string
}

/** `/api/extensions` */
export interface ExtensionsResponse {
  extensions: Extension[]
  folderPath: string
}

/** `/api/extension-res` */
export interface ExtensionPagesResponse {
  pages: ExtensionPage[]
}

/** `/api/tasks` */
export interface TasksResponse {
  tasks: ScheduledTask[]
}

/** `/api/tasks/{id}` */
export interface CreateTaskResponse {
  taskId: string
}

/** `/api/auth/oidc/config` */
export interface OidcConfigResponse {
  enabled: boolean
  displayName?: string
  discoveryUrl?: string
  clientId?: string
}

/** `/api/monitor/activity` */
export interface ActivityResponse {
  activities: ActivityData[]
}

/** `https://api.github.com/repos/opanel-mc/opanel/releases` */
export type GithubReleaseResponse = {
  id: number
  tag_name: string
  name: string
  prerelease: boolean
  published_at: string
  body: string
}[];

/** `/api/cluster` */
export interface ClusterSnapshotMonitor {
  cpu: number
  memory: number
  jvmMemory: number
  tps: number
  networkUpload: number
  networkDownload: number
  diskRead: number
  diskWrite: number
}

export interface ClusterSnapshotSystem {
  os: string
  arch: string
  cpuName: string
  cpuCore: number
  cpuThread: number
  memory: number
  jvmMemory: number
  java: string
}

export interface ClusterSnapshot {
  motd?: string // base64
  mcVersion?: string
  port: number
  maxPlayerCount: number
  whitelist: boolean
  uptime: number
  ingameTime: number
  mspt: number
  monitor?: ClusterSnapshotMonitor
  playerCount: number
  playerSample: { name: string, uuid: string }[]
  system?: ClusterSnapshotSystem
}

export interface ClusterPing {
  online: boolean
  latencyMs: number
  updatedAt: number
  version?: string
  onlinePlayers?: number
  maxPlayers?: number
  motd?: string | null // base64
  samplePlayers?: string[]
  error?: string
}

export interface ClusterNode {
  connected: boolean
  lastSeen: number
  interval: number
  serverType?: string | null
  opanelVersion?: string | null
  mcVersion?: string | null
  snapshot?: ClusterSnapshot | null
}

export interface ClusterServer {
  name: string
  host: string | null
  port: number
  proxyPlayerCount: number | null
  ping: ClusterPing | null
  node: ClusterNode | null
}

export interface ClusterOverviewResponse {
  enabled: boolean
  hubSupported: boolean
  redis: {
    connected: boolean
    error: string | null
  }
  node: {
    enabled: boolean
    name: string
    interval: number
    connected: boolean
    error: string | null
  }
  servers: ClusterServer[]
}

export interface ClusterNodeConfigResponse {
  enabled: boolean
  node: string
  interval: number
  host: string
  port: number
  username: string
  passwordSet: boolean
  database: number
  ssl: boolean
  prefix: string
}

export interface ClusterSettingsResponse {
  configured: boolean
  connected: boolean
  defaults: {
    mcp: {
      enabled: boolean
      tokenSet: boolean
      maskedToken: string | null
      applyToHub: boolean
    }
    map: {
      enabled: boolean
    }
  }
}

export interface ClusterServerDetail extends ClusterServer {
  players: Record<string, unknown>[] | null
}

export interface IntegrationInfo {
  id: string
  name: string
  installed: boolean
  version?: string | null
  description?: string | null
  website?: string | null
  authors?: string[] | null
  enabled?: boolean
  loaded?: boolean
}

export interface IntegrationsResponse {
  supported: boolean
  integrations: IntegrationInfo[]
}

export interface LuckPermsNodeInfo {
  key: string
  value: boolean
}

export interface LuckPermsGroupInfo {
  name: string
  weight?: number
  nodeCount?: number
  nodes?: LuckPermsNodeInfo[]
}

export interface LuckPermsUserInfo {
  name?: string | null
  uuid?: string | null
  primaryGroup?: string | null
}

export interface SparkMsptWindowInfo {
  mean: number
  max: number
  min: number
  p95: number
}

export interface IntegrationDetail extends IntegrationInfo {
  data?: {
    groups?: LuckPermsGroupInfo[]
    users?: LuckPermsUserInfo[]
    userCount?: number
    tps?: Record<string, number> | null
    mspt?: Record<string, SparkMsptWindowInfo> | null
    cpuProcess?: Record<string, number> | null
  } | null
  error?: string | null
}

export interface ClusterConfigResponse {
  enabled: boolean
  host: string
  port: number
  username: string
  passwordSet: boolean
  database: number
  ssl: boolean
  prefix: string
}
