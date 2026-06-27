package top.yqingyu.qymsg.netty;

import io.netty.bootstrap.Bootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.nio.NioSocketChannel;
import top.yqingyu.common.utils.ThreadUtil;
import top.yqingyu.qymsg.DataType;
import top.yqingyu.qymsg.MsgType;
import top.yqingyu.qymsg.QyMsg;

public class MsgClient {
    Bootstrap bootstrap;
    ConnectionPool pool;
    ConnectionConfig config;
    private EventLoopGroup group;
    QyMsg HEART_BEAT;

    private MsgClient() {
    }

    public static MsgClient create(ConnectionConfig config) {
        MsgClient client = new MsgClient();
        client.config = config;
        client.HEART_BEAT = new QyMsg(MsgType.HEART_BEAT, DataType.STRING);
        client.HEART_BEAT.setFrom(config.name);
        client.pool = new ConnectionPool(client);

        EventLoopGroup group = new MultiThreadIoEventLoopGroup(config.poolMax,
                ThreadUtil.createThFactoryC(config.name, config.threadName),
                NioIoHandler.newFactory()
        );
        client.group = group;
        Bootstrap bootstrap = new Bootstrap();
        client.bootstrap = bootstrap;

        bootstrap.group(group)
                .channel(NioSocketChannel.class)
                .handler(new QyMsgClientInitializer(client));
        return client;
    }

    public void shutdown() throws InterruptedException {
        group.shutdownGracefully().sync();
    }

    public Connection getConnection() throws Exception {
        return pool.getConnection();
    }

    public void returnConnection(Connection connection) {
        pool.returnConnection(connection);
    }

    @Override
    public String toString() {
        return "remote-name: " + config.name + " ,host: " + config.host + " ,port: " + config.port;
    }
}
