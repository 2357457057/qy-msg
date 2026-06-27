package top.yqingyu.qymsg.netty;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.ChannelFuture;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import top.yqingyu.common.utils.ThreadUtil;
import top.yqingyu.qymsg.MsgTransfer;

/**
 * netty Qymsg 的服务器demo
 */
public class DemoServer {

    public static void main(String[] args) throws InterruptedException {
        MultiThreadIoEventLoopGroup serverGroup = new MultiThreadIoEventLoopGroup(1,
                ThreadUtil.createThFactoryC("BOSS", "Th"),
                NioIoHandler.newFactory());
        MultiThreadIoEventLoopGroup clientGroup = new MultiThreadIoEventLoopGroup(2,
                ThreadUtil.createThFactoryC("Main", "handler"),
                NioIoHandler.newFactory());
        try {
            ServerBootstrap serverBootstrap = new ServerBootstrap();
            serverBootstrap.group(serverGroup, clientGroup);
            serverBootstrap.channel(NioServerSocketChannel.class);
            serverBootstrap.childHandler(new QyMsgServerInitializer(MsgTransfer.init(32, 60 * 30 * 1000), DemoServerMsgHandler.class));
            ChannelFuture channelFuture = serverBootstrap.bind(4729).sync();
            channelFuture.channel().closeFuture().sync();
        } catch (Exception e) {
            throw new RuntimeException(e);
        } finally {
            serverGroup.shutdownGracefully();
            clientGroup.shutdownGracefully();
        }
    }
}
