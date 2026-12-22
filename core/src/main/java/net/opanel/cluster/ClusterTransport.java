package net.opanel.cluster;

import redis.clients.jedis.DefaultJedisClientConfig;
import redis.clients.jedis.HostAndPort;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPubSub;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;

/**
 * Redis pub/sub transport used by the cluster hub and nodes.
 * Channels are addressed by suffix and prefixed with the configured channel prefix.
 */
public final class ClusterTransport {
    private final ClusterRedisConfig config;
    private final List<String> channelSuffixes;
    private final BiConsumer<String, String> messageHandler;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final Object publishLock = new Object();
    private volatile Thread subscriberThread;
    private volatile Jedis publishConnection;
    private volatile Jedis subscribeConnection;
    private volatile boolean connected = false;
    private volatile String lastError = null;

    public ClusterTransport(ClusterRedisConfig config, List<String> channelSuffixes, BiConsumer<String, String> messageHandler) {
        this.config = config.copy();
        this.channelSuffixes = channelSuffixes;
        this.messageHandler = messageHandler;
    }

    public String channelName(String suffix) {
        return config.prefix + ":" + suffix;
    }

    private Jedis createClient(boolean subscriber) {
        return createClient(subscriber, 3000);
    }

    private Jedis createClient(boolean subscriber, int connectTimeoutMs) {
        DefaultJedisClientConfig.Builder builder = DefaultJedisClientConfig.builder()
                .resp2() // Avoid the RESP3 auto-negotiation warning on every connection
                .connectionTimeoutMillis(Math.max(200, connectTimeoutMs))
                .socketTimeoutMillis(subscriber ? 0 : 5000)
                .database(Math.max(0, config.database))
                .ssl(config.ssl);
        if(config.username != null && !config.username.isBlank()) {
            builder.user(config.username);
        }
        if(config.password != null && !config.password.isEmpty()) {
            builder.password(config.password);
        }
        return new Jedis(new HostAndPort(config.host, config.port), builder.build());
    }

    public void start() {
        if(!running.compareAndSet(false, true)) return;
        subscriberThread = new Thread(this::runSubscriber, "OPanel - Cluster Subscriber");
        subscriberThread.setDaemon(true);
        subscriberThread.start();
    }

    public void stop() {
        if(!running.compareAndSet(true, false)) return;
        Thread thread = subscriberThread;
        if(thread != null) thread.interrupt();
        synchronized(publishLock) {
            closeQuietly(publishConnection);
            publishConnection = null;
        }
        closeQuietly(subscribeConnection);
        subscribeConnection = null;
        connected = false;
    }

    public boolean isConnected() {
        return connected;
    }

    public String getLastError() {
        return lastError;
    }

    public void publish(String suffix, String payload) {
        synchronized(publishLock) {
            try {
                if(publishConnection == null) {
                    publishConnection = createClient(false);
                }
                publishConnection.publish(channelName(suffix), payload);
            } catch(Exception e) {
                lastError = errorMessage(e);
                closeQuietly(publishConnection);
                publishConnection = null;
            }
        }
    }

    /** GET a string key under the configured prefix. Returns null when the key is missing or the request fails. */
    public String get(String suffix) {
        return get(suffix, 3000);
    }

    public String get(String suffix, int connectTimeoutMs) {
        synchronized(publishLock) {
            Jedis client = null;
            try {
                client = createClient(false, connectTimeoutMs);
                return client.get(channelName(suffix));
            } catch(Exception e) {
                lastError = errorMessage(e);
                return null;
            } finally {
                closeQuietly(client);
            }
        }
    }

    /** SET a string key under the configured prefix. Returns whether the write succeeded. */
    public boolean set(String suffix, String value) {
        return set(suffix, value, 3000);
    }

    public boolean set(String suffix, String value, int connectTimeoutMs) {
        synchronized(publishLock) {
            Jedis client = null;
            try {
                client = createClient(false, connectTimeoutMs);
                client.set(channelName(suffix), value);
                return true;
            } catch(Exception e) {
                lastError = errorMessage(e);
                return false;
            } finally {
                closeQuietly(client);
            }
        }
    }

    private void runSubscriber() {
        long backoff = 1000;
        final String[] channels = channelSuffixes.stream().map(this::channelName).toArray(String[]::new);

        while(running.get()) {
            Jedis jedis = null;
            try {
                jedis = createClient(true);
                subscribeConnection = jedis;
                jedis.ping();
                lastError = null;
                connected = true;
                backoff = 1000;

                final JedisPubSub listener = new JedisPubSub() {
                    @Override
                    public void onMessage(String channel, String message) {
                        if(!running.get()) return;
                        try {
                            messageHandler.accept(channel, message);
                        } catch(Exception e) {
                            e.printStackTrace();
                        }
                    }
                };
                jedis.subscribe(listener, channels);
            } catch(Exception e) {
                if(running.get()) {
                    lastError = errorMessage(e);
                    connected = false;
                }
            } finally {
                connected = false;
                subscribeConnection = null;
                closeQuietly(jedis);
            }

            if(!running.get()) break;
            try {
                Thread.sleep(backoff);
            } catch(InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            backoff = Math.min(backoff * 2, 30000);
        }
    }

    private static String errorMessage(Exception e) {
        String message = e.getMessage();
        return message != null && !message.isBlank() ? message : e.getClass().getSimpleName();
    }

    private static void closeQuietly(Jedis jedis) {
        if(jedis == null) return;
        try {
            jedis.close();
        } catch(Exception ignored) {
        }
    }
}
