package top.yqingyu.qymsg.netty;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


import top.yqingyu.qymsg.QyMsg;
import top.yqingyu.qymsg.exception.ConnectTimeOutException;

import java.util.concurrent.*;
import java.util.concurrent.locks.ReentrantLock;

public class ConnectionPool {
    public static final Logger logger = LoggerFactory.getLogger(ConnectionPool.class);
    MsgClient client;
    ConnectionConfig config;
    private final LinkedBlockingQueue<Connection> CONNECT_QUEUE;
    private final ConcurrentHashMap<Integer, Connection> CONNECT_MAP;
    private final ReentrantLock genConnectionLock = new ReentrantLock();
    /**
     * 连接握手用：getConnection0 内赋值，pushConnection 内 complete。
     * 替换原 {@code CyclicBarrier(2)}：避免 reset 时机敏感、单次失败污染后续握手、IO 线程悬空 await。
     * 仅在 genConnectionLock 内赋值/清空；volatile 保证对 netty IO 线程可见。
     */
    private volatile CompletableFuture<Connection> connectFuture;

    ConnectionPool(MsgClient client) {
        this.config = client.config;
        this.client = client;
        CONNECT_QUEUE = new LinkedBlockingQueue<>();
        CONNECT_MAP = new ConcurrentHashMap<>(config.poolMax);
        KeepAlive.start(this);
    }

    void putMsg(ChannelHandlerContext context, QyMsg msg) throws Exception {
        Connection connection = CONNECT_MAP.get(context.hashCode());
        connection.put(msg);
    }

    public Connection getConnection() throws Exception {
        Connection take;
        if (CONNECT_MAP.size() < config.poolMin) {
            take = getConnection0();
        } else if (CONNECT_MAP.size() < config.poolMax && !CONNECT_QUEUE.isEmpty()) {
            take = CONNECT_QUEUE.poll();
        } else if (CONNECT_MAP.size() < config.poolMax) {
            return getConnection0();
        } else {
            return CONNECT_QUEUE.take();
        }
        if (take != null && take.isClosed()) {
            // 修复原 bug：单条连接关闭只移除自身，不再 clear() 整池
            CONNECT_MAP.remove(take.getHash());
            CONNECT_QUEUE.remove(take);
            take = null;
        }
        if (take != null)
            return take;
        return getConnection0();
    }

    public void returnConnection(Connection connection) {
        if (connection == null) return;
        if (connection.isClosed()) {
            CONNECT_MAP.remove(connection.getHash());
        } else {
            CONNECT_QUEUE.add(connection);
        }
    }

    void pushConnection(Connection connection) {
        CONNECT_MAP.put(connection.getHash(), connection);
        CompletableFuture<Connection> f = this.connectFuture;
        if (f != null) {
            f.complete(connection);
        } else {
            // 无人在等待（如 connectFuture 已被超时清空），回退到队列复用
            CONNECT_QUEUE.add(connection);
        }
    }

    private Connection getConnection0() throws Exception {
        genConnectionLock.lock();
        try {
            if (CONNECT_MAP.size() >= config.poolMax) {
                return CONNECT_QUEUE.take();
            }
            connectFuture = new CompletableFuture<>();
            try {
                client.bootstrap.connect(config.host, config.port);
                return connectFuture.get(5, TimeUnit.SECONDS);
            } catch (TimeoutException timeoutException) {
                connectFuture.cancel(true);
                throw new ConnectTimeOutException("connect time out");
            } catch (ExecutionException executionException) {
                // completeExceptionally 未被调用时不会触发；防御性包装
                throw new ConnectTimeOutException(executionException.getCause());
            }
        } finally {
            connectFuture = null;
            genConnectionLock.unlock();
        }
    }

    static final class KeepAlive implements Runnable {
        private final ConcurrentHashMap<Integer, Connection> CONNECT_MAP;
        private final QyMsg HEART;
        private final long sleepTime;

        KeepAlive(ConnectionPool pool) {
            this.CONNECT_MAP = pool.CONNECT_MAP;
            sleepTime = Constants.noOpMaxTime / 1000_000L / 4 * 3;
            HEART = pool.client.HEART_BEAT;
        }

        static void start(ConnectionPool pool) {
            Thread thread = new Thread(new KeepAlive(pool));
            thread.setName("keep-live");
            thread.setDaemon(true);
            thread.start();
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
