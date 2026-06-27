package top.yqingyu.qymsg.socket;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import top.yqingyu.qymsg.QyMsg;
import top.yqingyu.qymsg.netty.Constants;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

public class ConnectionPool {
    public static final Logger logger = LoggerFactory.getLogger(ConnectionPool.class);
    MsgClient client;
    ConnectionConfig config;
    private final LinkedBlockingQueue<Connection> CONNECT_QUEUE;
    private final ConcurrentHashMap<Integer, Connection> CONNECT_MAP;
    private final ReentrantLock genConnectionLock = new ReentrantLock();
    private KeepAlive keepLive;
    private volatile boolean init = false;

    ConnectionPool(MsgClient client) {
        this.config = client.config;
        this.client = client;
        CONNECT_QUEUE = new LinkedBlockingQueue<>();
        CONNECT_MAP = new ConcurrentHashMap<>(config.poolMax);
    }

    private void init() throws Exception {
        if (!init) {
            try {
                genConnectionLock.lock();
                if (!init) {
                    for (int i = 0; i < config.poolMin; i++) {
                        connect0();
                    }
                    keepLive = KeepAlive.start(this);
                    init = true;
                }
            } finally {
                genConnectionLock.unlock();
            }
        }
    }


    public Connection getConnection() throws Exception {
        init();
        Connection take;
        if (CONNECT_MAP.size() < config.poolMax) {
            take = getConnection0();
        } else {
            take = CONNECT_QUEUE.poll();
        }
        if (take != null && take.isClosed()) {
            // 修复原 bug：单条连接关闭只移除自身，不再 clear() 整池
            CONNECT_MAP.remove(take.hashCode());
            CONNECT_QUEUE.remove(take);
            take = null;
        }
        while (take == null) {
            // 池满且无空闲：阻塞等待归还，替代原 Thread.sleep(0) 忙等
            if (CONNECT_MAP.size() >= config.poolMax) {
                take = CONNECT_QUEUE.poll(5, TimeUnit.SECONDS);
            } else {
                take = getConnection0();
            }
            if (take != null && !CONNECT_MAP.containsValue(take)) {
                take = null;
            }
            if (take != null && take.isClosed()) {
                CONNECT_MAP.remove(take.hashCode());
                CONNECT_QUEUE.remove(take);
                take = null;
            }
        }
        CONNECT_QUEUE.add(take);
        return take;
    }

    private Connection getConnection0() throws Exception {
        try {
            genConnectionLock.lock();
            if (CONNECT_MAP.size() < config.poolMax) {
                connect0();
            }
            return CONNECT_QUEUE.poll();
        } finally {
            genConnectionLock.unlock();
        }

    }

    private void connect0() throws Exception {
        Connection connection = new Connection(config);
        CONNECT_QUEUE.add(connection);
        CONNECT_MAP.put(connection.hashCode(), connection);
    }

    public void shutdown() {
        keepLive.shutdown();
        CONNECT_MAP.forEach((i, c) -> {
            try {
                c.close();
            } catch (IOException e) {
                logger.error("close connection error", e);
            }
        });

    }

    static final class KeepAlive implements Runnable {
        private final ConcurrentHashMap<Integer, Connection> CONNECT_MAP;
        private final QyMsg HEART;
        private final long sleepTime;
        private final Thread th;

        KeepAlive(ConnectionPool pool) {
            this.CONNECT_MAP = pool.CONNECT_MAP;
            sleepTime = Constants.noOpMaxTime / 1000_000L / 4 * 3;
            HEART = pool.client.HEART_BEAT;
            this.th = new Thread(this);
        }

        static KeepAlive start(ConnectionPool pool) {
            KeepAlive keepAlive = new KeepAlive(pool);
            keepAlive.th.setName("keep-live");
            keepAlive.th.setDaemon(true);
            keepAlive.th.start();
            return keepAlive;
        }

        void shutdown() {
            th.interrupt();
        }

        @Override
        public void run() {
            while (!Thread.interrupted()) {
                try {
                    Thread.sleep(sleepTime);
                    CONNECT_MAP.forEach((i, c) -> {
                        if (c.needKeep()) {
                            try {
                                c.getLock.lock();
                                if (c.needKeep()) {
                                    c.write(HEART);
                                }
                            } catch (Exception e) {
                                logger.debug("keep-alive write failed, drop connection {}", i, e);
                                CONNECT_MAP.remove(i);
                            } finally {
                                c.getLock.unlock();
                            }
                        }
                    });
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (Exception e) {
                    logger.debug("keep-alive iteration error", e);
                }
            }
        }
    }
}
