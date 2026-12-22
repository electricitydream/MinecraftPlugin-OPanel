package net.opanel.cluster;

public class ClusterNodeConfig {
    public boolean enabled = false;
    public String node = "";
    public int interval = 5;
    public ClusterRedisConfig redis = new ClusterRedisConfig();
}
