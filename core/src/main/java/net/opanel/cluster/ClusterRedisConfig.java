package net.opanel.cluster;

public class ClusterRedisConfig {
    public String host = "127.0.0.1";
    public int port = 6379;
    public String username = "";
    public String password = "";
    public int database = 0;
    public boolean ssl = false;
    public String prefix = "opanel:cluster";

    public ClusterRedisConfig copy() {
        ClusterRedisConfig copy = new ClusterRedisConfig();
        copy.host = host;
        copy.port = port;
        copy.username = username;
        copy.password = password;
        copy.database = database;
        copy.ssl = ssl;
        copy.prefix = prefix;
        return copy;
    }
}
