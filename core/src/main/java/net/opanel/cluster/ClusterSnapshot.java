package net.opanel.cluster;

import java.util.ArrayList;
import java.util.List;

public class ClusterSnapshot {
    public String motd; // base64 legacy text
    public String mcVersion;
    public int port;
    public int maxPlayerCount;
    public boolean whitelist;
    public long uptime;
    public long ingameTime;
    public double mspt;
    public Monitor monitor;
    public int playerCount;
    public List<PlayerSample> playerSample = new ArrayList<>();
    public SystemInfo system;

    public static class Monitor {
        public double cpu;
        public double memory;
        public double jvmMemory;
        public double tps;
        public double networkUpload;
        public double networkDownload;
        public double diskRead;
        public double diskWrite;
    }

    public static class PlayerSample {
        public String name;
        public String uuid;

        public PlayerSample() {}

        public PlayerSample(String name, String uuid) {
            this.name = name;
            this.uuid = uuid;
        }
    }

    public static class SystemInfo {
        public String os;
        public String arch;
        public String cpuName;
        public int cpuCore;
        public int cpuThread;
        public long memory;
        public long jvmMemory;
        public String java;
    }
}
